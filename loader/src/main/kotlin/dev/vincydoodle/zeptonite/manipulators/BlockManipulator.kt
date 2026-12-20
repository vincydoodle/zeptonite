package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.ZptGlobals.injectinfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.references.BlockItemId
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.BlockState
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import kotlin.reflect.KClass

class BlockManipulator(
    val id: Identifier,
    val type: KClass<out Block> = Block::class,
    val autoBlockItem: Boolean = true,
    blockProperties: () -> BlockBehaviour.Properties = { BlockBehaviour.Properties.of() }
): Manipulator("world/level/block/Blocks", "references/BlockItemIds", "world/item/Items") {

    val properties = blockProperties().setId(ResourceKey.create(Registries.BLOCK, id))
    val internalBlockName: String = "${id.namespace}_${id.path}".uppercase()
    val internalClassName: String
        get() = type.java.name.replace('.', '/')

    companion object {
        private val registeredBlocks: MutableList<BlockManipulator> = mutableListOf<BlockManipulator>()

        @JvmStatic
        fun getProperties(index: Int): BlockBehaviour.Properties {
            return registeredBlocks[index].properties
        }

        @JvmStatic
        fun registerBlockstates(block: Block) {
            block.stateDefinition.possibleStates.forEach {
                Block.BLOCK_STATE_REGISTRY.add(it)
                it.initCache()
            }
        }

        @JvmStatic
        fun registerAutoBlockItem(id: BlockItemId, block: Block) {
            val item = BlockItem(block, Item.Properties().setId(id.item()).useBlockDescriptionPrefix())
            Registry.register(BuiltInRegistries.ITEM, id.item(), item)
            item.registerBlocks(Item.BY_BLOCK, item)
        }
    }

    private val blockIndex: Int = synchronized(registeredBlocks) {
        registeredBlocks.add(this)
        registeredBlocks.lastIndex
    }

    override fun entangle(className: String, classfileBuffer: ByteArray): ByteArray? {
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

                                        // Start construct block properties
                                        mv.visitLdcInsn(blockIndex)
                                        mv.visitMethodInsn(
                                            Opcodes.INVOKESTATIC,
                                            "dev/vincydoodle/zeptonite/manipulators/BlockManipulator",
                                            "getProperties",
                                            $$"(I)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;",
                                            false
                                        )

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
                                            "dev/vincydoodle/zeptonite/manipulators/BlockManipulator",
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
                                                "dev/vincydoodle/zeptonite/manipulators/BlockManipulator",
                                                "registerAutoBlockItem",
                                                "(Lnet/minecraft/references/BlockItemId;Lnet/minecraft/world/level/block/Block;)V",
                                                false
                                            )
                                            zptout.injectinfo("$internalBlockName(BlockItem)@Items")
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
                                    append(" (Attempted by: ${id.namespace})")
                                }
                            )
                        }

                        super.visitEnd()
                    }
                }

                reader.accept(visitor, 0)
                zptout.injectinfo("$internalBlockName@Blocks")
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
                                        mv.visitLdcInsn(id.namespace)
                                        mv.visitLdcInsn(id.path.lowercase())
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
                                    append(" (Attempted by: ${id.namespace})")
                                }
                            )
                        }

                        super.visitEnd()
                    }
                }

                reader.accept(visitor, 0)
                zptout.injectinfo("${id.namespace}:${id.path.lowercase()}@BlockItemIds")
                return writer.toByteArray()
            }
            else -> {
                return null
            }
        }
    }
}