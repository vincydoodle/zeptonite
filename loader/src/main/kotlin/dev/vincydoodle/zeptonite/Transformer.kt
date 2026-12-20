package dev.vincydoodle.zeptonite

import java.lang.instrument.ClassFileTransformer
import java.security.ProtectionDomain

class Transformer(vararg val manipulators: (String, ByteArray) -> ByteArray?): ClassFileTransformer {
    override fun transform(
        loader: ClassLoader?,
        className: String?,
        classBeingRedefined: Class<*>?,
        protectionDomain: ProtectionDomain?,
        classfileBuffer: ByteArray?
    ): ByteArray? {
        if (className == null || classfileBuffer == null) return null


        val zeptoBytes = manipulators.fold(classfileBuffer) { currentBytes, manipulator ->
            manipulator(className, currentBytes)?: currentBytes
        }

        return zeptoBytes.takeIf { it !== classfileBuffer }
    }
}