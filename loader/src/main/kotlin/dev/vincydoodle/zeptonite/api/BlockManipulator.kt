package dev.vincydoodle.zeptonite.api

import dev.vincydoodle.zeptonite.ZptGlobals.blockClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.blockPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.entanglementEngine
import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import io.github.classgraph.ClassGraph
import io.github.classgraph.ClassInfo
import io.github.classgraph.MethodInfo
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.references.BlockItemId
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockBehaviour
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.io.File

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class EntangleBlockProperties(
    @Suppress("unused") val namespace: String,
    @Suppress("unused") val name: String
)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class EntangleBlockClass(
    @Suppress("unused") val namespace: String,
    @Suppress("unused") val name: String
)

private val MethodInfo.isValidBlockProperties: Boolean
    get() = parameterInfo.isEmpty() &&
            typeSignatureOrTypeDescriptor.resultType.toString() == $$"net.minecraft.world.level.block.state.BlockBehaviour$Properties" &&
            (isStatic || classInfo.hasDeclaredField("INSTANCE"))

private val ClassInfo.isValidBlockClass: Boolean
    get() = !isAbstract &&
            !isInterface &&
            (!isInnerClass || isStatic) &&
            extendsSuperclass("net.minecraft.world.level.block.Block") &&
            declaredConstructorInfo.any { ctor ->
                !ctor.isPrivate &&
                        ctor.parameterInfo.size == 1 &&
                        ctor.parameterInfo[0].typeSignatureOrTypeDescriptor.toString() == $$"net.minecraft.world.level.block.state.BlockBehaviour$Properties"
            }

fun scanBlockProperties(jarFiles: List<File>) {
    if (jarFiles.isEmpty()) return

    val annotationName = EntangleBlockProperties::class.java.name

    ClassGraph()
        .enableAnnotationInfo()
        .enableClassInfo()
        .enableMethodInfo()
        .enableFieldInfo()
        .enableExternalClasses()
        .ignoreClassVisibility()
        .ignoreMethodVisibility()
        .ignoreFieldVisibility()
        .overrideClasspath(jarFiles)
        .scan()
        .use { scanResult ->
            for (classInfo in scanResult.getClassesWithMethodAnnotation(annotationName)) {
                for (methodInfo in classInfo.methodInfo) {
                    val annotationInfo = methodInfo.getAnnotationInfo(annotationName) ?: continue

                    require(methodInfo.isValidBlockProperties) {
                        "Function '${classInfo.name}.${methodInfo.name}()' must return a BlockBehavior.Property."
                    }

                    val params = annotationInfo.parameterValues
                    val key = "${params.getValue("namespace")}:${params.getValue("name")}"
                    val callType = if (methodInfo.isStatic) "STATIC" else "OBJECT"

                    blockPropertiesMap[key] = "$callType:${classInfo.name}$${methodInfo.name}"
                }
            }
        }
}

fun scanBlockClasses(jarFiles: List<File>) {
    if (jarFiles.isEmpty()) return

    val annotationName = EntangleBlockClass::class.java.name

    ClassGraph()
        .enableAnnotationInfo()
        .enableClassInfo()
        .enableMethodInfo()
        .enableExternalClasses()
        .ignoreClassVisibility()
        .ignoreMethodVisibility()
        .overrideClasspath(jarFiles)
        .scan()
        .use { scanResult ->
            for (classInfo in scanResult.getClassesWithAnnotation(annotationName)) {
                val annotationInfo = classInfo.getAnnotationInfo(annotationName) ?: continue

                require(classInfo.isValidBlockClass) {
                    "Class '${classInfo.name}' must be a Block class."
                }

                val params = annotationInfo.parameterValues
                val key = "${params.getValue("namespace")}:${params.getValue("name")}"

                blockClassesMap[key] = classInfo.name
            }
        }
}


class BlockManipulator @JvmOverloads constructor(
    val namespace: String,
    val name: String,
    val autoBlockItem: Boolean = true
): Manipulator(listOf("net.minecraft.world.level.block.Blocks", "net.minecraft.references.BlockItemIds")) {
    val internalBlockName: String = "${namespace}_${name}".uppercase()
    val internalClassName: String = (blockClassesMap["$namespace:$name"]?: "net.minecraft.world.level.block.Block").replace('.', '/')

    companion object {

        @Suppress("unused")
        @JvmStatic
        fun getProperties(target: String): BlockBehaviour.Properties {
            val typeSplit = target.indexOf(':')
            val memberSplit = target.lastIndexOf('$')
            require(typeSplit != -1 && memberSplit != -1) { "Invalid property target format: '$target'" }

            val callType = target.take(typeSplit)
            val className = target.substring(typeSplit + 1, memberSplit)
            val methodName = target.substring(memberSplit + 1)

            val ownerClass = Class.forName(className, true, BlockManipulator::class.java.classLoader)
            val method = ownerClass.getDeclaredMethod(methodName).apply { isAccessible = true }
            val instance = if (callType == "OBJECT") {
                ownerClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            } else null

            return method.invoke(instance) as BlockBehaviour.Properties
        }

        @Suppress("unused")
        @JvmStatic
        fun registerBlockstates(block: Block) {
            block.stateDefinition.possibleStates.forEach {
                Block.BLOCK_STATE_REGISTRY.add(it)
                it.initCache()
            }
        }

        @Suppress("unused")
        @JvmStatic
        fun registerAutoBlockItem(id: BlockItemId, block: Block) {
            val item = BlockItem(block, Item.Properties().setId(id.item()).useBlockDescriptionPrefix())
            Registry.register(BuiltInRegistries.ITEM, id.item(), item)
            item.registerBlocks(Item.BY_BLOCK, item)
        }
    }

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray? {
        when (className) {
            "net/minecraft/world/level/block/Blocks" -> {
                val reader: ClassReader = ClassReader(classfileBuffer)
                val writer: ClassWriter = ClassWriter(reader, ClassWriter.COMPUTE_MAXS)
                val existingFields = mutableSetOf<String>()
                val visitor = object : ClassVisitor(Opcodes.ASM9, writer) {
                    override fun visitField(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        value: Any?
                    ): FieldVisitor? {
                        existingFields.add(name?: "")
                        return super.visitField(access, name, descriptor, signature, value)
                    }

                    override fun visitMethod(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        exceptions: Array<out String>?
                    ): MethodVisitor? {
                        val mv = super.visitMethod(access, name, descriptor, signature, exceptions)

                        return if (name == "<clinit>" && descriptor == "()V") {
                            object : MethodVisitor(Opcodes.ASM9, mv) {
                                override fun visitInsn(opcode: Int) {
                                    if (opcode == Opcodes.RETURN) {
                                        // Get the block's ID
                                        mv.visitFieldInsn(
                                            Opcodes.GETSTATIC,
                                            "net/minecraft/references/BlockItemIds",
                                            internalBlockName,
                                            "Lnet/minecraft/references/BlockItemId;"
                                        )

                                        // Apply the type of block
                                        mv.visitInvokeDynamicInsn(
                                            "apply",
                                            "()Ljava/util/function/Function;",
                                            Handle(
                                                Opcodes.H_INVOKESTATIC,
                                                "java/lang/invoke/LambdaMetafactory",
                                                "metafactory",
                                                $$"(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
                                                false
                                            ),
                                            Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                                            Handle(
                                                Opcodes.H_NEWINVOKESPECIAL,
                                                internalClassName,
                                                "<init>",
                                                $$"(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V",
                                                false
                                            ),
                                            Type.getType($$"(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)Lnet/minecraft/world/level/block/Block;")
                                        )

                                        // Construct block properties
                                        if (blockPropertiesMap.containsKey("$namespace:${this@BlockManipulator.name}")) {
                                            mv.visitLdcInsn(blockPropertiesMap["$namespace:${this@BlockManipulator.name}"])
                                            mv.visitMethodInsn(
                                                Opcodes.INVOKESTATIC,
                                                "dev/vincydoodle/zeptonite/api/BlockManipulator",
                                                "getProperties",
                                                $$"(Ljava/lang/String;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;",
                                                false
                                            )
                                        } else {
                                            mv.visitMethodInsn(
                                                Opcodes.INVOKESTATIC,
                                                $$"net/minecraft/world/level/block/state/BlockBehaviour$Properties",
                                                "of",
                                                $$"()Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;",
                                                false
                                            )
                                        }
                                        // Register block to Minecraft
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            "net/minecraft/world/level/block/Blocks",
                                            "register",
                                            $$"(Lnet/minecraft/references/BlockItemId;Ljava/util/function/Function;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)Lnet/minecraft/world/level/block/Block;",
                                            false
                                        )

                                        // Store block in Blocks
                                        mv.visitFieldInsn(
                                            Opcodes.PUTSTATIC,
                                            "net/minecraft/world/level/block/Blocks",
                                            internalBlockName,
                                            "Lnet/minecraft/world/level/block/Block;"
                                        )

                                        // Register every single provided blockstate
                                        mv.visitFieldInsn(
                                            Opcodes.GETSTATIC,
                                            "net/minecraft/world/level/block/Blocks",
                                            internalBlockName,
                                            "Lnet/minecraft/world/level/block/Block;"
                                        )
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            "dev/vincydoodle/zeptonite/api/BlockManipulator",
                                            "registerBlockstates",
                                            "(Lnet/minecraft/world/level/block/Block;)V",
                                            false
                                        )

                                        // Register BlockItem (when enabled)
                                        if (autoBlockItem) {
                                            mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/references/BlockItemIds", internalBlockName, "Lnet/minecraft/references/BlockItemId;")
                                            mv.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/world/level/block/Blocks", internalBlockName, "Lnet/minecraft/world/level/block/Block;")
                                            mv.visitMethodInsn(
                                                Opcodes.INVOKESTATIC,
                                                "dev/vincydoodle/zeptonite/api/BlockManipulator",
                                                "registerAutoBlockItem",
                                                "(Lnet/minecraft/references/BlockItemId;Lnet/minecraft/world/level/block/Block;)V",
                                                false
                                            )
                                            zptout.injectInfo("$internalBlockName(BlockItem)@Items")
                                        }
                                    }
                                    super.visitInsn(opcode)
                                }
                            }
                        } else mv
                    }

                    override fun visitEnd() {
                        if (internalBlockName !in existingFields) {
                            super.visitField(
                                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                                internalBlockName,
                                "Lnet/minecraft/world/level/block/Block;",
                                null,
                                null
                            )?.visitEnd()
                        } else {
                            throw IllegalStateException(
                                buildString {
                                    append("Cannot inject block '$internalBlockName' into Blocks because a block with that name already exists.")
                                    append(" (Attempted by: ${namespace})")
                                }
                            )
                        }

                        super.visitEnd()
                    }
                }

                reader.accept(visitor, 0)
                zptout.injectInfo("$internalBlockName@Blocks")
                return writer.toByteArray()
            }

            "net/minecraft/references/BlockItemIds" -> {
                val reader: ClassReader = ClassReader(classfileBuffer)
                val writer: ClassWriter = ClassWriter(reader, ClassWriter.COMPUTE_MAXS)
                val existingFields = mutableSetOf<String>()
                val visitor = object : ClassVisitor(Opcodes.ASM9, writer) {
                    override fun visitField(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        value: Any?
                    ): FieldVisitor? {
                        existingFields.add(name ?: "")
                        return super.visitField(access, name, descriptor, signature, value)
                    }

                    override fun visitMethod(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        exceptions: Array<out String>?
                    ): MethodVisitor? {
                        val mv = super.visitMethod(access, name, descriptor, signature, exceptions)

                        return if (name == "<clinit>" && descriptor == "()V") {
                            object : MethodVisitor(Opcodes.ASM9, mv) {
                                override fun visitInsn(opcode: Int) {
                                    if (opcode == Opcodes.RETURN) {
                                        // Get block and blockItem Identifier
                                        mv.visitLdcInsn(namespace)
                                        mv.visitLdcInsn(this@BlockManipulator.name.lowercase())
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            "net/minecraft/resources/Identifier",
                                            "fromNamespaceAndPath",
                                            "(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/resources/Identifier;",
                                            false
                                        )
                                        mv.visitInsn(Opcodes.DUP)

                                        // Create blockItemId
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            "net/minecraft/references/BlockItemId",
                                            "create",
                                            "(Lnet/minecraft/resources/Identifier;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/references/BlockItemId;",
                                            false
                                        )

                                        // save blockItemId to BlockItemIds
                                        mv.visitFieldInsn(
                                            Opcodes.PUTSTATIC,
                                            "net/minecraft/references/BlockItemIds",
                                            internalBlockName,
                                            "Lnet/minecraft/references/BlockItemId;"
                                        )
                                    }
                                    super.visitInsn(opcode)
                                }
                            }
                        }
                        else mv
                    }

                    override fun visitEnd() {
                        if (internalBlockName !in existingFields) {
                            super.visitField(
                                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                                internalBlockName,
                                "Lnet/minecraft/references/BlockItemId;",
                                null,
                                null
                            )?.visitEnd()
                        } else {
                            throw IllegalStateException(
                                buildString {
                                    append("Cannot inject blockItemId '$internalBlockName' into BlockItemIds because an ID with that name already exists.")
                                    append(" (Attempted by: ${namespace})")
                                }
                            )
                        }

                        super.visitEnd()
                    }
                }

                reader.accept(visitor, 0)
                zptout.injectInfo("${namespace}:${name.lowercase()}@BlockItemIds")
                return writer.toByteArray()
            }
            else -> {
                return null
            }
        }
    }
}