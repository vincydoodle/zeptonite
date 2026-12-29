package dev.vincydoodle.zeptonite.api.multiplexing

import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.McPaths.desc
import dev.vincydoodle.zeptonite.Multiplexers
import dev.vincydoodle.zeptonite.ZptGlobals
import dev.vincydoodle.zeptonite.ZptGlobals.blockClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.blockPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.itemPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.references.BlockItemId
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockBehaviour
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.lang.reflect.Method
import java.lang.reflect.Modifier

fun BlockMultiplexer.withProperties(classPath: String): BlockMultiplexer = apply {
    val memberSplit = classPath.lastIndexOf('$').takeIf { it != -1 }
        ?: classPath.lastIndexOf('#').takeIf { it != -1 }
        ?: classPath.lastIndexOf('.')

    require(memberSplit > 0 && memberSplit < classPath.lastIndex) {
        $$"Invalid classPath '$$classPath'. It should be like 'com.example.mod.ModBlocks$coolBlockProperties'"
    }

    val className = classPath.substring(0, memberSplit)
    val methodName = classPath.substring(memberSplit + 1)

    val ownerClass = Class.forName(className, false, BlockMultiplexer::class.java.classLoader)
    val method = ownerClass.getDeclaredMethod(methodName)
    val callType = if (Modifier.isStatic(method.modifiers)) "STATIC" else "OBJECT"

    blockPropertiesMap[key] = $$"$$callType:$$className$$$methodName"
}

fun BlockMultiplexer.asClass(classPath: String): BlockMultiplexer = apply {
    val classType = Class.forName(classPath, false, BlockMultiplexer::class.java.classLoader)

    require(Block::class.java.isAssignableFrom(classType)) {
        "Class '$classPath' must extend ${McPaths.BLOCK}"
    }

    val hasValidCtor = runCatching {
        classType.getDeclaredConstructor(BlockBehaviour.Properties::class.java)
    }.isSuccess

    require(hasValidCtor) {
        "Class '$classPath' must take only a BlockBehaviour.Properties"
    }

    blockClassesMap[key] = classType.name
}


class BlockMultiplexer @JvmOverloads constructor(
    modId: String,
    blockId: String,
    val withBlockItem: Boolean = true
): Multiplexer(emptyList()) {
    val namespace = modId.lowercase()
    val name = blockId.lowercase()
    val key = "$namespace:$name"

    lateinit var block: Block

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray {
        return classfileBuffer
    }


    companion object {
        init {
            Multiplexers.registerClinitHook(McPaths.BLOCKS, Type.getInternalName(BlockMultiplexer::class.java), "registerManyBlocks")
        }

        @JvmStatic
        private fun getProperties(target: String): Pair<Method, Any?> {
            val typeSplit = target.indexOf(':')
            val memberSplit = target.lastIndexOf('$')
            require(typeSplit != -1 && memberSplit != -1) { "Invalid target: '$target'" }

            val callType = target.take(typeSplit)
            val className = target.substring(typeSplit + 1, memberSplit)
            val methodName = target.substring(memberSplit + 1)

            val ownerClass = Class.forName(className, true, BlockMultiplexer::class.java.classLoader)
            val method = ownerClass.getDeclaredMethod(methodName).apply { isAccessible = true }
            val instance = if (callType == "OBJECT") {
                ownerClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            } else null

            return Pair(method, instance)
        }

        @JvmStatic
        fun getBlockProperties(target: String): BlockBehaviour.Properties {
            val (first, second) = getProperties(target)
            return first.invoke(second) as BlockBehaviour.Properties
        }

        @JvmStatic
        fun registerBlockstates(block: Block) {
            block.stateDefinition.possibleStates.forEach {
                Block.BLOCK_STATE_REGISTRY.add(it)
                it.initCache()
            }
        }

        @JvmStatic
        fun getItemProperties(target: String): Item.Properties {
            val (first, second) = getProperties(target)
            return first.invoke(second) as Item.Properties
        }


        @JvmStatic
        fun registerAutoBlockItem(id: BlockItemId, block: Block) {
            val key = id.item().identifier().toString()
            val target = itemPropertiesMap[key]
            val props = if (target != null) getItemProperties(target) else Item.Properties()

            val item = BlockItem(block, props.setId(id.item()).useBlockDescriptionPrefix())
            Registry.register(BuiltInRegistries.ITEM, id.item(), item)
            item.registerBlocks(Item.BY_BLOCK, item)
        }

        @JvmStatic
        fun registerBlock(id: ResourceKey<Block>, blockItemId: BlockItemId?): Block {
            val key = id.identifier().toString()
            val propsTarget = blockPropertiesMap[key]
            val props = (if (propsTarget != null) getBlockProperties(propsTarget) else BlockBehaviour.Properties.of()).setId(id)

            val className = blockClassesMap[key]
            val block = if (className != null) {
                val clazz = Class.forName(className, true, BlockMultiplexer::class.java.classLoader)
                val ctor = clazz.getDeclaredConstructor(BlockBehaviour.Properties::class.java).apply { isAccessible = true }
                ctor.newInstance(props) as Block
            } else {
                Block(props)
            }

            Registry.register(BuiltInRegistries.BLOCK, id, block)
            registerBlockstates(block)

            if (blockItemId != null) {
                registerAutoBlockItem(blockItemId, block)
            }

            return block
        }

        @Suppress("unused")
        @JvmStatic
        fun registerManyBlocks() {
            for (m in Multiplexers.blockMultiplexers.map { it as BlockMultiplexer }.distinctBy { it.key }) {
                val id = Identifier.fromNamespaceAndPath(m.namespace, m.name)
                m.block = if (m.withBlockItem) {
                    val biId = BlockItemId.create(id, id)
                    registerBlock(biId.block(), biId)
                } else {
                    registerBlock(ResourceKey.create(Registries.BLOCK, id), null)
                }
            }
        }
    }
}