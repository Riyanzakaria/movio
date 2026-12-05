package com.lagradost.cloudstream3

import com.lagradost.nicehttp.Requests

/** Padanan `app` global CloudStream (di library resmi tinggal di MainActivity.kt -> MainActivityKt.getApp()).
 *  Klien rujukan mengirim User-Agent peramban sebagai header bawaan pada
 *  instans global ini; tanpa itu OkHttp memperkenalkan diri sebagai
 *  "okhttp/<versi>" dan sebagian situs sumber menjawab halaman tantangan
 *  403 (terbukti: anichin.moe — katalog terparse 0 padahal markup cocok).
 *  Nilai UA sama dengan yang sudah dipakai lapisan extractor bawaan
 *  (Extractors.kt) agar seluruh permukaan host konsisten. */
val app: Requests = Requests(
    baseHeaders = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"
    )
)
