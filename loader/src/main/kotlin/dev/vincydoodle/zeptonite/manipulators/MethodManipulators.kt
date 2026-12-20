package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.ZptGlobals.injectinfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class SingleMethodManipulator(
    targetClass: String,
    val targetMethod: String,
    val methodDescriptor: String,
    private val customVisitor: (MethodVisitor) -> MethodVisitor
) : Manipulator(targetClass) {
    override fun entangle(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (className == "net/minecraft/${targetClass[0]}") {
            val reader = ClassReader(classfileBuffer)
            val writer = ClassWriter(reader, ClassWriter.COMPUTE_MAXS)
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
            zptout.injectinfo("$targetMethod@${targetClass[0]}")
            return writer.toByteArray()
        } else {
            return null
        }
    }
}
