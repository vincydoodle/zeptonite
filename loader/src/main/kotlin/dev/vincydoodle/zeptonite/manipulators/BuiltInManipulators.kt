package dev.vincydoodle.zeptonite.manipulators

import dev.vincydoodle.zeptonite.ZptGlobals.VERSION
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.util.ARGB
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

object BuiltInManipulators {
    @JvmStatic
    fun titleScreenManipulator(graphics: GuiGraphicsExtractor, screen: Screen, font: Font, widgetFade: Float) {
        val zeptoniteString: String = "Zeptonite $VERSION"
        graphics.text(font, zeptoniteString, 2, screen.height - 20, ARGB.white(widgetFade))
    }

    val titleScreenManipulator = SingleMethodManipulator(
        "client/gui/screens/TitleScreen",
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
                        "dev/vincydoodle/zeptonite/manipulators/BuiltInManipulators",
                        "titleScreenManipulator",
                        "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/Font;F)V",
                        false
                    )
                }
                super.visitInsn(opcode)
            }
        }
    }
}