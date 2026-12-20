package dev.vincydoodle.zeptonite

import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream


object ZeptoniteValues {

    // Logging
    @JvmStatic val zptout: PrintStream = PrintStream(FileOutputStream(FileDescriptor.out))
    @JvmStatic fun PrintStream.put(msg: String) = println("[Zeptonite]: $msg")
    @JvmStatic fun PrintStream.cloadi(className: String) = zptout.put("Injecting $className Hooks") // Class Load Info (CLoadI)

    // Global Values
    const val VERSION: String = "0.1a"
}
