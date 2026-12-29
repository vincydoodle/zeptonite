package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.ZptGlobals.injectInfo
import dev.vincydoodle.zeptonite.ZptGlobals.withFabric
import dev.vincydoodle.zeptonite.ZptGlobals.putDebug
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import dev.vincydoodle.zeptonite.api.multiplexing.BlockMultiplexer
import dev.vincydoodle.zeptonite.api.multiplexing.ItemMultiplexer
import dev.vincydoodle.zeptonite.api.multiplexing.Multiplexer
import dev.vincydoodle.zeptonite.api.multiplexing.SingleMethodMultiplexer
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URL
import java.net.URLClassLoader
import java.net.URLConnection
import java.net.URLStreamHandler
import java.util.Collections
import java.util.Enumeration

// Seed 1859190947725591260 on 26.4.1 for huge Poplar forest at spawn

object Multiplexers {
    @JvmStatic val map: MutableMap<String, MutableList<Multiplexer>> = mutableMapOf()
    @JvmStatic val blockMultiplexers: MutableList<Any> = mutableListOf()
    @JvmStatic val itemMultiplexers: MutableList<Any> = mutableListOf()
    @JvmStatic val registeredHooks: MutableSet<String> = mutableSetOf()

    @JvmStatic
    fun register(vararg multiplexers: Multiplexer) {
        multiplexers.forEach { m ->
            when (m.javaClass.name) {
                "dev.vincydoodle.zeptonite.api.multiplexing.BlockMultiplexer" -> blockMultiplexers.add(m)
                "dev.vincydoodle.zeptonite.api.multiplexing.ItemMultiplexer" -> itemMultiplexers.add(m)
                else -> m.targetClasses.forEach {
                    map.getOrPut(it.replace('.', '/')) { mutableListOf() }.add(m)
                }
            }
        }
    }

    @JvmStatic
    fun registerClinitHook(targetClass: String, superClass: String, methodToInject: String) {
        if (!registeredHooks.add("$targetClass#$superClass.$methodToInject")) return
        register(SingleMethodMultiplexer(targetClass, "<clinit>", "()V") { mv ->
            object : MethodVisitor(Opcodes.ASM9, mv) {
                override fun visitInsn(opcode: Int) {
                    if (opcode == Opcodes.RETURN) {
                        mv.visitMethodInsn(Opcodes.INVOKESTATIC, superClass, methodToInject, "()V", false)
                        zptout.injectInfo("$superClass$$methodToInject@$targetClass")
                    }
                    super.visitInsn(opcode)
                }
            }
        })
    }
}
class EntanglementEngine(urls: Array<URL>, parent: ClassLoader): URLClassLoader(urls, parent) {
    fun addModJar(url: URL) {
        addURL(url)
    }

    fun manipulateByteArray(path: String, overrideBytes: ByteArray? = null): ByteArray? {
        var zeptoBytes = overrideBytes?: (super.findResource("$path.class")?.openStream()?.use { it.readBytes() }
            ?: return null)

        for (multiplexer in Multiplexers.map[path]?: listOf<Multiplexer>().toList()) {
            zeptoBytes = multiplexer.manipulate(path, zeptoBytes)?: zeptoBytes
        }
        return zeptoBytes
    }

    private val domainCache = HashMap<String, java.security.ProtectionDomain>()

    override fun findClass(name: String): Class<*> {
        if (withFabric && (name == "dev.vincydoodle.zeptonite.Zeptonite" || name.startsWith("dev.vincydoodle.zeptonite.injections."))) {
            throw ClassNotFoundException(name)
        }

        val path = name.replace('.', '/')
        val resUrl = super.findResource("$path.class")?: throw ClassNotFoundException(name)
        val rawBytes = resUrl.openStream().use { it.readBytes() }

        val zeptoBytes = if (path in Multiplexers.map) {
            zptout.putDebug("Intercepting $name")
            manipulateByteArray(path, rawBytes)?: rawBytes
        } else {
            rawBytes
        }

        val pkg = name.substringBeforeLast('.', "")
        if (pkg.isNotEmpty() && getDefinedPackage(pkg) == null) {
            definePackage(pkg, null, null, null, null, null, null, null)
        }

        val jarKey = resUrl.toString().substringBefore("!/")
        val domain = domainCache.computeIfAbsent(jarKey) {
            val jarUrl = if (resUrl.protocol == "jar") {
                (resUrl.openConnection() as? java.net.JarURLConnection)?.jarFileURL?: resUrl
            } else {
                @Suppress("DEPRECATION")
                URL(resUrl.toString().removeSuffix("$path.class"))
            }
            java.security.ProtectionDomain(java.security.CodeSource(jarUrl, null as Array<java.security.CodeSigner>?), null)
        }

        return defineClass(name, zeptoBytes, 0, zeptoBytes.size, domain)
    }

    companion object {
        private val sharedLoaderClasses = setOf(
            "dev.vincydoodle.zeptonite.Multiplexers",
            "dev.vincydoodle.zeptonite.Entanglement",
            "dev.vincydoodle.zeptonite.ZptGlobals",
            "dev.vincydoodle.zeptonite.ModDetection",
            $$"dev.vincydoodle.zeptonite.ModDetection$ModMetadata",
            "dev.vincydoodle.zeptonite.api.multiplexing.Multiplexer",
            "dev.vincydoodle.zeptonite.injections.FabricKnotInjectionsKt"
        )
    }


    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        if (name in sharedLoaderClasses ||
            name.startsWith("kotlin.") ||
            name.startsWith("dev.vincydoodle.zeptonite.shadow.asm.")) {
            return getSystemClassLoader().loadClass(name).also {
                if (resolve) resolveClass(it)
            }
        }
        return super.loadClass(name, resolve)
    }

    override fun getResourceAsStream(name: String): InputStream? {
        if (name.endsWith(".class")) {
            val path: String = name.removeSuffix(".class").replace('.', '/')

            if (path in Multiplexers.map) {
                val zeptoBytes: ByteArray = manipulateByteArray(path)?: return super.getResourceAsStream(name)

                return ByteArrayInputStream(zeptoBytes)
            }
        }

        return super.getResourceAsStream(name)
    }

    override fun findResource(name: String): URL? {
        if (name.endsWith(".class")) {
            val path: String = name.removeSuffix(".class").replace('.', '/')

            if (path in Multiplexers.map) {
                val zeptoBytes: ByteArray = manipulateByteArray(path)?: return super.findResource(name)
                @Suppress("DEPRECATION")
                return URL("entanglement", "", -1, "/$name", object: URLStreamHandler() {
                    override fun openConnection(u: URL): URLConnection {
                        return object: URLConnection(u) {
                            override fun connect() {}
                            override fun getInputStream(): InputStream = ByteArrayInputStream(zeptoBytes)
                        }
                    }
                })
            }
        }

        return super.findResource(name)
    }

    override fun findResources(name: String): Enumeration<URL> {
        if (name.endsWith(".class")) {
            val path: String = name.removeSuffix(".class").replace('.', '/')

            if (path in Multiplexers.map) {
                val url: URL? = findResource(name)
                if (url != null) {
                    return Collections.enumeration(listOf(url))
                }
            }
        }

        return super.findResources(name)
    }
}