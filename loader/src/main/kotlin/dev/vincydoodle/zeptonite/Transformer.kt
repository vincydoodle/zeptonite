package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.manipulators.Manipulator
import org.objectweb.asm.*
import java.lang.instrument.ClassFileTransformer
import java.security.ProtectionDomain

class Transformer() : ClassFileTransformer {
    companion object {
        @JvmStatic
        val manipulators: MutableList<Manipulator> = mutableListOf()
    }

    override fun transform(
        loader: ClassLoader?,
        className: String?,
        classBeingRedefined: Class<*>?,
        protectionDomain: ProtectionDomain?,
        classfileBuffer: ByteArray?
    ): ByteArray? {
        if (className == null || classfileBuffer == null) return null

        val zeptoBytes = manipulators.toList().fold(classfileBuffer) { currentBytes, manipulator ->
            manipulator.entangle(className, currentBytes) ?: currentBytes
        }

        return zeptoBytes.takeIf { it !== classfileBuffer }
    }
}

