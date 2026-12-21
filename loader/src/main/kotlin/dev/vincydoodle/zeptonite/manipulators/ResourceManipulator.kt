package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.Zeptonite
import dev.vincydoodle.zeptonite.ZptGlobals.injectinfo
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import net.minecraft.network.chat.Component
import net.minecraft.server.packs.FilePackResources
import net.minecraft.server.packs.PackLocationInfo
import net.minecraft.server.packs.PackSelectionConfig
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.PathPackResources
import net.minecraft.server.packs.repository.Pack
import net.minecraft.server.packs.repository.PackSource
import net.minecraft.server.packs.repository.RepositorySource
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.nio.file.Files
import java.nio.file.Paths
import java.util.Optional

class ResourceManipulator(
    private val packId: String,
    private val displayName: String
) : Manipulator("server/packs/repository/PackRepository") {

    companion object {
        @JvmStatic
        fun appendZeptoniteSource(
            sources: Array<RepositorySource>,
            packId: String,
            displayName: String
        ): Array<RepositorySource> {
            val codeUri = Zeptonite::class.java.protectionDomain.codeSource.location.toURI()
            val modPath = Paths.get(codeUri)

            val customSource = RepositorySource { consumer ->
                val locationInfo = PackLocationInfo(
                    packId,
                    Component.literal(displayName),
                    PackSource.BUILT_IN,
                    Optional.empty()
                )

                val resourcesSupplier = if (Files.isDirectory(modPath)) {
                    PathPackResources.PathResourcesSupplier(modPath)
                } else {
                    FilePackResources.FileResourcesSupplier(modPath)
                }

                val selectionConfig = PackSelectionConfig(true, Pack.Position.TOP, true)

                val pack = Pack.readMetaAndCreate(
                    locationInfo,
                    resourcesSupplier,
                    PackType.CLIENT_RESOURCES,
                    selectionConfig
                )

                if (pack != null) {
                    consumer.accept(pack)
                }
            }

            return sources + customSource
        }
    }

    override fun entangle(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (className != "net/minecraft/server/packs/repository/PackRepository") return null

        val reader = ClassReader(classfileBuffer)
        val writer = ClassWriter(reader, ClassWriter.COMPUTE_MAXS)

        val visitor = object : ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitMethod(
                access: Int,
                name: String?,
                descriptor: String?,
                signature: String?,
                exceptions: Array<out String>?
            ): MethodVisitor? {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)

                // PackRepository(RepositorySource... sources) compiles to ([Lnet/minecraft/server/packs/repository/RepositorySource;)V
                if (name == "<init>" && descriptor == "([Lnet/minecraft/server/packs/repository/RepositorySource;)V") {
                    return object : MethodVisitor(Opcodes.ASM9, mv) {
                        override fun visitCode() {
                            super.visitCode()
                            // Replace local var 1 (sources array) right at the top of the constructor
                            mv.visitVarInsn(Opcodes.ALOAD, 1)
                            mv.visitLdcInsn(packId)
                            mv.visitLdcInsn(displayName)
                            mv.visitMethodInsn(
                                Opcodes.INVOKESTATIC,
                                "dev/vincydoodle/zeptonite/manipulators/ResourceManipulator",
                                "appendZeptoniteSource",
                                "([Lnet/minecraft/server/packs/repository/RepositorySource;Ljava/lang/String;Ljava/lang/String;)[Lnet/minecraft/server/packs/repository/RepositorySource;",
                                false
                            )
                            mv.visitVarInsn(Opcodes.ASTORE, 1)
                        }
                    }
                }
                return mv
            }
        }

        reader.accept(visitor, 0)
        zptout.injectinfo("$packId@PackRepository")
        return writer.toByteArray()
    }
}
