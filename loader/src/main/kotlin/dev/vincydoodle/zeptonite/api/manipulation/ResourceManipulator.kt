package dev.vincydoodle.zeptonite.api.manipulation

import dev.vincydoodle.zeptonite.McPaths
import dev.vincydoodle.zeptonite.McPaths.desc
import dev.vincydoodle.zeptonite.Zeptonite
import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.withFabric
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
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Optional

class ResourceManipulator @JvmOverloads constructor(
    private val packId: String,
    private val displayName: String,
    private val modJarPath: Path = detectCallerJar()
) : Manipulator(listOf(McPaths.PACK_REPO)) {
    companion object {
        @JvmStatic
        private fun detectCallerJar(): Path {
            val callerClass = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk { frames ->
                frames.map { it.declaringClass }
                    .filter { it != ResourceManipulator::class.java && it != Companion::class.java }
                    .findFirst()
                    .orElse(Zeptonite::class.java)
            }
            return Paths.get(callerClass!!.protectionDomain.codeSource.location.toURI())
        }
        
        @Suppress("unused")
        @JvmStatic
        fun appendZeptoniteSource(
            sources: Array<RepositorySource>,
            packId: String,
            displayName: String,
            jarPathStr: String
        ): Array<RepositorySource> {
            val modPath = Paths.get(jarPathStr)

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

    override fun manipulate(className: String, classfileBuffer: ByteArray): ByteArray? {
        if (withFabric) return null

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

                if (name == "<init>" && descriptor == "([${McPaths.REPOSITORY_SOURCE.desc()})V") {
                    return object : MethodVisitor(Opcodes.ASM9, mv) {
                        override fun visitCode() {
                            mv.visitVarInsn(Opcodes.ALOAD, 1)
                            mv.visitLdcInsn(packId)
                            mv.visitLdcInsn(displayName)
                            mv.visitLdcInsn(modJarPath.toAbsolutePath().toString())
                            mv.visitMethodInsn(
                                Opcodes.INVOKESTATIC,
                                "dev/vincydoodle/zeptonite/api/manipulation/ResourceManipulator",
                                "appendZeptoniteSource",
                                "([${McPaths.REPOSITORY_SOURCE.desc()}Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)[${McPaths.REPOSITORY_SOURCE.desc()}",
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
        zptout.injectInfo("$packId@PackRepository")
        return writer.toByteArray()
    }
}
