package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.GekkaConstants.Lut
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class CubeLutParserTest {

    @Test
    fun `parses valid 2x2x2 3D cube LUT with lowercase title and tab delimiters`() {
        val cubeText = """
            # Gekka Identity Test LUT
            title "Gekka Warm Test"
            domain_min	0.0	0.0	0.0
            DOMAIN_MAX	1.0	1.0	1.0
            lut_3d_size 2

            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 1.0 1.0
        """.trimIndent()

        val parsed = CubeLutParser.parse(cubeText)
        assertEquals("Gekka Warm Test", parsed.title)
        assertEquals(2, parsed.size)
        assertEquals(8, parsed.expectedEntryCount)
        assertEquals(24, parsed.rgbData.size)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), parsed.domainMin, 0.001f)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), parsed.domainMax, 0.001f)
        assertEquals(1.0f, parsed.rgbData[23], 0.001f)
    }

    @Test
    fun `sanitizes control characters and truncates oversized TITLE`() {
        val longTitle = "A\u0000B\u0007C" + "X".repeat(100)
        val cubeText = """
            TITLE "$longTitle"
            LUT_3D_SIZE 2
            0 0 0
            1 0 0
            0 1 0
            1 1 0
            0 0 1
            1 0 1
            0 1 1
            1 1 1
        """.trimIndent()
        val parsed = CubeLutParser.parse(cubeText)
        assertEquals(CubeLutParser.MAX_TITLE_LENGTH, parsed.title?.length)
        assertEquals(true, parsed.title?.startsWith("ABC"))
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects duplicate LUT_3D_SIZE header`() {
        val dup = """
            LUT_3D_SIZE 2
            LUT_3D_SIZE 2
            0.0 0.0 0.0
        """.trimIndent()
        CubeLutParser.parse(dup)
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects duplicate TITLE header`() {
        val dup = """
            TITLE "One"
            TITLE "Two"
            LUT_3D_SIZE 2
        """.trimIndent()
        CubeLutParser.parse(dup)
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects duplicate DOMAIN_MIN header`() {
        val dup = """
            DOMAIN_MIN 0 0 0
            DOMAIN_MIN 0 0 0
            LUT_3D_SIZE 2
        """.trimIndent()
        CubeLutParser.parse(dup)
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects incomplete RGB table`() {
        val broken = """
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 1.0 1.0
        """.trimIndent()
        CubeLutParser.parse(broken)
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects 1D LUT cleanly`() {
        CubeLutParser.parse("LUT_1D_SIZE 32\n0.0 0.0 0.0")
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects missing LUT_3D_SIZE header`() {
        CubeLutParser.parse("0.0 0.0 0.0\n1.0 1.0 1.0")
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects extreme float triplet values`() {
        CubeLutParser.parse("LUT_3D_SIZE 2\n1e30 0 0")
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects String exceeding MAX_FILE_BYTES`() {
        val huge = " ".repeat(Lut.MAX_FILE_BYTES.toInt() + 1)
        CubeLutParser.parse(huge)
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects InputStream exceeding MAX_FILE_BYTES`() {
        val hugeBytes = ByteArray(Lut.MAX_FILE_BYTES.toInt() + 1) { ' '.code.toByte() }
        CubeLutParser.parse(ByteArrayInputStream(hugeBytes))
    }

    @Test(expected = CubeLutParseException::class)
    fun `rejects Sequence exceeding MAX_LINES`() {
        val infiniteComments = generateSequence { "# comment" }
        CubeLutParser.parse(infiniteComments)
    }
}
