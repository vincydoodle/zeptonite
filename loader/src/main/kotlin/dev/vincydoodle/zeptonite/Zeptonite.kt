package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.ZptGlobals.put
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import dev.vincydoodle.zeptonite.manipulators.BlockManipulator
import dev.vincydoodle.zeptonite.manipulators.BootstrapManipulator
import dev.vincydoodle.zeptonite.manipulators.BuiltInManipulators.titleScreenManipulator
import dev.vincydoodle.zeptonite.manipulators.ResourceManipulator
import net.minecraft.resources.Identifier
import net.minecraft.world.level.block.sounds.BlockSoundSets
import net.minecraft.world.level.block.state.BlockBehaviour
import java.lang.instrument.Instrumentation
object Zeptonite {

    @JvmStatic
    fun premain(agentArgs: String?, inst: Instrumentation) {
        inst.addTransformer(Transformer())
        Transformer.manipulators += BootstrapManipulator()
        Transformer.manipulators += titleScreenManipulator
        Transformer.manipulators += ResourceManipulator("zeptonite", "Zeptonite Stuff and Things")
        zptout.put("Initialized zeptonite")
    }

    @JvmStatic
    fun onBootstrap() {
        Transformer.manipulators += BlockManipulator(
            Identifier.fromNamespaceAndPath("zeptonite", "cool_block")
        ) {
            BlockBehaviour.Properties.of()
                .sound(BlockSoundSets.BONE_BLOCK)
                .strength(1.0f)
        }
    }
}