package dev.vincydoodle.zeptonite.api.multiplexing

import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.McPaths.desc
import dev.vincydoodle.zeptonite.Multiplexers
import dev.vincydoodle.zeptonite.ZptGlobals
import dev.vincydoodle.zeptonite.ZptGlobals.blockClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.itemClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.itemPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.item.Item
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.lang.reflect.Modifier
import kotlin.text.replace

fun ItemMultiplexer.withProperties(classPath: String): ItemMultiplexer = apply {
    val memberSplit = classPath.lastIndexOf('$').takeIf { it != -1 }
        ?: classPath.lastIndexOf('#').takeIf { it != -1 }
        ?: classPath.lastIndexOf('.')

    require(memberSplit > 0 && memberSplit < classPath.lastIndex) {
        $$"Invalid classPath '$$classPath'. It should be like 'com.example.mod.ModItems$coolItemProperties'"
    }

    val className = classPath.substring(0, memberSplit)
    val methodName = classPath.substring(memberSplit + 1)

    val ownerClass = Class.forName(className, false, ItemMultiplexer::class.java.classLoader)
    val method = ownerClass.getDeclaredMethod(methodName)
    val callType = if (Modifier.isStatic(method.modifiers)) "STATIC" else "OBJECT"

    itemPropertiesMap[key] = $$"$$callType:$$className$$$methodName"
}

fun ItemMultiplexer.asClass(classPath: String): ItemMultiplexer = apply {
    val classType = Class.forName(classPath, false, ItemMultiplexer::class.java.classLoader)

    require(Item::class.java.isAssignableFrom(classType)) {
        "Class '$classPath' must extend ${McPaths.ITEM}"
    }

    val hasValidCtor = runCatching {
        classType.getDeclaredConstructor(Item.Properties::class.java)
    }.isSuccess

    require(hasValidCtor) {
        "Class '$classPath' must take only an Item.Properties"
    }

    itemClassesMap[key] = classType.name
}


class ItemMultiplexer(
    modId: String,
    itemId: String
): Multiplexer(emptyList()) {
    val namespace = modId.lowercase()
    val name = itemId.lowercase()
    val key = "$namespace:$name"

    val internalItemName: String by lazy(LazyThreadSafetyMode.NONE) {
        (if (ZptGlobals.withFabric) "ZPT_" else "") + "${namespace}_${name}".uppercase()
    }
    val internalClassName: String by lazy(LazyThreadSafetyMode.NONE) {
        (blockClassesMap[key]?: McPaths.BLOCK).replace('.', '/')
    }

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray {
        return classfileBuffer
    }

    companion object {
        private var hooksRegistered = false

        init {
            if (!hooksRegistered) {
                hooksRegistered = true
                val owner = Type.getInternalName(ItemMultiplexer::class.java)
                Multiplexers.register(
                    Multiplexers.registerClinitHook(McPaths.ITEM_IDS, owner, "registerItemIds") {
                        Multiplexers.itemMultiplexers
                            .map { (it.javaClass.getMethod("getInternalItemName").invoke(it) as String) to McPaths.RESOURCE_KEY.desc() }
                    },
                    Multiplexers.registerClinitHook(McPaths.ITEMS, owner, "registerManyItems") {
                        Multiplexers.itemMultiplexers
                            .map { (it.javaClass.getMethod("getInternalItemName").invoke(it) as String) to McPaths.ITEM.desc() }
                    }
                )
            }
        }

        @JvmStatic
        fun getProperties(target: String): Item.Properties {
            val typeSplit = target.indexOf(':')
            val memberSplit = target.lastIndexOf('$')
            require(typeSplit != -1 && memberSplit != -1) { "Invalid target: '$target'" }

            val callType = target.take(typeSplit)
            val className = target.substring(typeSplit + 1, memberSplit)
            val methodName = target.substring(memberSplit + 1)

            val ownerClass = Class.forName(className, true, ItemMultiplexer::class.java.classLoader)
            val method = ownerClass.getDeclaredMethod(methodName).apply { isAccessible = true }
            val instance = if (callType == "OBJECT") {
                ownerClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            } else null

            return method.invoke(instance) as Item.Properties
        }

        @Suppress("unused")
        @JvmStatic
        fun registerItem(id: ResourceKey<Item>): Item {
            val key = id.identifier().toString()
            val propsTarget = itemPropertiesMap[key]
            val props = (if (propsTarget != null) getProperties(propsTarget) else Item.Properties()).setId(id)

            val className = itemClassesMap[key]
            val item = if (className != null) {
                val clazz = Class.forName(className, true, ItemMultiplexer::class.java.classLoader)
                val ctor = clazz.getDeclaredConstructor(Item.Properties::class.java).apply { isAccessible = true }
                ctor.newInstance(props) as Item
            } else {
                Item(props)
            }

            return Registry.register(BuiltInRegistries.ITEM, id, item)
        }

        @Suppress("unused")
        @JvmStatic
        fun registerItemIds() {
            val clazz = Class.forName(McPaths.ITEM_IDS.replace('/', '.'), false, ItemMultiplexer::class.java.classLoader)
            for (m in Multiplexers.itemMultiplexers.map { it as ItemMultiplexer }.distinctBy { it.key }) {
                val id = Identifier.fromNamespaceAndPath(m.namespace, m.name)
                clazz.getField(m.internalItemName).set(null, ResourceKey.create(Registries.ITEM, id))
            }
        }

        @Suppress("unused")
        @JvmStatic
        fun registerManyItems() {
            val itemsClass = Class.forName(McPaths.ITEMS.replace('/', '.'), false, ItemMultiplexer::class.java.classLoader)
            val itemIdsClass = Class.forName(McPaths.ITEM_IDS.replace('/', '.'), false, ItemMultiplexer::class.java.classLoader)
            for (m in Multiplexers.itemMultiplexers.map { it as ItemMultiplexer }.distinctBy { it.key }) {
                @Suppress("UNCHECKED_CAST")
                val id = itemIdsClass.getField(m.internalItemName).get(null) as ResourceKey<Item>
                itemsClass.getField(m.internalItemName).set(null, registerItem(id))
            }
        }
    }
}