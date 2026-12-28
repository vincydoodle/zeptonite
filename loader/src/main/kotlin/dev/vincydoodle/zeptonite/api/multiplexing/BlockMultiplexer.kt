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

    val internalBlockName: String by lazy(LazyThreadSafetyMode.NONE) {
        (if (ZptGlobals.withFabric) "ZPT_" else "") + "${namespace}_${name}".uppercase()
    }

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray {
        return classfileBuffer
    }


    companion object {
        private var hooksRegistered = false

        init {
            if (!hooksRegistered) {
                hooksRegistered = true
                val owner = Type.getInternalName(BlockMultiplexer::class.java)
                Multiplexers.register(
                    Multiplexers.registerClinitHook(McPaths.BLOCK_ITEM_IDS, owner, "registerBlockItemIds") {
                        Multiplexers.blockMultiplexers
                            .filter { it.javaClass.getMethod("getWithBlockItem").invoke(it) as Boolean }
                            .map { (it.javaClass.getMethod("getInternalBlockName").invoke(it) as String) to McPaths.BLOCK_ITEM_ID.desc() }
                    },
                    Multiplexers.registerClinitHook(McPaths.BLOCK_IDS, owner, "registerBlockIds") {
                        Multiplexers.blockMultiplexers
                            .filter { !(it.javaClass.getMethod("getWithBlockItem").invoke(it) as Boolean) }
                            .map { (it.javaClass.getMethod("getInternalBlockName").invoke(it) as String) to McPaths.RESOURCE_KEY.desc() }
                    },
                    Multiplexers.registerClinitHook(McPaths.BLOCKS, owner, "registerManyBlocks") {
                        Multiplexers.blockMultiplexers
                            .map { (it.javaClass.getMethod("getInternalBlockName").invoke(it) as String) to McPaths.BLOCK.desc() }
                    }
                )
            }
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
            val blocksClass = Class.forName(McPaths.BLOCKS.replace('/', '.'), false, BlockMultiplexer::class.java.classLoader)
            val blockItemIdsClass = Class.forName(McPaths.BLOCK_ITEM_IDS.replace('/', '.'), false, BlockMultiplexer::class.java.classLoader)
            val blockIdsClass = Class.forName(McPaths.BLOCK_IDS.replace('/', '.'), false, BlockMultiplexer::class.java.classLoader)

            for (m in Multiplexers.blockMultiplexers.map { it as BlockMultiplexer }.distinctBy { it.key }) {
                val block = if (m.withBlockItem) {
                    val biId = blockItemIdsClass.getField(m.internalBlockName).get(null) as BlockItemId
                    registerBlock(biId.block(), biId)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    val bId = blockIdsClass.getField(m.internalBlockName).get(null) as ResourceKey<Block>
                    registerBlock(bId, null)
                }
                blocksClass.getField(m.internalBlockName).set(null, block)
            }
        }

        @Suppress("unused")
        @JvmStatic
        fun registerBlockItemIds() {
            val clazz = Class.forName(McPaths.BLOCK_ITEM_IDS.replace('/', '.'), false, BlockMultiplexer::class.java.classLoader)
            for (m in Multiplexers.blockMultiplexers.map { it as BlockMultiplexer }.distinctBy { it.key }) {
                if (!m.withBlockItem) continue
                val id = Identifier.fromNamespaceAndPath(m.namespace, m.name)
                clazz.getField(m.internalBlockName).set(null, BlockItemId.create(id, id))
            }
        }

        @Suppress("unused")
        @JvmStatic
        fun registerBlockIds() {
            val clazz = Class.forName(McPaths.BLOCK_IDS.replace('/', '.'), false, BlockMultiplexer::class.java.classLoader)
            for (m in Multiplexers.blockMultiplexers.map { it as BlockMultiplexer }.distinctBy { it.key }) {
                if (m.withBlockItem) continue
                val id = Identifier.fromNamespaceAndPath(m.namespace, m.name)
                clazz.getField(m.internalBlockName).set(null, ResourceKey.create(Registries.BLOCK, id))
            }
        }
    }
}