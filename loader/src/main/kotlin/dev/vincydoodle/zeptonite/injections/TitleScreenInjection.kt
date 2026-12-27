package dev.vincydoodle.zeptonite.injections

import dev.vincydoodle.zeptonite.ZptGlobals.VERSION
import dev.vincydoodle.zeptonite.api.manipulation.SingleMethodManipulator
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.util.ARGB
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

fun titleScreenHook(graphics: GuiGraphicsExtractor, screen: Screen, font: Font, widgetFade: Float) {
    val withFabric = System.getProperty("zeptonite.modloader").toBoolean()
    val zeptoniteString = "Zeptonite $VERSION" + if (withFabric) "-Fabric" else ""
    graphics.text(font, zeptoniteString, 2, screen.height - 20, ARGB.white(widgetFade))
}
val titleScreenInjection = SingleMethodManipulator(
    "net/minecraft/client/gui/screens/TitleScreen",
    "extractRenderState",
    "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
) { mv ->
    object : MethodVisitor(Opcodes.ASM9, mv) {
        override fun visitInsn(opcode: Int) {
            if (opcode == Opcodes.RETURN) {
                visitVarInsn(Opcodes.ALOAD, 1)
                visitVarInsn(Opcodes.ALOAD, 0)
                visitVarInsn(Opcodes.ALOAD, 0)
                visitFieldInsn(
                    Opcodes.GETFIELD,
                    "net/minecraft/client/gui/screens/Screen",
                    "font",
                    "Lnet/minecraft/client/gui/Font;"
                )
                visitVarInsn(Opcodes.FLOAD, 2)
                visitMethodInsn(
                    Opcodes.INVOKESTATIC,
                    "dev/vincydoodle/zeptonite/injections/TitleScreenInjectionKt",
                    "titleScreenHook",
                    "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/Font;F)V",
                    false
                )
            }
            super.visitInsn(opcode)
        }
    }
}