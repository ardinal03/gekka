package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.NoctisConstants.Lut
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale

data class CubeLutData(
    val title: String?,
    val size: Int,
    val domainMin: FloatArray,
    val domainMax: FloatArray,
    /**
     * Packed RGB float values (length = size * size * size * 3) ordered in Adobe .cube convention:
     * Red changes fastest, then Green, then Blue — ready directly for OpenGL GL_TEXTURE_3D upload.
     */
    val rgbData: FloatArray
) {
    val expectedEntryCount: Int get() = size * size * size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLutData) return false
        return title == other.title &&
            size == other.size &&
            domainMin.contentEquals(other.domainMin) &&
            domainMax.contentEquals(other.domainMax) &&
            rgbData.contentEquals(other.rgbData)
    }

    override fun hashCode(): Int {
        var result = title?.hashCode() ?: 0
        result = 31 * result + size
        result = 31 * result + domainMin.contentHashCode()
        result = 31 * result + domainMax.contentHashCode()
        result = 31 * result + rgbData.contentHashCode()
        return result
    }
}

class CubeLutParseException(message: String) : IllegalArgumentException(message)

/**
 * Pure streaming parser for Adobe 3D .cube LUT files (supported LUT_3D_SIZE: 2..65, commonly 17/32/33/64).
 * Handles case-insensitive keywords, tab/space delimiters, duplicate header rejection, and strict bounds.
 */
object CubeLutParser {

    private val WHITESPACE_REGEX = Regex("\\s+")

    fun parse(inputStream: InputStream): CubeLutData {
        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
            return parse(reader.lineSequence())
        }
    }

    fun parse(content: String): CubeLutData = parse(content.lineSequence())

    fun parse(lines: Sequence<String>): CubeLutData {
        var title: String? = null
        var size = -1
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        var rgbData: FloatArray? = null
        var writeIndex = 0
        var lineNumber = 0

        for (rawLine in lines) {
            lineNumber++
            val stripped = if (lineNumber == 1) rawLine.removePrefix("\uFEFF") else rawLine
            val line = stripped.trim()
            if (line.isEmpty() || line.startsWith("#")) continue

            val rawTokens = line.split(WHITESPACE_REGEX)
            val keyword = rawTokens.firstOrNull()?.uppercase(Locale.ROOT).orEmpty()
            val effectiveLine = if (keyword == "TITLE") line else line.substringBefore('#').trim()
            if (effectiveLine.isEmpty()) continue
            val tokens = effectiveLine.split(WHITESPACE_REGEX)

            when (keyword) {
                "TITLE" -> {
                    title = line.drop(keyword.length)
                        .trim()
                        .removeSurrounding("\"")
                        .ifEmpty { null }
                }

                "LUT_1D_SIZE" -> {
                    throw CubeLutParseException("1D .cube LUTs are not supported; provide a 3D LUT (LUT_3D_SIZE).")
                }

                "LUT_3D_SIZE" -> {
                    if (size > 0) {
                        throw CubeLutParseException("Line $lineNumber: Duplicate LUT_3D_SIZE header.")
                    }
                    val parsedSize = tokens.getOrNull(1)?.toIntOrNull()
                        ?: throw CubeLutParseException("Line $lineNumber: Invalid LUT_3D_SIZE value.")
                    if (parsedSize !in Lut.MIN_3D_SIZE..Lut.MAX_3D_SIZE) {
                        throw CubeLutParseException(
                            "LUT_3D_SIZE $parsedSize out of supported bounds (${Lut.MIN_3D_SIZE}..${Lut.MAX_3D_SIZE})."
                        )
                    }
                    size = parsedSize
                    rgbData = FloatArray(size * size * size * Lut.CHANNELS_RGB)
                }

                "DOMAIN_MIN" -> {
                    domainMin = parseTriplet(tokens.drop(1), lineNumber, "DOMAIN_MIN")
                }

                "DOMAIN_MAX" -> {
                    domainMax = parseTriplet(tokens.drop(1), lineNumber, "DOMAIN_MAX")
                }

                else -> {
                    val target = rgbData
                        ?: throw CubeLutParseException("Line $lineNumber: RGB entry appeared before LUT_3D_SIZE header.")
                    if (writeIndex + Lut.CHANNELS_RGB > target.size) {
                        throw CubeLutParseException("Line $lineNumber: RGB entries exceed ${size * size * size}.")
                    }
                    val triplet = parseTriplet(tokens, lineNumber, "RGB")
                    target[writeIndex++] = triplet[0]
                    target[writeIndex++] = triplet[1]
                    target[writeIndex++] = triplet[2]
                }
            }
        }

        if (size <= 0 || rgbData == null) {
            throw CubeLutParseException("Missing LUT_3D_SIZE header in .cube file.")
        }
        val expectedFloats = size * size * size * Lut.CHANNELS_RGB
        if (writeIndex != expectedFloats) {
            throw CubeLutParseException(
                "Incomplete RGB table: read ${writeIndex / Lut.CHANNELS_RGB}, expected ${size * size * size}."
            )
        }

        for (i in 0 until Lut.CHANNELS_RGB) {
            val span = domainMax[i] - domainMin[i]
            if (!span.isFinite() || span <= 0f) {
                throw CubeLutParseException("DOMAIN_MAX must be finite and greater than DOMAIN_MIN on channel $i.")
            }
        }

        return CubeLutData(
            title = title,
            size = size,
            domainMin = domainMin,
            domainMax = domainMax,
            rgbData = rgbData
        )
    }

    private fun parseTriplet(tokens: List<String>, lineNumber: Int, label: String): FloatArray {
        if (tokens.size != Lut.CHANNELS_RGB) {
            throw CubeLutParseException("Line $lineNumber: $label must contain exactly 3 float values.")
        }
        val r = tokens[0].toFloatOrNull()
        val g = tokens[1].toFloatOrNull()
        val b = tokens[2].toFloatOrNull()
        if (r == null || g == null || b == null || !r.isFinite() || !g.isFinite() || !b.isFinite()) {
            throw CubeLutParseException("Line $lineNumber: Invalid finite float in $label.")
        }
        return floatArrayOf(r, g, b)
    }
}
