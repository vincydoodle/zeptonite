package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.ZptGlobals.injectinfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import net.minecraft.resources.Identifier
import net.minecraft.world.level.block.Block
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class BlockItemManipulator(
    val id: Identifier
): Manipulator("world/item/Items") {
    val internalRegistryId: String = id.path
    val internalBlockName: String = "${id.namespace}_${id.path}".uppercase()

    override fun entangle(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (className == "net/minecraft/world/item/Items") {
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

                                    mv.visitFieldInsn(
                                        Opcodes.GETSTATIC,
                                        "net/minecraft/world/level/block/Blocks",
                                        internalBlockName,
                                        "Lnet/minecraft/world/level/block/Block;"
                                    )

                                    // Register blockitem to Minecraft
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "net/minecraft/world/item/Items",
                                        "registerBlock",
                                        "(Lnet/minecraft/references/BlockItemId;Lnet/minecraft/world/level/block/Block;)Lnet/minecraft/world/item/Item;",
                                        false
                                    )

                                    // Store block in Blocks
                                    mv.visitFieldInsn(
                                        Opcodes.PUTSTATIC,
                                        "net/minecraft/world/item/Items",
                                        internalBlockName,
                                        "Lnet/minecraft/world/item/Item;"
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
                            "Lnet/minecraft/world/item/Item;",
                            null,
                            null
                        )?.visitEnd()
                    } else {
                        throw IllegalStateException(
                            buildString {
                                append("Cannot inject blockItem '$internalBlockName' into Items because a item with that name already exists.")
                                append(" (Attempted by: ${id.namespace})")
                            }
                        )
                    }

                    super.visitEnd()
                }
            }

            reader.accept(visitor, 0)
            zptout.injectinfo("$internalBlockName(BlockItem)@Items")
            return writer.toByteArray()
        } else {
            return null
        }
    }
}