package com.example.dx.infra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DxLzmaDecoderTest {

    @Test
    fun noBundledFontBinariesRemainInAssets() {
        val fontsDir = File("../app/src/main/assets/fonts")
        val remaining = fontsDir.listFiles()?.filter { it.isFile } ?: emptyList()
        assertTrue(
            "Expected zero bundled font files in assets/fonts, found: ${remaining.map { it.name }}",
            remaining.isEmpty()
        )
        assertEquals("系统默认", DxFontManager.styleDisplayName(DxConfig.FONT_DEFAULT))
        assertEquals("MyFont", DxFontManager.styleDisplayName("${DxConfig.FONT_CUSTOM_PREFIX}MyFont.ttf"))
    }
}
