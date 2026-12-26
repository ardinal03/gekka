package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.NoctisConstants.Lut
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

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
 */
object CubeLutParser {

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
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue

            val upper = line.uppercase()
            when {
                upper.startsWith("TITLE") -> {
                    title = line.substringAfter("TITLE", "")
                        .trim()
                        .removeSurrounding("\"")
                        .ifEmpty { null }
                }

                upper.startsWith("LUT_1D_SIZE") -> {
                    throw CubeLutParseException("LUT 1D belum didukung; gunakan file 3D LUT (.cube dengan LUT_3D_SIZE).")
                }

                upper.startsWith("LUT_3D_SIZE") -> {
                    val parsedSize = line.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull()
                        ?: throw CubeLutParseException("Baris $lineNumber: LUT_3D_SIZE tidak valid.")
                    if (parsedSize !in Lut.MIN_3D_SIZE..Lut.MAX_3D_SIZE) {
                        throw CubeLutParseException(
                            "LUT_3D_SIZE $parsedSize out of supported bounds (${Lut.MIN_3D_SIZE}..${Lut.MAX_3D_SIZE})."
                        )
                    }
                    size = parsedSize
                    rgbData = FloatArray(size * size * size * Lut.CHANNELS_RGB)
                }

                upper.startsWith("DOMAIN_MIN") -> {
                    domainMin = parseTriplet(line.substringAfter(" "), lineNumber, "DOMAIN_MIN")
                }

                upper.startsWith("DOMAIN_MAX") -> {
                    domainMax = parseTriplet(line.substringAfter(" "), lineNumber, "DOMAIN_MAX")
                }

                else -> {
                    val target = rgbData
                        ?: throw CubeLutParseException("Baris $lineNumber: Data RGB muncul sebelum header LUT_3D_SIZE.")
                    if (writeIndex + 3 > target.size) {
                        throw CubeLutParseException("Baris $lineNumber: Jumlah entri RGB melebihi ${size * size * size}.")
                    }
                    val triplet = parseTriplet(line, lineNumber, "RGB")
                    target[writeIndex++] = triplet[0]
                    target[writeIndex++] = triplet[1]
                    target[writeIndex++] = triplet[2]
                }
            }
        }

        if (size <= 0 || rgbData == null) {
            throw CubeLutParseException("Header LUT_3D_SIZE tidak ditemukan pada file .cube.")
        }
        val expectedFloats = size * size * size * 3
        if (writeIndex != expectedFloats) {
            throw CubeLutParseException(
                "Jumlah entri RGB tidak lengkap: terbaca ${writeIndex / 3}, seharusnya ${size * size * size}."
            )
        }

        for (i in 0 until 3) {
            if (domainMax[i] <= domainMin[i]) {
                throw CubeLutParseException("DOMAIN_MAX harus lebih besar dari DOMAIN_MIN pada kanal $i.")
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

    private fun parseTriplet(text: String, lineNumber: Int, label: String): FloatArray {
        val parts = text.trim().split(Regex("\\s+"))
        if (parts.size < 3) {
            throw CubeLutParseException("Baris $lineNumber: $label harus memiliki 3 angka float.")
        }
        val r = parts[0].toFloatOrNull()
        val g = parts[1].toFloatOrNull()
        val b = parts[2].toFloatOrNull()
        if (r == null || g == null || b == null || !r.isFinite() || !g.isFinite() || !b.isFinite()) {
            throw CubeLutParseException("Baris $lineNumber: Nilai float $label tidak valid.")
        }
        return floatArrayOf(r, g, b)
    }
}
