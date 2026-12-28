# Zeptonite

Zeptonite is a lightweight, high-performance Minecraft modloader built on Kotlin that uses raw ASM bytecode manipulation to inject directly into vanilla Minecraft. When Fabric Knot is present, Zeptonite automatically detects it and entangles with Knot's classloader to intercept and serve transformed Minecraft classes seamlessly alongside existing Fabric mods.

## Benchmarks
* **27,800 custom blocks** (with automatic block properties and `BlockItem` registration) + **25,000 custom items** (with generated properties) registered in **65 seconds**
* **Hardware:** Intel Core i9-14900K, 32GB DDR5
# Zeptonite
Zeptonite is a powerful lightweight modloader built on kotlin that uses raw asm bytecode to inject into vanilla Minecraft. Zeptonite can also detect the presence of Kotlin to modify how it fetches Minecraft files to instead pull from Zeptonite.
Current benchmarks have the max amount of blocks (27800) along with automatic block properties and block items for the blocks AND the max items (25000) with their automatically generated properties taking 65s to register on an Intel Core i9-14900K with 32GB DDR5
