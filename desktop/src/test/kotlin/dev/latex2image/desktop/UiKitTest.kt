package dev.latex2image.desktop

import java.awt.Dimension
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue

class UiKitTest {

    @Test
    fun customUiComponentsPaintInBothThemes() {
        val wasDark = UiTheme.current().dark
        try {
            listOf(false, true).forEach { dark ->
                UiTheme.setActiveDark(dark)
                SwingUtilities.invokeAndWait {
                    val components = listOf(
                        BrandHeader() to Dimension(760, 80),
                        EmptyStatePanel() to Dimension(760, 366),
                        RoundedPanel(20, SurfaceKind.PANEL, outlined = true, shadow = true) to Dimension(360, 180),
                        SoftButton("渲染", ButtonVariant.PRIMARY) to Dimension(96, 40),
                        SoftButton("主色", ButtonVariant.SECONDARY).apply {
                            setSwatch(java.awt.Color(0x2563EB), java.awt.Color.WHITE)
                        } to Dimension(96, 32),
                        TogglePill("自动上色", true) to Dimension(120, 32),
                        TogglePill("描边", false) to Dimension(96, 32),
                        AccentSlider(1, 8, 4) to Dimension(126, 30),
                        SoftComboBox(arrayOf("自动（跟随系统）", "浅色", "深色")).apply {
                            selectedIndex = 0
                        } to Dimension(176, 32),
                    )

                    components.forEach { (component, size) ->
                        component.size = size
                        component.doLayout()
                        val canvas = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
                        val g: Graphics2D = canvas.createGraphics()
                        try {
                            component.paint(g)
                        } finally {
                            g.dispose()
                        }
                        var alphaPixels = 0
                        for (y in 0 until canvas.height) {
                            for (x in 0 until canvas.width) {
                                if ((canvas.getRGB(x, y) ushr 24) != 0) alphaPixels++
                            }
                        }
                        assertTrue(alphaPixels > 0, "component did not paint: ${component.javaClass.simpleName}")
                    }
                }
            }
        } finally {
            UiTheme.setActiveDark(wasDark)
        }
    }
}