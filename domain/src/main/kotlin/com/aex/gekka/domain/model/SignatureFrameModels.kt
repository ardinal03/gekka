package com.aex.gekka.domain.model

enum class SignatureFrameStyle {
    CLEAN_WHITE,
    MATTE_BLACK,
    POLAROID,
    FILM_35MM
}

data class SignatureFrameConfig(
    val enabled: Boolean = false,
    val style: SignatureFrameStyle = SignatureFrameStyle.CLEAN_WHITE,
    val showDeviceName: Boolean = true,
    val showPresetName: Boolean = true
)
