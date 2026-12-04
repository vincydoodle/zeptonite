# Zeptonite
Zeptonite is a powerful and lightweight modloader, Ahead-of-Time (AOT) mod compiler, and runtime bytecode weaver made in Kotlin to ease the Minecraft modding experience while also being able to run mods on Fabric and NeoForge using Xenon.

## 1. High-Level Vision & Philosophy
Zeptonite eliminates traditional Minecraft modding boilerplate—no subclassing obscure vanilla classes like `AbstractChestedHorse`, no `DataFixerUpper` setup, no Mixin JSON configs, and no hand-writing repetitive model/lang/tag JSONs.

* **Dual-Tier "Macro" Dev Experience -> Micro Runtime:**
  * **`.etgl` Declarative DSL:** Beginners and content creators define blocks, items, entities, fluids, and animated models in clean, whitespace-insensitive `.etgl` files with automatic "fill-in-the-blanks" datagen.
  * **Kotlin / Java Power Layer:** Advanced modders drop into `mod/kotlin/` (or `mod/java/`, with full `@JvmStatic` / `@JvmOverloads` compatibility) for direct game modifications, custom ASM bytecode weaves, and `Automator`-style command sequences.
  * **Rust-Macro Style AOT Export:** At build time, the AOT compiler strips away all dev-time DSL wrappers, lambdas, and YAML/JSON parsers, compiling everything into raw static bytecode hooks (`Zpt$GeneratedHooks`) and an **LZ4-compressed `.zpt` tarball**.
* **No Fragile Version Locks:** Rigid Java, Kotlin, Minecraft, and dependency SemVer strings are removed by default (used only as manual overrides). Instead, Zeptonite performs static pre-flight bytecode symbol verification against the active Minecraft `.jar` and installed mods before executing any mod code.
* **No Fatal Startup Crashes:** Broken or incompatible mods never crash the JVM on startup. Zeptonite isolates failed mods, prunes dependent child mods cleanly, and protects world saves with Factorio-style mod manifests.

---

## 2. Core Ecosystem Components
1. **Zeptonite (`zeptonite.jar`):**
   * The standalone modloader, JVM Agent (`-javaagent:zeptonite.jar` via `Premain-Class`), and runtime ASM bytecode weaver.
   * Injects directly into vanilla Minecraft classes at class-load time using Java `Instrumentation` + ASM (strictly avoiding SpongePowered Mixin).
   * **Simultaneous Dual-Loader Support:** Can run standalone on vanilla Minecraft *or* simultaneously alongside **Fabric Loader** (`KnotClassLoader`), bridging classloaders so Zeptonite `.zpt` mods and Fabric mods coexist and interoperate in the exact same game instance.
2. **Xenon (`xenon.jar`):**
   * The lightweight cross-loader bridge mod for **Fabric** and **NeoForge** environments where the standalone `Zeptonite` JVM agent is not used.
   * Reads `.zpt` archives and translates their pre-compiled hooks, registries, and assets into native Fabric or NeoForge APIs.

---

## 3. Project Directory Structure (`mod/`)
```text
mod/
├── zeptomod.yaml                 # Mod metadata, entrypoints, dependencies
├── entangle/                     # Declarative .etgl definitions & extension usage
│   ├── blocks/
│   │   └── spinning_furnace.etgl
│   ├── items/
│   ├── entities/
│   └── fluids/
├── kotlin/                       # (or mod/java/) Direct game modifications, custom ASM weaves & Automator command logic
├── assets/                       # Client visuals & audio (textures, Blockbench models/animations, sounds, lang overrides)
└── data/                         # Server-side gameplay data (recipes, loot tables, tags, worldgen)
```

---

## 4. Developer API ("Macro" Dev Layer)

### A. Declarative `.etgl` Language & Auto-Datagen (`mod/entangle/`)
`.etgl` is a whitespace- and newline-insensitive object notation language (newlines and commas are optional separators inside `{ }` blocks) with full support for library extensions (custom `base` archetypes, sections, and events via embedded `*.zpts` schemas).

* **Explicit Namespaces (`this:`, `minecraft:`, `[loader@][side@]namespace:id`):**
  * `"this:..."` resolves to your own mod's ID (`<modid>:...`).
  * `"minecraft:..."` resolves to vanilla Minecraft.
  * `[loader@][side@]namespace:id` targets specific loaders and sides (e.g., `"fabric@create:brass_ingot"`, `"fabric@client@create:flywheelrenderer"`, or `env = fabric@client`), safely skipping cross-loader hooks if the target loader/mod is absent.
* **Archetype (`base`) vs. Visuals (`model`):**
  * `base` fills in default gameplay properties, sounds, loot tables, and default visual templates for anything you omit.
  * `model` handles strictly visuals (`cube_all`, `orientable_front`, `custom`, or `animated` Blockbench `.geo.json` + `.animation.json` with zero GeckoLib dependency).
* **Registry Controls:**
  * `registry`: Target registry table (defaults to `base`'s registry).
  * `registrylocation`: Redirects where in the registry the object binds (e.g., `registrylocation = "fabric@create:black_hole"` to alias or attach hooks to another mod's object).
  * `registryenvironment` / `registryexception`: Allow-list or deny-list for loader/side registration (e.g., `registryexception = @server`).

#### Example: `mod/entangle/blocks/spinning_furnace.etgl`
```text
name = "Spinning Furnace"
base = "this:machine_block"

model {
    type = animated
    geometry = "this:spinning_furnace.geo.json"
    animations = "this:spinning_furnace.animation.json"
    texture = "this:spinning_furnace"

    animate {
        idle = "anim.furnace.still"
        trigger("spin") -> "anim.furnace.spin"
    }
}

properties {
    hardness = 3.5
    sound = "minecraft:stone"

    tools {
        require = true
        allow = [
            any(tier >= "minecraft:iron"),
            pickaxe(tier == "minecraft:wood"),
            shovel(tier == "minecraft:gold"),
            tool("this:amethyst")
        ]
    }
}

events {
    on_punch [World -> w, BlockPos -> pos, Player -> p] {
        animation.trigger("spin")
        w.play_sound(pos, "minecraft:block.grindstone.use")
    }

    on_explode [World -> w, BlockPos -> pos] {
        w.set_block(pos, "minecraft:coal_block")
    }
}
```

### B. Kotlin / Java Game Modification & Command Scheduler (`mod/kotlin/`)
* **Direct Game Modification & ASM Weaving:** Write custom bytecode weaves and low-level mechanics in Kotlin or Java (`@JvmStatic` / `@JvmOverloads` compatible) that `.etgl` events can also call directly.
* **Automator-Style Command Scheduler:** Inspired by FTC robotics command-based state machines (PedroPathing Ivy), Zeptonite weaves a tick-based command scheduler into `MinecraftServer` ticks:
  * Primitives: `instantCommand { ... }`, `waitTicks(n)`, `newCommand(start, loop, end, endCondition)`.
  * Combinators & Extensions: `sequential(...)`, `parallel(...)`, `race(...)`, `.forTicks(n)`, and `.run()`.

### C. Human-Readable Source Metadata (`mod/zeptomod.yaml`)
```yaml
mod:
  id: examplemod
  name: "ExampleMod"
  version: "0.1.0"
  description: "My awesome mod."
  authors: ["Vincydoodle"]
  license: "MIT"
  icon: "assets/examplemod/icon.png"
  source:
    platform: modrinth
    project_id: examplemod
    url: "https://modrinth.com"

entrypoint:
  main: "dev.vincydoodle.examplemod.ExampleMod"
  client: "dev.vincydoodle.examplemod.ExampleModClient"

# Dependencies list mod IDs only; version constraints are omitted unless explicitly needed as an override
dependencies:
  required: [zeptolib]
  optional: [sodium]
  incompatible: [iris]
```

---

## 5. The 6-Stage AOT Build Pipeline & `.zpt` LZ4 Tarball
Exporting a mod compiles `mod/` into an **LZ4-compressed tarball** (`<modid>.zpt`, `.tar.lz4`) with **zero runtime dependency on the dev SDK**:

1. **Metadata & Extension Schema Resolution:** Parses `zeptomod.yaml` (resolving `"this:"` IDs) and loads any `*.zpts` extension schemas from dependencies.
2. **`.etgl` Parsing & "Fill-in-the-Blanks" Datagen:** Expands `base` presets, checks `mod/assets/` and `mod/data/` for manual overrides, generates missing JSONs/tags/loot tables in memory, and bakes Blockbench animations into binary meshes.
3. **Bytecode Compilation & Rust-Macro Lowering:** Compiles `mod/kotlin/` (or `mod/java/`) and lowers `.etgl` events, tool rules, and `env = loader@side` blocks into stripped static methods inside `Zpt$GeneratedHooks`.
4. **Static Symbol Extraction:** Walks all compiled `.class` files with ASM `ClassReader` to record every external class, method signature, and field reference.
5. **Binary Manifest Packing (`header.zptb`):** Serializes the magic header (`ZPT\1`), deduplicated UTF-8 string pool (`u16` indices), metadata, dependency IDs, `has_world_content` flag, bitmask-encoded object tables, raw weave hooks, and `[REQUIRED SYMBOLS]` table.
6. **Streaming `.tar.lz4` Assembly:** Packs `header.zptb` as **Entry 0** (allowing instant header peeking and gigabyte-per-second LZ4 streaming), followed by `classes/`, `assets/`, and `data/`.

---

## 6. Runtime Verification, Dependency Pruning & UX

### A. First-Run Setup (`zepto.dat`)
* On first launch, if `.minecraft/zepto.dat` (or `./zepto.dat` on a server) does not exist, Zeptonite detects whether the environment is graphical or headless and runs a lightweight setup wizard (GUI on client, clean terminal menu on server) to save core preferences.

### B. Pre-Flight Symbol Verification & Dependency DAG Pruning
* **Dry-Run Linkage Check:** Before loading or executing any `.zpt` bytecode, Zeptonite inspects the active Minecraft `.jar` (and required mod archives) as a `ZipFile` against every entry in `header.zptb`'s `[REQUIRED SYMBOLS]` table.
  * If all referenced symbols exist, the mod loads—even across different Minecraft versions ("version stretching").
  * If any symbol is missing/changed, the mod is marked `FAILED_SYMBOL_CHECK` before boot.
* **Dependency Tree Pruning:** Zeptonite builds a dependency DAG at startup. If an upstream mod fails verification or initialization, Zeptonite automatically disables all downstream dependent mods (`SKIPPED_DEPENDENCY`) and presents a single clean warning summary instead of cascading `NoSuchMethodError` stacktraces.

### C. Factorio-Style World Save Protection (`zepto_mods.json`)
* Every world save stores `<world>/zepto_mods.json` containing `active_mods` (with human-readable `name`, `id`, `source` download info, and `has_world_content` boolean) and `total_mods` (including inactive/broken mods).
* **Before Loading a World:**
  * **Client GUI:** Warns if previously active world-content mods are missing, broken/inactive, or newly added, providing **"Sync Mods & Play"** (auto-downloads missing `.zpt` files from their stored source and reboots straight into the world), **"Load Anyway (Are You Sure?)"**, or **"Cancel"**.
  * **Headless Server Terminal:** Pauses before loading chunks and prompts:
    `Action: [y] Sync mods & restart  [f] Force open world  [n] Cancel <Y/f/n>`

### D. Dedicated Server Console `<TAB>` Completion
* Zeptonite hooks **JLine 3** into `DedicatedServer`'s console input stream and bridges `<TAB>` directly to Mojang **Brigadier's** `getCompletionSuggestions()`, providing full live terminal autocomplete for vanilla commands, modded commands, player names, and modded IDs.
