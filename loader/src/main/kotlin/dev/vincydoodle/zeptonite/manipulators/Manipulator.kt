package dev.vincydoodle.zeptonite.manipulators

abstract class Manipulator(vararg val targetClass: String) {
    abstract fun entangle(className: String, classfileBuffer: ByteArray): ByteArray?
}