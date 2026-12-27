package dev.vincydoodle.zeptonite.api.manipulation

import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

data class MethodTarget(
    val superClass: String,
    val name: String,
    val descriptor: String
)

open class MethodManipulator @JvmOverloads constructor(
    val targetMethods: List<MethodTarget>,
    val writerOverride: ((ClassReader) -> ClassWriter)? = null,
    private val customVisitor: (MethodVisitor) -> MethodVisitor
) : Manipulator(targetMethods.map { it.superClass }.distinct()) {

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray? {
        val matchingMethods = targetMethods.filter { it.superClass == className }
        if (matchingMethods.isEmpty()) return null

        val reader = ClassReader(classfileBuffer)
        val writer = writerOverride?.invoke(reader) ?: ClassWriter(reader, ClassWriter.COMPUTE_MAXS)

        val visitor = object : ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitMethod(
                access: Int,
                name: String?,
                descriptor: String?,
                signature: String?,
                exceptions: Array<out String>?
            ): MethodVisitor? {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions) ?: return null
                val match = matchingMethods.firstOrNull { it.name == name && it.descriptor == descriptor }
                return if (match != null) {
                    zptout.injectInfo("${match.name}@${match.superClass}")
                    customVisitor(mv)
                } else {
                    mv
                }
            }
        }

        reader.accept(visitor, 0)
        return writer.toByteArray()
    }
}

class SingleMethodManipulator @JvmOverloads constructor(
    targetClass: String,
    targetMethod: String,
    methodDescriptor: String,
    writerOverride: ((ClassReader) -> ClassWriter)? = null,
    customVisitor: (MethodVisitor) -> MethodVisitor
): MethodManipulator(
    listOf(MethodTarget(targetClass, targetMethod, methodDescriptor)),
    writerOverride,
    customVisitor
)