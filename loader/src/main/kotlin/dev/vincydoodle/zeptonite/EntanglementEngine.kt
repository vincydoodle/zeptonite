package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.ZptGlobals.withFabric
import dev.vincydoodle.zeptonite.ZptGlobals.putDebug
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import dev.vincydoodle.zeptonite.api.Manipulator
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URL
import java.net.URLClassLoader
import java.net.URLConnection
import java.net.URLStreamHandler
import java.util.Collections
import java.util.Enumeration

// Seed 1859190947725591260 on 26.4.1 for huge Poplar forest at spawn

object Manipulators {
    @JvmStatic var map: MutableMap<String, MutableList<Manipulator>> = mutableMapOf()
    @JvmStatic
    fun register(vararg manipulators: Manipulator) {
        manipulators.forEach { m ->
            m.targetClasses.forEach { target ->
                map.getOrPut(target.replace('.', '/')) { mutableListOf() }.add(m)
            }
        }
    }

    @JvmStatic
    fun entangleClassBytes(className: String, bytes: ByteArray?): ByteArray? {
        if (bytes == null) return null
        val path = className.replace('.', '/')
        if (path !in map) return bytes

        var current: ByteArray = bytes
        for (manipulator in map[path] ?: return bytes) {
            current = manipulator.manipulate(path, current) ?: current
        }
        return current
    }
}

class EntanglementEngine(urls: Array<URL>, parent: ClassLoader): URLClassLoader(urls, parent) {
    fun addModJar(url: URL) {
        addURL(url)
    }

    fun manipulateByteArray(path: String, overrideBytes: ByteArray? = null): ByteArray? {
        var zeptoBytes = overrideBytes?: (super.findResource("$path.class")?.openStream()?.use { it.readBytes() }
            ?: return null)

        for (manipulator in Manipulators.map[path]?: listOf<Manipulator>().toList()) {
            zeptoBytes = manipulator.manipulate(path, zeptoBytes)?: zeptoBytes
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

        val zeptoBytes = if (path in Manipulators.map) {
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
                (resUrl.openConnection() as? java.net.JarURLConnection)?.jarFileURL ?: resUrl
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
            "dev.vincydoodle.zeptonite.Manipulators",
            "dev.vincydoodle.zeptonite.Entanglement",
            "dev.vincydoodle.zeptonite.ZptGlobals",
            "dev.vincydoodle.zeptonite.ModDetection",
            $$"dev.vincydoodle.zeptonite.ModDetection$ModMetadata",
            "dev.vincydoodle.zeptonite.api.Manipulator"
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

            if (path in Manipulators.map) {
                val zeptoBytes: ByteArray = manipulateByteArray(path)?: return super.getResourceAsStream(name)

                return ByteArrayInputStream(zeptoBytes)
            }
        }

        return super.getResourceAsStream(name)
    }

    override fun findResource(name: String): URL? {
        if (name.endsWith(".class")) {
            val path: String = name.removeSuffix(".class").replace('.', '/')

            if (path in Manipulators.map) {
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

            if (path in Manipulators.map) {
                val url: URL? = findResource(name)
                if (url != null) {
                    return Collections.enumeration(listOf(url))
                }
            }
        }

        return super.findResources(name)
    }
}