package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.ZptGlobals.put
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class BootstrapManipulator : Manipulator("server/Bootstrap") {
    override fun entangle(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (className != "net/minecraft/server/Bootstrap") return null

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
                if (name != "bootStrap" || descriptor != "()V") return mv

                return object : MethodVisitor(Opcodes.ASM9, mv) {
                    override fun visitFieldInsn(
                        opcode: Int,
                        owner: String?,
                        fieldName: String?,
                        descriptor: String?
                    ) {
                        super.visitFieldInsn(opcode, owner, fieldName, descriptor)
                        if (opcode == Opcodes.PUTSTATIC &&
                            owner == "net/minecraft/server/Bootstrap" &&
                            fieldName == "isBootstrapped"
                        ) {
                            mv.visitMethodInsn(
                                Opcodes.INVOKESTATIC,
                                "dev/vincydoodle/zeptonite/Zeptonite",
                                "onBootstrap",
                                "()V",
                                false
                            )
                        }
                    }
                }
            }
        }
        reader.accept(visitor, 0)
        zptout.put("Injecting bootstrap manipulators")
        return writer.toByteArray()
    }
}
