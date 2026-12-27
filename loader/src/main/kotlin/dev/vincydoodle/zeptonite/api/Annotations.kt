package dev.vincydoodle.zeptonite.api

import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.ZptGlobals.blockClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.blockPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.itemClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.itemPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.putError
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import io.github.classgraph.AnnotationInfo
import io.github.classgraph.ClassGraph
import io.github.classgraph.ClassInfo
import io.github.classgraph.MethodInfo
import java.io.File

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class WithProperties(
    @Suppress("unused") val namespace: String,
    @Suppress("unused") val name: String
)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class AsClass(
    @Suppress("unused") val namespace: String,
    @Suppress("unused") val name: String
)

private val BLOCK_JAVA_NAME = McPaths.BLOCK.replace('/', '.')
private val ITEM_JAVA_NAME = McPaths.ITEM.replace('/', '.')
private val BLOCK_PROPERTIES_JAVA_NAME = McPaths.BLOCK_PROPERTIES.replace('/', '.')
private val ITEM_PROPERTIES_JAVA_NAME = McPaths.ITEM_PROPERTIES.replace('/', '.')

private fun MethodInfo.hasValidPropertySignature(expectedReturnType: String): Boolean =
    parameterInfo.isEmpty() &&
            typeSignatureOrTypeDescriptor.resultType.toString() == expectedReturnType &&
            (isStatic || classInfo.hasDeclaredField("INSTANCE"))

private fun ClassInfo.isValidSubclassWithSingleArgCtor(superclass: String, paramType: String): Boolean =
    !isAbstract &&
            !isInterface &&
            (!isInnerClass || isStatic) &&
            extendsSuperclass(superclass) &&
            declaredConstructorInfo.any { ctor ->
                !ctor.isPrivate &&
                        ctor.parameterInfo.size == 1 &&
                        ctor.parameterInfo[0].typeSignatureOrTypeDescriptor.toString() == paramType
            }

private fun AnnotationInfo.toResourceKey(): String {
    val params = parameterValues
    return "${params.getValue("namespace")}:${params.getValue("name")}"
}

fun scanAnnotations(jarFiles: List<File>) {
    if (jarFiles.isEmpty()) return

    val propsAnnotation = WithProperties::class.java.name
    val classAnnotation = AsClass::class.java.name

    ClassGraph()
        .enableAnnotationInfo()
        .enableClassInfo()
        .enableMethodInfo()
        .enableFieldInfo()
        .enableExternalClasses()
        .overrideClasspath(jarFiles)
        .scan()
        .use { scanResult ->
            for (classInfo in scanResult.getClassesWithMethodAnnotation(propsAnnotation)) {
                for (methodInfo in classInfo.methodInfo) {
                    val annotationInfo = methodInfo.getAnnotationInfo(propsAnnotation) ?: continue
                    val key = annotationInfo.toResourceKey()
                    val callType = if (methodInfo.isStatic) "STATIC" else "OBJECT"
                    val target = "$callType:${classInfo.name}$${methodInfo.name}"

                    when {
                        methodInfo.hasValidPropertySignature(BLOCK_PROPERTIES_JAVA_NAME) ->
                            blockPropertiesMap[key] = target
                        methodInfo.hasValidPropertySignature(ITEM_PROPERTIES_JAVA_NAME) ->
                            itemPropertiesMap[key] = target
                        else ->
                            zptout.putError("Invalid @WithProperties at ${classInfo.name}#${methodInfo.name}")
                    }
                }
            }

            for (classInfo in scanResult.getClassesWithAnnotation(classAnnotation)) {
                val annotationInfo = classInfo.getAnnotationInfo(classAnnotation) ?: continue
                val key = annotationInfo.toResourceKey()

                when {
                    classInfo.isValidSubclassWithSingleArgCtor(BLOCK_JAVA_NAME, BLOCK_PROPERTIES_JAVA_NAME) ->
                        blockClassesMap[key] = classInfo.name
                    classInfo.isValidSubclassWithSingleArgCtor(ITEM_JAVA_NAME, ITEM_PROPERTIES_JAVA_NAME) ->
                        itemClassesMap[key] = classInfo.name
                    else ->
                        zptout.putError("Invalid @AsClass at ${classInfo.name}")
                }
            }
        }
}