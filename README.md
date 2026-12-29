# Zeptonite

Zeptonite is a lightweight, high-performance Minecraft modloader built on Kotlin that uses raw ASM bytecode manipulation to inject directly into vanilla Minecraft. When Fabric Knot is present, Zeptonite automatically detects it and entangles with Knot's classloader to intercept and serve transformed Minecraft classes seamlessly alongside existing Fabric mods.

## Benchmarks
* **500,800 custom blocks** with automatically generated blockitems + **500,000 custom items** registered taking **10 seconds** to get to the title screen, same case with Fabric alongside (allocated 4GB of ram)
* **Hardware:** Intel Core i9-14900K, 32GB DDR5
