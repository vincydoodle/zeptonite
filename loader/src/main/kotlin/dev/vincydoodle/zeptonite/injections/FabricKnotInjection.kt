package dev.vincydoodle.zeptonite.injections

import dev.vincydoodle.zeptonite.Manipulators.map
import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.api.manipulation.SingleMethodManipulator
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import kotlin.collections.contains

@Suppress("unused")
fun entangleClassBytes(className: String, bytes: ByteArray?): ByteArray? {
    if (bytes == null) return null
    val path = className.replace('.', '/')
    if (path !in map) return bytes

    var current: ByteArray = bytes
    for (manipulator in map[path]?: return bytes) {
        current = manipulator.manipulate(path, current)?: current
    }
    return current
}

val fabricKnotInjection = SingleMethodManipulator(
    "net/fabricmc/loader/impl/launch/knot/KnotClassDelegate",
    "getRawClassByteArray",
    "(Ljava/lang/String;Z)[B",
    { reader ->
        object : ClassWriter(reader, COMPUTE_FRAMES) {
            override fun getClassLoader(): ClassLoader =
                Thread.currentThread().contextClassLoader
        }
    }
) { mv ->
    object : MethodVisitor(Opcodes.ASM9, mv) {
        override fun visitCode() {
            super.visitCode()
            mv.visitVarInsn(Opcodes.ALOAD, 1)
            mv.visitVarInsn(Opcodes.ASTORE, 10)
        }

        override fun visitInsn(opcode: Int) {
            if (opcode == Opcodes.ARETURN) {
                mv.visitVarInsn(Opcodes.ALOAD, 10)
                mv.visitInsn(Opcodes.SWAP)
                mv.visitMethodInsn(
                    Opcodes.INVOKESTATIC,
                    "dev/vincydoodle/zeptonite/injections/FabricKnotInjectionKt",
                    "entangleClassBytes",
                    "(Ljava/lang/String;[B)[B",
                    false
                )
            }
            super.visitInsn(opcode)
        }
    }
}