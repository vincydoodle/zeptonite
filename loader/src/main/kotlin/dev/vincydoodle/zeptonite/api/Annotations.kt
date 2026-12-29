package dev.vincydoodle.zeptonite.api

import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.ZptGlobals.blockClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.blockPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.itemClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.itemPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.putError
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.io.File
import java.util.jar.JarFile

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class WithProperties(
    @Suppress("unused") val namespace: String,
    @Suppress("unused") val name: String
)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class AsClass(
    @Suppress("unused") val namespace: String,
    @Suppress("unused") val name: String
)

private val WITH_PROPS_DESC: String = Type.getDescriptor(WithProperties::class.java)
private val AS_CLASS_DESC: String = Type.getDescriptor(AsClass::class.java)
private const val BLOCK_PROPS_RETURN_DESC: String = "()L${McPaths.BLOCK_PROPERTIES};"
private const val ITEM_PROPS_RETURN_DESC: String = "()L${McPaths.ITEM_PROPERTIES};"
private const val BLOCK_CTOR_DESC: String = "(L${McPaths.BLOCK_PROPERTIES};)V"
private const val ITEM_CTOR_DESC: String = "(L${McPaths.ITEM_PROPERTIES};)V"

private class ScannedClass(
    val internalName: String,
    val superName: String?,
    val access: Int
) {
    val javaName: String get() = internalName.replace('/', '.')
    var hasInstanceField = false
    var isNonStaticInner = false
    var asClassKey: String? = null
    val ctors = mutableListOf<Pair<Int, String>>() // access to descriptor
    val annotatedMethods = mutableListOf<Triple<Int, String, Pair<String, String>>>() // access, name, (desc, key)
}

fun scanAnnotations(jarFiles: List<File>) {
    if (jarFiles.isEmpty()) return

    val scanned = mutableMapOf<String, ScannedClass>()

    for (jarFile in jarFiles) {
        if (!jarFile.isFile) continue
        JarFile(jarFile).use { jar ->
            val entries = jar.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || !entry.name.endsWith(".class")) continue

                jar.getInputStream(entry).use { input ->
                    ClassReader(input).accept(object : ClassVisitor(Opcodes.ASM9) {
                        lateinit var info: ScannedClass

                        override fun visit(version: Int, access: Int, name: String, signature: String?, superName: String?, interfaces: Array<out String>?) {
                            info = ScannedClass(name, superName, access)
                            scanned[name] = info
                        }

                        override fun visitInnerClass(name: String, outerName: String?, innerName: String?, access: Int) {
                            if (name == info.internalName && outerName != null && (access and Opcodes.ACC_STATIC) == 0) {
                                info.isNonStaticInner = true
                            }
                        }

                        override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
                            if (descriptor != AS_CLASS_DESC) return null
                            return keyVisitor { info.asClassKey = it }
                        }

                        override fun visitField(access: Int, name: String, descriptor: String, signature: String?, value: Any?): FieldVisitor? {
                            if (name == "INSTANCE" && (access and Opcodes.ACC_STATIC) != 0) {
                                info.hasInstanceField = true
                            }
                            return null
                        }

                        override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?): MethodVisitor? {
                            if (name == "<init>") {
                                info.ctors.add(access to descriptor)
                                return null
                            }
                            return object : MethodVisitor(Opcodes.ASM9) {
                                override fun visitAnnotation(annDesc: String, visible: Boolean): AnnotationVisitor? {
                                    if (annDesc != WITH_PROPS_DESC) return null
                                    return keyVisitor { key ->
                                        info.annotatedMethods.add(Triple(access, name, descriptor to key))
                                    }
                                }
                            }
                        }
                    }, ClassReader.SKIP_CODE or ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES)
                }
            }
        }
    }

    fun isSubtypeOf(internalName: String, targetSuper: String): Boolean {
        var current: String? = scanned[internalName]?.superName
        val visited = HashSet<String>()
        while (current != null && visited.add(current)) {
            if (current == targetSuper) return true
            current = scanned[current]?.superName?: runCatching {
                Class.forName(current.replace('/', '.'), false, Thread.currentThread().contextClassLoader)
                    .superclass?.name?.replace('.', '/')
            }.getOrNull()
        }
        return false
    }

    for (cls in scanned.values) {
        for ([access, methodName, descAndKey] in cls.annotatedMethods) {
            val [desc, key] = descAndKey
            val isStatic = (access and Opcodes.ACC_STATIC) != 0
            val validReceiver = isStatic || cls.hasInstanceField
            val callType = if (isStatic) "STATIC" else "OBJECT"
            val target = "$callType:${cls.javaName}$$methodName"

            when {
                validReceiver && desc == BLOCK_PROPS_RETURN_DESC -> blockPropertiesMap[key] = target
                validReceiver && desc == ITEM_PROPS_RETURN_DESC -> itemPropertiesMap[key] = target
                else -> zptout.putError("Invalid @WithProperties at ${cls.javaName}#$methodName")
            }
        }

        val classKey = cls.asClassKey?: continue
        val isConcrete = (cls.access and (Opcodes.ACC_ABSTRACT or Opcodes.ACC_INTERFACE)) == 0 && !cls.isNonStaticInner
        val hasBlockCtor = cls.ctors.any { [acc, d] -> (acc and Opcodes.ACC_PRIVATE) == 0 && d == BLOCK_CTOR_DESC }
        val hasItemCtor = cls.ctors.any { [acc, d] -> (acc and Opcodes.ACC_PRIVATE) == 0 && d == ITEM_CTOR_DESC }

        when {
            isConcrete && hasBlockCtor && isSubtypeOf(cls.internalName, McPaths.BLOCK) ->
                blockClassesMap[classKey] = cls.javaName
            isConcrete && hasItemCtor && isSubtypeOf(cls.internalName, McPaths.ITEM) ->
                itemClassesMap[classKey] = cls.javaName
            else ->
                zptout.putError("Invalid @AsClass at ${cls.javaName}")
        }
    }
}

private fun keyVisitor(onComplete: (String) -> Unit): AnnotationVisitor {
    var ns = ""
    var name = ""
    return object : AnnotationVisitor(Opcodes.ASM9) {
        override fun visit(paramName: String?, value: Any?) {
            when (paramName) {
                "namespace" -> ns = value as String
                "name" -> name = value as String
            }
        }

        override fun visitEnd() {
            onComplete("$ns:$name")
        }
    }
}
