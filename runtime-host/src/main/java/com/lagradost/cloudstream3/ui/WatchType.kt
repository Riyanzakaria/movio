package com.lagradost.cloudstream3.ui

/** Jenis status tontonan untuk SyncAPI (nilai internalId sesuai sumber resmi). */
enum class SyncWatchType(val internalId: Int) {
    NONE(-1), WATCHING(0), COMPLETED(1), ONHOLD(2), DROPPED(3), PLANTOWATCH(4), REWATCHING(5);

    companion object {
        fun fromInternalId(id: Int?): SyncWatchType = entries.find { it.internalId == id } ?: NONE
    }
}
