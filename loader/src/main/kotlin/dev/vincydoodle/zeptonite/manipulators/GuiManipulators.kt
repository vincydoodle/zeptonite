package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.ZeptoniteValues.cloadi
import dev.vincydoodle.zeptonite.ZeptoniteValues.zptout
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

object MenuManipulators {
    fun titleScreenManipulator(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (className == "net/minecraft/client/gui/screens/TitleScreen") {
            val reader: ClassReader = ClassReader(classfileBuffer)
            val writer: ClassWriter = ClassWriter(reader, ClassWriter.COMPUTE_FRAMES)
            val visitor = object : ClassVisitor(Opcodes.ASM9, writer) {
                override fun visitMethod(
                    access: Int,
                    name: String?,
                    descriptor: String?,
                    signature: String?,
                    exceptions: Array<out String>?
                ): MethodVisitor? {
                    val mv = super.visitMethod(access, name, descriptor, signature, exceptions)

                    return if (name == "extractRenderState" && descriptor == "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V") {
                        object : MethodVisitor(Opcodes.ASM9, mv) {
                            override fun visitInsn(opcode: Int) {
                                if (opcode == Opcodes.RETURN) {
                                    visitVarInsn(Opcodes.ALOAD, 1)
                                    visitVarInsn(Opcodes.ALOAD, 0)
                                    visitVarInsn(Opcodes.ALOAD, 0)
                                    visitFieldInsn(
                                        Opcodes.GETFIELD,
                                        "net/minecraft/client/gui/screens/Screen",
                                        "font",
                                        "Lnet/minecraft/client/gui/Font;"
                                    )
                                    visitVarInsn(Opcodes.FLOAD, 2)
                                    visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "dev/vincydoodle/zeptonite/hooks/MenuHooks",
                                        "zeptoniteTitle",
                                        "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/Font;F)V",
                                        false
                                    )
                                }
                                super.visitInsn(opcode)
                            }
                        }
                    } else mv
                }
            }

            reader.accept(visitor, 0)
            zptout.cloadi("TitleScreen")
            return writer.toByteArray()
        } else {
            return null
        }
    }
}