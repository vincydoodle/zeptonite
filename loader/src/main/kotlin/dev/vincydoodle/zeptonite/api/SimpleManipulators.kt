package dev.vincydoodle.zeptonite.api

import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class SingleMethodManipulator @JvmOverloads constructor(
    targetClass: String,
    val targetMethod: String,
    val methodDescriptor: String,
    val writerOverride: ((ClassReader) -> ClassWriter)? = null,
    private val customVisitor: (MethodVisitor) -> MethodVisitor
) : Manipulator(listOf(targetClass)) {
    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (className == targetClasses[0]) {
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
                    val mv = super.visitMethod(access, name, descriptor, signature, exceptions)

                    return if (name == targetMethod && descriptor == methodDescriptor) {
                        customVisitor(mv)
                    } else mv
                }
            }

            reader.accept(visitor, 0)
            zptout.injectInfo("$targetMethod@${targetClasses[0]}")
            return writer.toByteArray()
        } else {
            return null
        }
    }
}
