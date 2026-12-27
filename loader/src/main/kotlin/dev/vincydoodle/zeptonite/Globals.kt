package dev.vincydoodle.zeptonite

import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.net.URLClassLoader
import java.nio.file.Path


object ZptGlobals {
    // Logging
    @JvmStatic val zptout: PrintStream = PrintStream(FileOutputStream(FileDescriptor.out))
    @JvmStatic val coloredText: Boolean = System.getProperty("zeptonite.color") == "true" || System.console() != null
    @JvmStatic fun PrintStream.put(msg: String) = if (coloredText) println("\u001B[96m[Zeptonite(INFO)]: $msg\u001B[0m") else println("[Zeptonite(INFO)]: $msg")
    @JvmStatic fun PrintStream.putDebug(msg: String) = if (coloredText) println("\u001B[36m[Zeptonite(DEBUG)]: $msg\u001B[0m") else println("[Zeptonite(DEBUG)]: $msg")
    @JvmStatic fun PrintStream.putWarn(msg: String) = if (coloredText) println("\u001b[33m[Zeptonite(WARN)]: $msg\u001B[0m") else println("[Zeptonite(WARN)]: $msg")
    @JvmStatic fun PrintStream.putError(msg: String) = if (coloredText) println("\u001B[1;91m[Zeptonite(ERROR)]: $msg\u001B[0m") else println("[Zeptonite(ERROR)]: $msg")
    @JvmStatic fun PrintStream.injectInfo(thing: String) = zptout.putDebug("Injecting $thing")
    @JvmStatic fun PrintStream.findClassError(notFoundClass: String) = zptout.putError("Could not find class $notFoundClass")

    // Global Values and Variables
    const val VERSION: String = "0.1a"
    @JvmStatic lateinit var entanglementEngine: EntanglementEngine
    @JvmStatic val blockPropertiesMap: MutableMap<String, String> = mutableMapOf()
    @JvmStatic val itemPropertiesMap: MutableMap<String, String> = mutableMapOf()
    @JvmStatic val blockClassesMap: MutableMap<String, String> = mutableMapOf()
    @JvmStatic val itemClassesMap: MutableMap<String, String> = mutableMapOf()
    @JvmStatic var withFabric: Boolean = false // 0 for vanilla Minecraft, 1 for Fabric, 2 for NeoForge
    @JvmStatic val modFiles: MutableList<File> = mutableListOf()
    @JvmStatic val modMetadatas: MutableList<ModDetection.ModMetadata> = mutableListOf()
}

object McPaths {
    const val ITEMS: String = "net/minecraft/world/item/Items"
    const val ITEM: String = "net/minecraft/world/item/Item"
    const val ITEM_PROPERTIES: String = $$"net/minecraft/world/item/Item$Properties"
    const val ITEM_IDS: String = "net/minecraft/references/ItemIds"
    const val BLOCKS: String = "net/minecraft/world/level/block/Blocks"
    const val BLOCK: String = "net/minecraft/world/level/block/Block"
    const val BLOCK_ITEM_IDS: String = "net/minecraft/references/BlockItemIds"
    const val BLOCK_IDS: String = "net/minecraft/references/BlockIds"
    const val BLOCK_ITEM_ID: String = "net/minecraft/references/BlockItemId"
    const val BLOCK_PROPERTIES: String = $$"net/minecraft/world/level/block/state/BlockBehaviour$Properties"
    const val IDENTIFIER: String = "net/minecraft/resources/Identifier"
    const val RESOURCE_KEY: String = "net/minecraft/resources/ResourceKey"
    const val REGISTRIES: String = "net/minecraft/core/registries/Registries"
    const val PACK_REPO: String = "net.minecraft.server.packs.repository.PackRepository"
    const val REPOSITORY_SOURCE: String = "net/minecraft/server/packs/repository/RepositorySource"
    const val FABRIC_KNOT: String = "net/fabricmc/loader/impl/launch/knot/KnotClient"

    @JvmStatic fun String.desc(): String = "L$this;"
}