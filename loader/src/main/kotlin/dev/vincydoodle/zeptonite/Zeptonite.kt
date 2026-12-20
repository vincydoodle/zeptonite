package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.manipulators.MenuManipulators.titleScreenManipulator
import java.lang.instrument.Instrumentation
object Zeptonite {

    @JvmStatic
    fun premain(agentArgs: String?, inst: Instrumentation) {
        inst.addTransformer(Transformer(
            ::titleScreenManipulator
        ))
        println("[Zeptonite]: Initialized zeptonite")
    }
}