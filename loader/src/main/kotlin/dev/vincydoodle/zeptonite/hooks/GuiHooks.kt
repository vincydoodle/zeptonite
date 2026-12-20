package dev.vincydoodle.zeptonite.hooks

import dev.vincydoodle.zeptonite.ZeptoniteValues.VERSION
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.util.ARGB

object MenuHooks {
    @JvmStatic
    fun zeptoniteTitle(graphics: GuiGraphicsExtractor, screen: Screen, font: Font, widgetFade: Float) {
        val zeptoniteString: String = "Zeptonite $VERSION"
        graphics.text(font, zeptoniteString, 2, screen.height - 20, ARGB.white(widgetFade))
    }
}