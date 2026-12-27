package dev.vincydoodle.zeptonite.api.manipulation

abstract class Manipulator(targetClass: List<String>) {
    val targetClasses: List<String> = targetClass
        .map { it.replace(".", "/") }
        .filter { it.isNotEmpty() }

    abstract fun manipulate(className: String = targetClasses[0], classfileBuffer: ByteArray): ByteArray?
}