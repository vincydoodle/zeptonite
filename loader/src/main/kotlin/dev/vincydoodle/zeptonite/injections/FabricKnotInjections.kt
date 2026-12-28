package dev.vincydoodle.zeptonite.injections

import dev.vincydoodle.zeptonite.Multiplexers.map
import dev.vincydoodle.zeptonite.api.multiplexing.SingleMethodMultiplexer
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import kotlin.collections.contains

@Suppress("unused")
fun entangleClasses(className: String, bytes: ByteArray?): ByteArray? {
    if (bytes == null) return null
    val path = className.replace('.', '/')
    if (path !in map) return bytes

    var current: ByteArray = bytes
    for (multiplexer in map[path]?: return bytes) {
        current = multiplexer.manipulate(path, current)?: current
    }
    return current
}

@Suppress("unused")
fun includeZeptoniteStuff(name: String): Class<*>? {
    if (name == "dev.vincydoodle.zeptonite.Multiplexers" ||
        name == "dev.vincydoodle.zeptonite.ZptGlobals" ||
        name == "dev.vincydoodle.zeptonite.ModDetection" ||
        name == $$"dev.vincydoodle.zeptonite.ModDetection$ModMetadata" ||
        name == "dev.vincydoodle.zeptonite.api.multiplexing.Multiplexer" ||
        name == "dev.vincydoodle.zeptonite.injections.FabricKnotInjectionsKt" ||
        name.startsWith("kotlin.") ||
        name.startsWith("dev.vincydoodle.zeptonite.shadow.asm.")
    ) {
        return ClassLoader.getSystemClassLoader().loadClass(name)
    }
    return null
}

@Suppress("unused")
fun initZeptoniteModsOnKnot() {
    val knotLoader = Thread.currentThread().contextClassLoader
    for (data in dev.vincydoodle.zeptonite.ZptGlobals.modMetadatas) {
        val modClass = Class.forName(data.entryPoint, true, knotLoader)
        modClass.fields.find { it.name == "INSTANCE" }?.get(null)
            ?: modClass.getDeclaredConstructor().newInstance()
    }
}

val fabricModInitInjection = SingleMethodMultiplexer(
    "net/fabricmc/loader/impl/game/minecraft/MinecraftGameProvider",
    "launch",
    "(Ljava/lang/ClassLoader;)V",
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
            mv.visitMethodInsn(
                Opcodes.INVOKESTATIC,
                "dev/vincydoodle/zeptonite/injections/FabricKnotInjectionsKt",
                "initZeptoniteModsOnKnot",
                "()V",
                false
            )
        }
    }
}

val fabricKnotLoadClassInjection = SingleMethodMultiplexer(
    "net/fabricmc/loader/impl/launch/knot/KnotClassDelegate",
    "tryLoadClass",
    "(Ljava/lang/String;Z)Ljava/lang/Class;",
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
            mv.visitMethodInsn(
                Opcodes.INVOKESTATIC,
                "dev/vincydoodle/zeptonite/injections/FabricKnotInjectionsKt",
                "includeZeptoniteStuff",
                "(Ljava/lang/String;)Ljava/lang/Class;",
                false
            )
            mv.visitInsn(Opcodes.DUP)
            val skipLabel = org.objectweb.asm.Label()
            mv.visitJumpInsn(Opcodes.IFNULL, skipLabel)
            mv.visitInsn(Opcodes.ARETURN)
            mv.visitLabel(skipLabel)
            mv.visitInsn(Opcodes.POP)
        }
    }
}

val fabricKnotInjection = SingleMethodMultiplexer(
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
    object: MethodVisitor(Opcodes.ASM9, mv) {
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
                    "dev/vincydoodle/zeptonite/injections/FabricKnotInjectionsKt",
                    "entangleClasses",
                    "(Ljava/lang/String;[B)[B",
                    false
                )
            }
            super.visitInsn(opcode)
        }
    }
}