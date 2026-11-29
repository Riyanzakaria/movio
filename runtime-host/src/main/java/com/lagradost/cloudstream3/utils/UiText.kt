package com.lagradost.cloudstream3.utils

/** Teks UI (padanan utils.UiText; subset host hanya membawa varian dinamis). */
sealed class UiText {
    data class DynamicString(val value: String) : UiText()
}
