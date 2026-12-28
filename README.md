# Zeptonite
Zeptonite is a powerful lightweight modloader built on kotlin that uses raw asm bytecode to inject into vanilla Minecraft. Zeptonite can also detect the presence of Kotlin to modify how it fetches Minecraft files to instead pull from Zeptonite.
Current benchmarks have the max amount of blocks (27800) along with automatic block properties and block items for the blocks AND the max items (25000) with their automatically generated properties taking 65s to register on an Intel Core i9-14900K with 32GB DDR5
