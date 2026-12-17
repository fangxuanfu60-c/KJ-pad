package com.kejipad.app.service

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.pow
import org.junit.Assert.*
import org.junit.Test

class FloatingOverlayDesignTest {
    @Test fun bothOrientationsAndZoomKeepCardInSafeRectAndKeepUsefulHitHeight() {
        val portrait = OverlayFrame(0, 33, 410, 870)
        val landscape = OverlayFrame(46, 24, 896, 359)
        for (frame in listOf(portrait, landscape)) {
            val g = overlayGeometry(frame, 1f, 1.4f)
            assertTrue(g.touchHeight >= OVERLAY_TARGET_DP)
            assertTrue(OVERLAY_PILL_VISUAL_DP < OVERLAY_TARGET_DP)
            val gap = OVERLAY_EDGE_GAP_DP
            for (dock in OverlayDock.entries) {
                val p = dockedOverlay(frame, g.expandedWidth, g.cardMaxHeight, gap, OverlayPlacement(dock, 0.92f))
                assertTrue(p.x >= frame.left + gap)
                assertTrue(p.y >= frame.top + gap)
                assertTrue(p.x + g.expandedWidth <= frame.right - gap)
                assertTrue(p.y + g.cardMaxHeight <= frame.bottom - gap)
            }
        }
        val normal = overlayGeometry(portrait, 1f, 1f)
        assertEquals(142, normal.closedWidth)
        assertEquals(48, normal.touchHeight)
        assertEquals(330, normal.expandedWidth)
        val small = overlayGeometry(OverlayFrame(10, 50, 220, 198), 1f, 1.6f)
        assertEquals(194, small.expandedWidth)
        assertEquals(132, small.cardMaxHeight)
    }

    @Test fun dragClampsLeftAndAboveAndSnapshotsDockPositionOnRotation() {
        val safe = OverlayFrame(32, 23, 602, 497)
        assertEquals(OverlayPoint(40, 31), clampOverlay(safe, 142, 48, 8, -50, -9))
        assertEquals(OverlayPoint(452, 441), clampOverlay(safe, 142, 48, 8, 999, 999))
        val fromDrag = overlayPlacement(safe, 142, 48, 8, 520, 450)
        assertEquals(OverlayDock.RIGHT, fromDrag.dock)
        assertEquals(1f, fromDrag.yFraction, 0f)
        val rotated = OverlayFrame(8, 49, 392, 757)
        assertEquals(OverlayPoint(54, 419), dockedOverlay(rotated, 330, 330, 8, fromDrag))
        assertFalse(overlayDragExceeded(2f, 3f, 8))
        assertFalse(overlayDragExceeded(8f, 0f, 8))
        assertTrue(overlayDragExceeded(-8f, 4f, 8))
    }

    @Test fun statusUsesTextNotOnlyColorAndMainTextReadsInLightAndDark() {
        assertEquals("未录音", overlayStatus(false, true).label)
        assertEquals("录音中", overlayStatus(true, false).label)
        assertEquals("已暂停", overlayStatus(true, true).label)
        val light = floatingOverlayPalette(false, "松石青", false)
        val dark = floatingOverlayPalette(true, "松石青", false)
        assertNotEquals(light.surface, dark.surface)
        for (p in listOf(light, dark)) {
            assertTrue(contrast(p.ink, p.surface) >= 7)
            assertTrue(contrast(p.muted, p.surface) >= 4.5)
            assertTrue(contrast(p.accentInk, p.accentSurface) >= 4.5)
            assertNotEquals(p.status(OverlayStatus.PAUSED), p.status(OverlayStatus.RECORDING))
        }
    }

    @Test fun optionalFictionalStyleBoard() {
        val dir = System.getenv("KEJIPAD_OVERLAY_PREVIEW")?.let(::File) ?: return
        val img = BufferedImage(1456, 840, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        val light = floatingOverlayPalette(false, "松石青", false)
        val dark = floatingOverlayPalette(true, "松石青", false)
        g.fill(0, 0, 1456, 840, 0xFFF0F2EF.toInt(), 0)
        g.text("课记 Pad · 录音悬浮窗", 62, 77, 38, 0xFF123A32.toInt(), true)
        g.text("视觉示意 · 仅用虚构字幕与课件，不是 Android 实机截图", 64, 111, 18, 0xFF4A665E.toInt())
        g.text("01   浅色  /  录音中，收起", 64, 157, 18, 0xFF20443A.toInt(), true)
        g.text("02   深色  /  已暂停，展开", 752, 157, 18, 0xFF20443A.toInt(), true)
        for (index in 0..1) {
            val x = if (index == 0) 62 else 750
            g.fill(x, 176, 646, 540, if (index == 0) 0xFFE4EAE6.toInt() else 0xFFDDE5E1.toInt(), 24)
            g.fill(x + 32, 228, 578, 344, 0xFFF7F8F3.toInt(), 15)
            g.text(if (index == 0) "纸桥与结构" else "光与影的观察", x + 60, 286, 27, 0xFF637772.toInt(), true)
            g.text("实验示例", x + 60, 322, 18, 0xFF859691.toInt())
            for (n in 0..4) {
                g.fill(x + 60, 359 + 32*n, 180 - n*15, 4, 0xFFDFE5DE.toInt(), 2)
            }
        }
        g.fill(514, 438, 166, 49, 0xFFD1DCD5.toInt(), 24)
        g.box(514, 434, 166, 48, light.surface, light.border, 24)
        g.dot(530, 454, 7, light.recording)
        g.text("录音中", 548, 463, 15, light.ink, true)
        g.text("18:42", 610, 463, 15, light.muted, true, true)
        g.text("›", 662, 463, 19, light.muted)
        g.fill(997, 384, 367, 268, 0xFFCAD8D2.toInt(), 21)
        g.box(997, 380, 367, 268, dark.surface, dark.border, 21)
        g.dot(1016, 408, 7, dark.paused)
        g.text("已暂停", 1034, 417, 17, dark.ink, true)
        g.text("23:16", 1034, 437, 14, dark.muted, false, true)
        g.text("收起", 1250, 421, 15, dark.ink, true)
        g.text("关闭", 1303, 421, 15, dark.ink, true)
        g.fill(1015, 454, 162, 49, dark.accentSurface, 12)
        g.fill(1185, 454, 161, 49, dark.soft, 12)
        g.text("问 AI", 1076, 485, 17, dark.accentInk, true)
        g.text("标重点", 1237, 485, 17, dark.ink, true)
        g.fill(1015, 515, 331, 115, dark.soft, 13)
        g.text("实时字幕", 1028, 549, 13, dark.muted, true)
        g.text("打开录音台", 1244, 549, 13, dark.ink, true)
        g.text("改变光源角度，影子会往哪里移动？", 1028, 582, 15, dark.ink)
        g.text("我们先在纸上标出第一次的位置。", 1028, 609, 15, dark.ink)
        g.text("点状态条展开。拖动可贴左右边。", 64, 769, 18, 0xFF20443A.toInt(), true)
        g.text("关闭悬浮窗，不改变录音状态。", 752, 769, 18, 0xFF20443A.toInt(), true)
        g.dispose()
        assertTrue(ImageIO.write(img, "png", File(dir, "课记Pad_录音悬浮窗_虚构视觉示意.png")))
    }

    private fun contrast(a: Int, b: Int): Double {
        fun linear(value: Int): Double {
            val s = value / 255.0
            return if (s <= .04045) s / 12.92 else ((s + .055) / 1.055).pow(2.4)
        }
        fun y(argb: Int) = .2126 * linear(argb ushr 16 and 255) +
            .7152 * linear(argb ushr 8 and 255) + .0722 * linear(argb and 255)
        val (dark, bright) = listOf(y(a), y(b)).sorted()
        return (bright + .05) / (dark + .05)
    }

    private fun Graphics2D.fill(x: Int, y: Int, w: Int, h: Int, fill: Int, corner: Int) {
        color = Color(fill, true)
        fill(RoundRectangle2D.Double(x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble(), corner*2.0, corner*2.0))
    }
    private fun Graphics2D.box(x: Int, y: Int, w: Int, h: Int, fill: Int, strokeColor: Int, corner: Int) {
        fill(x,y,w,h,fill,corner)
        color = Color(strokeColor,true)
        stroke = BasicStroke(1f)
        draw(RoundRectangle2D.Double(x.toDouble(), y.toDouble(), w.toDouble(), h.toDouble(), corner*2.0, corner*2.0))
    }
    private fun Graphics2D.dot(x: Int, y: Int, size: Int, fill: Int) {
        color = Color(fill,true)
        fill(Ellipse2D.Double(x.toDouble(), y.toDouble(), size.toDouble(), size.toDouble()))
    }
    private fun Graphics2D.text(value: String, x: Int, y: Int, size: Int, ink: Int, heavy: Boolean = false, mono: Boolean = false) {
        color = Color(ink,true)
        font = Font(if (mono) "Consolas" else "Microsoft YaHei UI", if (heavy) Font.BOLD else Font.PLAIN, size)
        drawString(value, x, y)
    }
}
