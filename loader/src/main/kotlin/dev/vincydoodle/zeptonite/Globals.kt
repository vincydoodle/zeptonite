package dev.vincydoodle.zeptonite

import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream


object ZptGlobals {

    // Logging
    @JvmStatic val zptout: PrintStream = PrintStream(FileOutputStream(FileDescriptor.out))
    @JvmStatic fun PrintStream.put(msg: String) = if (System.getProperty("zeptonite.color") == "true" || System.console() != null) println("\u001B[96m[Zeptonite]: $msg\u001B[0m") else println("[Zeptonite]: $msg")
    @JvmStatic fun PrintStream.injectinfo(place: String) = zptout.put("Injecting into $place")

    // Global Values and Variables
    const val VERSION: String = "0.1a"
}
