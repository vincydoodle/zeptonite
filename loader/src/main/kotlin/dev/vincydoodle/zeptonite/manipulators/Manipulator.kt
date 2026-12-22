package dev.vincydoodle.zeptonite.manipulators

abstract class Manipulator(targetClass: List<String>) {
    val targetClasses: List<String> = targetClass
        .map { it.replace(".", "/") }
        .filter { it.isNotEmpty() }

    abstract fun manipulate(className: String = targetClasses[0], classfileBuffer: ByteArray): ByteArray?
}