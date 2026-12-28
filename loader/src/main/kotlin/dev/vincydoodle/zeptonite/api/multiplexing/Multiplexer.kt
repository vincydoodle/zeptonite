package dev.vincydoodle.zeptonite.api.multiplexing

abstract class Multiplexer(targetClass: List<String>) {
    val targetClasses: List<String> = targetClass
        .map { it.replace(".", "/") }
        .filter { it.isNotEmpty() }

    abstract fun manipulate(className: String = targetClasses[0], classfileBuffer: ByteArray): ByteArray?
}