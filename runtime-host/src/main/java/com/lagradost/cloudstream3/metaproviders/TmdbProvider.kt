package com.lagradost.cloudstream3.metaproviders

import com.lagradost.cloudstream3.MainAPI

/**
 * Cermin kompatibilitas-muat untuk metaprovider TMDB upstream: kelas dasar yang
 * diwarisi provider seperti SoraStream (com.hexated). Upstream menjalankan
 * katalog/pencarian/detail dari API TMDB di dalam kelas ini; cermin ini hanya
 * menyediakan kelas dasar + properti yang diwarisi supaya plugin dapat dimuat
 * dan diregistrasi — metode MainAPI yang tidak ditimpa plugin mewarisi perilaku
 * bawaan host (NotImplementedError berkode), bukan implementasi TMDB.
 */
open class TmdbProvider : MainAPI() {
    open var tmdbAPI: String = "https://api.themoviedb.org/3"
}
