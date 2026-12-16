package com.kejipad.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.kejipad.app.ui.theme.*
import org.junit.Assert.assertTrue
import org.junit.Test

class KeJiThemeContrastTest {
    private fun checkInk(ink: Color, paper: Color) {
        val a = ink.luminance() + 0.05f
        val b = paper.luminance() + 0.05f
        val ratio = maxOf(a, b) / minOf(a, b)
        assertTrue("$ink on $paper: $ratio", ratio >= 4.5f)
    }

    private fun palette(colors: KeJiSemanticColors, surface: Color, page: Color, variant: Color,
                        primary: Color, container: Color, secondaryInk: Color) {
        val roles = listOf(colors.success to colors.onSuccess, colors.warning to colors.onWarning,
            colors.accentPurple to colors.onAccentPurple)
        for ((tone, ink) in roles) {
            checkInk(ink, tone)
            checkInk(tone, surface)
            checkInk(tone, page)
            for (alpha in listOf(.08f, .10f, .11f, .12f, .14f, .16f, .20f)) {
                val text = tone.readableOn(tone.copy(alpha = alpha).compositeOver(variant))
                for (base in listOf(surface, page, variant)) {
                    checkInk(text, tone.copy(alpha = alpha).compositeOver(base))
                }
            }
        }
        checkInk(secondaryInk, variant)
        checkInk(secondaryInk, surface)
        checkInk(primary, container.copy(alpha = .55f).compositeOver(surface))
    }

    @Test fun light() = palette(LightSemantic, surfaceLight, backgroundLight, surfaceVariantLight,
        primaryLight, primaryContainerLight, onSurfaceVariantLight)

    @Test fun warm() = palette(WarmSemantic, surfaceWarm, backgroundWarm, surfaceVariantWarm,
        primaryWarm, primaryContainerWarm, onSurfaceVariantWarm)

    @Test fun dark() = palette(DarkSemantic, surfaceDark, backgroundDark, surfaceVariantDark,
        primaryDark, primaryContainerDark, onSurfaceVariantDark)

    @Test fun oledDarkAndReadingPapers() {
        palette(DarkSemantic, surfaceOled, backgroundOled, surfaceVariantOled,
            primaryDark, primaryContainerDark, onSurfaceVariantDark)
        checkInk(paperWarmText, paperWarmBg)
        checkInk(paperWarmSecondary, paperWarmBg)
        checkInk(paperWarmStructuralAccent, paperWarmBg)
        checkInk(paperSageText, paperSageBg)
        checkInk(paperSageSecondary, paperSageBg)
        checkInk(paperSageStructuralAccent, paperSageBg)
    }
}
