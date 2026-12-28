# Zeptonite

Zeptonite is a lightweight, high-performance Minecraft modloader built on Kotlin that uses raw ASM bytecode manipulation to inject directly into vanilla Minecraft. When Fabric Knot is present, Zeptonite automatically detects it and entangles with Knot's classloader to intercept and serve transformed Minecraft classes seamlessly alongside existing Fabric mods.

## Benchmarks
* **27,800 custom blocks** (with automatic block properties and `BlockItem` registration) + **25,000 custom items** (with generated properties) registered in **65 seconds**
* **Hardware:** Intel Core i9-14900K, 32GB DDR5
