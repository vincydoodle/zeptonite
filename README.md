# Zeptonite
Zeptonite is a powerful and lightweight mod loader made in Kotlin made to try easing the modding experience while also being able to run them on Fabric and NeoForge using Xenon

## 1. High-Level Vision & Philosophy
Zeptonite is a lightweight, zero-Mixin Minecraft modloader, Ahead-of-Time (AOT) mod compiler, and runtime bytecode weaver designed to eliminate Minecraft modding boilerplate (no subclassing obscure vanilla classes like `AbstractChestedHorse`, no `DataFixerUpper` setup, no Mixin JSON configs, and no hand-writing repetitive model/lang JSONs).

* **Macro Dev Experience -> Micro Runtime:** Modders write clean, declarative Kotlin (with full `@JvmStatic` / `@JvmOverloads` Java compatibility) in development. At build/export time, an AOT compiler strips away all high-level DSL objects, lambdas, and YAML/JSON parsers ("Rust-macro style"), compiling everything down into raw static bytecode hooks and a compact `.zpt` tarball.
* **No Fragile Version Locks:** Rigid Java, Kotlin, Minecraft, and dependency SemVer strings are removed by default (used only as manual overrides). Instead, Zeptonite performs static pre-flight bytecode symbol verification against the active Minecraft `.jar` and other installed mods before executing any mod code.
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
3. **SudoNano (`sudonano.zpt`):**
   * The flagship mod built on Zeptonite (micro-utilities and nano-tech gadgets) serving as the reference implementation.

---

## 3. Developer API ("Macro" Dev Layer)

### A. Declarative `Entangle` API & Auto-Datagen
Modders declare game objects in single expressions without subclassing vanilla classes. Callbacks are woven directly into vanilla Minecraft methods at load time:
* **`Entangle.FlatItem`:**
  ```kotlin
  val SuspiciousSubstance: FlatItem = Entangle.FlatItem(
      id = "suspicious_substance",
      name = "Suspicious Substance",
      settings = ItemSettings(
          maxStackSize = 16,
          inInventoryTick = { level, player, stack, slot -> },
          inMainHandTick = { level, player, stack -> },
          onRightClick = { level, player, hand -> }
      )
  )
  ```
  * **Auto-Datagen:** Automatically generates `assets/<modid>/models/item/<id>.json` (`minecraft:item/generated` pointing to `<modid>:item/<id>.png`) and checks `lang/en_us.json` for `item.<modid>.<id>`, auto-generating it from `name` if missing.
* **`Entangle.ModeledItem`:** Same API and auto-lang behavior, but skips model JSON generation so the modder can supply a custom 3D model.
* *(Extensible to `Entangle.FlatBlock`, `Entangle.Entity`, `Entangle.Fluid`, and raw ASM weave hooks.)*

### B. Automator-Style Command Scheduler
Inspired by FTC robotics command-based state machines (PedroPathing Ivy), Zeptonite includes a built-in tick-based command scheduler woven into `MinecraftServer` ticks:
* Primitives: `instantCommand { ... }`, `waitTicks(n)`, `newCommand(start, loop, end, endCondition)`.
* Combinators & Extensions: `sequential(...)`, `parallel(...)`, `race(...)`, `.forTicks(n)`, and `.run()`.

### C. Human-Readable Source Metadata (`zeptomod.yaml`)
```yaml
mod:
  id: sudonano
  name: "SudoNano"
  version: "0.1.0"
  description: "Micro-utilities and nano-tech gadgets powered by Zeptonite."
  authors: ["Vincydoodle"]
  license: "MIT"
  icon: "assets/sudonano/icon.png"
  source:
    platform: modrinth
    project_id: sudonano
    url: "https://modrinth.com"

entrypoint:
  main: "dev.vincydoodle.sudonano.SudoNano"
  client: "dev.vincydoodle.sudonano.SudoNanoClient"

# Dependencies list mod IDs only; version constraints are omitted unless explicitly needed as an override
dependencies:
  required: [zeptonite]
  optional: [sodium]
  incompatible: []
```

---

## 4. AOT Export Format: The `.zpt` Tarball
Exporting a mod compiles `zeptomod.yaml` and `Entangle` declarations down into a compressed tarball (`<modid>.zpt`, e.g., Zstd-compressed `.tar.zst`) with **zero runtime dependency on the `Entangle` dev library**:

```text
sudonano.zpt
├── header.zptb                  # [Entry 0] Flat binary manifest (must be first in tar stream)
├── classes/                     # [Entry 1] Stripped, AOT-compiled .class files (e.g. Zpt\$GeneratedHooks)
└── assets/                      # [Entry 2] Textures, sounds, and pre-baked models/lang
```

### `header.zptb` Binary Layout
1. **Magic Bytes (`4 bytes`):** `0x5A 0x50 0x54 0x01` (`"ZPT\1"`).
2. **Deduplicated String Pool (`u16` count + UTF-8 entries):** Stores every mod ID, class name, method signature, and item ID once; all subsequent fields reference strings via `u16` indices.
3. **Metadata & Dependencies:** Mod ID, human-readable display name, version, entrypoints, source URL/Modrinth ID, and dependency IDs.
4. **Entangled Object Tables (Items, Blocks, Entities, Fluids):** Uses compact `u8` bitmask flags (e.g., `1=hasModel`, `2=inInvTick`, `4=inMainHandTick`, `8=onRightClick`) so only active hook method indices are stored.
5. **Raw ASM Weave Hooks:** Target class, method name, descriptor, injection point (`HEAD`/`TAIL`/`RETURN`), cancellable flag, and static hook target.
6. **`[REQUIRED SYMBOLS]` Table:** Every vanilla or external mod class, method signature (`Class#method(Desc)Ret`), and field referenced by the mod's compiled bytecode.

---

## 5. Runtime Verification, Dependency Pruning & UX

### A. First-Run Setup (`zepto.dat`)
* On first launch, if `.minecraft/zepto.dat` (or `./zepto.dat` on a server) does not exist, Zeptonite detects whether the environment is graphical or headless and runs a lightweight setup wizard (GUI on client, clean terminal menu on server) to save core settings.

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
