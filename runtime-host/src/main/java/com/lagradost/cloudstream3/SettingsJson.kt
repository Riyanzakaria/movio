package com.lagradost.cloudstream3

/**
 * Cermin model setelan provider upstream (dipakai jalur setelan MainAPI).
 * Hanya bidang yang dirujuk plugin yang dicerminkan; companion tidak memuat
 * setelan tersimpan, jadi nilainya selalu bawaan (lihat
 * MainAPI.getSettingsForProvider).
 */
data class SettingsJson(
    var enableAdult: Boolean = false,
)
