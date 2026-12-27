package dev.vincydoodle.zeptonite.api.manipulation

import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.McPaths.desc
import dev.vincydoodle.zeptonite.ZptGlobals
import dev.vincydoodle.zeptonite.ZptGlobals.blockClassesMap
import dev.vincydoodle.zeptonite.ZptGlobals.blockPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.itemPropertiesMap
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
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
import java.lang.reflect.Method

fun BlockManipulator.withProperties(classPath: String): BlockManipulator = apply {
    val memberSplit = classPath.lastIndexOf('$').takeIf { it != -1 }
        ?: classPath.lastIndexOf('#').takeIf { it != -1 }
        ?: classPath.lastIndexOf('.')

    require(memberSplit > 0 && memberSplit < classPath.lastIndex) {
        $$"Invalid classPath '$$classPath'. It should be like 'com.example.mod.ModBlocks$coolBlockProperties'"
    }

    val className = classPath.substring(0, memberSplit)
    val methodName = classPath.substring(memberSplit + 1)

    val ownerClass = Class.forName(className, false, BlockManipulator::class.java.classLoader)
    val method = ownerClass.getDeclaredMethod(methodName)
    val callType = if (java.lang.reflect.Modifier.isStatic(method.modifiers)) "STATIC" else "OBJECT"

    blockPropertiesMap[key] = $$"$$callType:$$className$$$methodName"
}

fun BlockManipulator.asClass(classPath: String): BlockManipulator = apply {
    val classType = Class.forName(classPath, false, BlockManipulator::class.java.classLoader)

    require(Block::class.java.isAssignableFrom(classType)) {
        "Class '$classPath' must extend ${McPaths.BLOCK}"
    }

    val hasValidCtor = runCatching {
        classType.getDeclaredConstructor(BlockBehaviour.Properties::class.java)
    }.isSuccess

    require(hasValidCtor) {
        "Class '$classPath' must take only a BlockBehaviour.Properties"
    }

    blockClassesMap[key] = classType.name
}


class BlockManipulator @JvmOverloads constructor(
    modId: String,
    blockId: String,
    val withBlockItem: Boolean = true
): Manipulator(listOf(McPaths.BLOCKS, if (withBlockItem) McPaths.BLOCK_ITEM_IDS else McPaths.BLOCK_IDS)) {
    val namespace = modId.lowercase()
    val name = blockId.lowercase()
    val key = "$namespace:$name"

    val internalBlockName: String = (if (ZptGlobals.withFabric) "ZPT_" else "") + "${namespace}_${name}".uppercase()
    val internalClassName: String by lazy(LazyThreadSafetyMode.NONE) {
        (blockClassesMap[key]?: McPaths.BLOCK).replace('.', '/')
    }


    companion object {

        @JvmStatic
        private fun getProperties(target: String): Pair<Method, Any?> {
            val typeSplit = target.indexOf(':')
            val memberSplit = target.lastIndexOf('$')
            require(typeSplit != -1 && memberSplit != -1) { "Invalid target: '$target'" }

            val callType = target.take(typeSplit)
            val className = target.substring(typeSplit + 1, memberSplit)
            val methodName = target.substring(memberSplit + 1)

            val ownerClass = Class.forName(className, true, BlockManipulator::class.java.classLoader)
            val method = ownerClass.getDeclaredMethod(methodName).apply { isAccessible = true }
            val instance = if (callType == "OBJECT") {
                ownerClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            } else null

            return Pair(method, instance)
        }

        @Suppress("unused")
        @JvmStatic
        fun getBlockProperties(target: String): BlockBehaviour.Properties {
            val (first, second) = getProperties(target)
            return first.invoke(second) as BlockBehaviour.Properties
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
        fun getItemProperties(target: String): Item.Properties {
            val (first, second) = getProperties(target)
            return first.invoke(second) as Item.Properties
        }


        @Suppress("unused")
        @JvmStatic
        fun registerAutoBlockItem(id: BlockItemId, block: Block) {
            val key = id.item().identifier().toString()
            val target = itemPropertiesMap[key]
            val props = if (target != null) getItemProperties(target) else Item.Properties()

            val item = BlockItem(block, props.setId(id.item()).useBlockDescriptionPrefix())
            Registry.register(BuiltInRegistries.ITEM, id.item(), item)
            item.registerBlocks(Item.BY_BLOCK, item)
        }
    }

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray? {
        when (className) {
            McPaths.BLOCKS -> {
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
                                        if (withBlockItem) {
                                            mv.visitFieldInsn(
                                                Opcodes.GETSTATIC,
                                                McPaths.BLOCK_ITEM_IDS,
                                                internalBlockName,
                                                McPaths.BLOCK_ITEM_ID.desc()
                                            )
                                        } else {
                                            mv.visitFieldInsn(
                                                Opcodes.GETSTATIC,
                                                McPaths.BLOCK_IDS,
                                                internalBlockName,
                                                McPaths.RESOURCE_KEY.desc()
                                            )
                                        }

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
                                                "(${McPaths.BLOCK_PROPERTIES.desc()})V",
                                                false
                                            ),
                                            Type.getType("(${McPaths.BLOCK_PROPERTIES.desc()})${McPaths.BLOCK.desc()}")
                                        )

                                        // Construct block properties
                                        if (blockPropertiesMap.containsKey(key)) {
                                            mv.visitLdcInsn(blockPropertiesMap[key])
                                            mv.visitMethodInsn(
                                                Opcodes.INVOKESTATIC,
                                                "dev/vincydoodle/zeptonite/api/manipulation/BlockManipulator",
                                                "getBlockProperties",
                                                "(Ljava/lang/String;)${McPaths.BLOCK_PROPERTIES.desc()}",
                                                false
                                            )
                                        } else {
                                            mv.visitMethodInsn(
                                                Opcodes.INVOKESTATIC,
                                                McPaths.BLOCK_PROPERTIES,
                                                "of",
                                                "()${McPaths.BLOCK_PROPERTIES.desc()}",
                                                false
                                            )
                                        }
                                        // Register block to Minecraft
                                        val idDesc = if (withBlockItem) McPaths.BLOCK_ITEM_ID.desc() else McPaths.RESOURCE_KEY.desc()
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            McPaths.BLOCKS,
                                            "register",
                                            "(${idDesc}Ljava/util/function/Function;${McPaths.BLOCK_PROPERTIES.desc()})${McPaths.BLOCK.desc()}",
                                            false
                                        )

                                        // Store block in Blocks
                                        mv.visitFieldInsn(
                                            Opcodes.PUTSTATIC,
                                            McPaths.BLOCKS,
                                            internalBlockName,
                                            McPaths.BLOCK.desc()
                                        )

                                        // Register every single provided blockstate
                                        mv.visitFieldInsn(
                                            Opcodes.GETSTATIC,
                                            McPaths.BLOCKS,
                                            internalBlockName,
                                            McPaths.BLOCK.desc()
                                        )
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            "dev/vincydoodle/zeptonite/api/manipulation/BlockManipulator",
                                            "registerBlockstates",
                                            "(${McPaths.BLOCK.desc()})V",
                                            false
                                        )

                                        // Register BlockItem (when enabled)
                                        if (withBlockItem) {
                                            mv.visitFieldInsn(Opcodes.GETSTATIC, 
                                                McPaths.BLOCK_ITEM_IDS, internalBlockName, 
                                                McPaths.BLOCK_ITEM_ID.desc()
                                            )
                                            mv.visitFieldInsn(Opcodes.GETSTATIC, McPaths.BLOCKS, internalBlockName, McPaths.BLOCK.desc())
                                            mv.visitMethodInsn(
                                                Opcodes.INVOKESTATIC,
                                                "dev/vincydoodle/zeptonite/api/manipulation/BlockManipulator",
                                                "registerAutoBlockItem",
                                                "(${McPaths.BLOCK_ITEM_ID.desc()}${McPaths.BLOCK.desc()})V",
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
                                McPaths.BLOCK.desc(),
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

            McPaths.BLOCK_ITEM_IDS -> {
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
                                        // Get block and blockItem Identifier
                                        mv.visitLdcInsn(namespace)
                                        mv.visitLdcInsn(this@BlockManipulator.name)
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            McPaths.IDENTIFIER,
                                            "fromNamespaceAndPath",
                                            "(Ljava/lang/String;Ljava/lang/String;)${McPaths.IDENTIFIER.desc()}",
                                            false
                                        )
                                        mv.visitInsn(Opcodes.DUP)

                                        // Create blockItemId
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            McPaths.BLOCK_ITEM_ID,
                                            "create",
                                            "(${McPaths.IDENTIFIER.desc()}${McPaths.IDENTIFIER.desc()})${McPaths.BLOCK_ITEM_ID.desc()}",
                                            false
                                        )

                                        // save blockItemId to BlockItemIds
                                        mv.visitFieldInsn(
                                            Opcodes.PUTSTATIC,
                                            McPaths.BLOCK_ITEM_IDS,
                                            internalBlockName,
                                            McPaths.BLOCK_ITEM_ID.desc()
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
                                McPaths.BLOCK_ITEM_ID.desc(),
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
                zptout.injectInfo("${namespace}:${name}@BlockItemIds")
                return writer.toByteArray()
            }
            McPaths.BLOCK_IDS -> {
                val reader = ClassReader(classfileBuffer)
                val writer = ClassWriter(reader, ClassWriter.COMPUTE_MAXS)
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
                                            McPaths.REGISTRIES,
                                            "BLOCK",
                                            McPaths.RESOURCE_KEY.desc()
                                        )
                                        mv.visitLdcInsn(namespace)
                                        mv.visitLdcInsn(this@BlockManipulator.name)
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            McPaths.IDENTIFIER,
                                            "fromNamespaceAndPath",
                                            "(Ljava/lang/String;Ljava/lang/String;)${McPaths.IDENTIFIER.desc()}",
                                            false
                                        )

                                        // Create it's ResourceKey
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            McPaths.RESOURCE_KEY,
                                            "create",
                                            "(${McPaths.RESOURCE_KEY.desc()}${McPaths.IDENTIFIER.desc()})${McPaths.RESOURCE_KEY.desc()}",
                                            false
                                        )

                                        // Save the ResourceKey to BlockIds
                                        mv.visitFieldInsn(
                                            Opcodes.PUTSTATIC,
                                            McPaths.BLOCK_IDS,
                                            internalBlockName,
                                            McPaths.RESOURCE_KEY.desc()
                                        )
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
                                McPaths.RESOURCE_KEY.desc(),
                                "L${McPaths.RESOURCE_KEY}<${McPaths.BLOCK.desc()}>;",
                                null
                            )?.visitEnd()
                        } else {
                            throw IllegalStateException(
                                buildString {
                                    append("Cannot inject blockId '$internalBlockName' into BlockIds because an ID with that name already exists.")
                                    append(" (Attempted by: ${namespace})")
                                }
                            )
                        }

                        super.visitEnd()
                    }
                }

                reader.accept(visitor, 0)
                zptout.injectInfo("${namespace}:${name}@BlockIds")
                return writer.toByteArray()
            }
            else -> {
                return null
            }
        }
    }
}