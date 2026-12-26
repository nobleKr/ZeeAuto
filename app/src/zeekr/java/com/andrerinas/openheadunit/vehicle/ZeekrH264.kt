package com.andrerinas.openheadunit.vehicle

/** What a frame of the dashboard stream (H.264, Annex B) starts with. */
internal object ZeekrH264 {
    enum class Kind { CONFIG, CONFIG_AND_KEY, KEY, OTHER }

    private const val SLICE = 1
    private const val KEY_SLICE = 5
    private const val PARAMETERS = 7

    /** Looks at the units up to the first picture data, so it does not read through the frame. */
    fun kind(data: ByteArray, offset: Int, size: Int): Kind {
        var config = false
        var i = offset
        val end = offset + size
        while (i + 3 < end) {
            if (data[i].toInt() != 0 || data[i + 1].toInt() != 0 || data[i + 2].toInt() != 1) { i++; continue }
            when (data[i + 3].toInt() and 31) {
                PARAMETERS -> config = true
                KEY_SLICE -> return if (config) Kind.CONFIG_AND_KEY else Kind.KEY
                in SLICE until KEY_SLICE -> return Kind.OTHER
            }
            i += 4
        }
        return if (config) Kind.CONFIG else Kind.OTHER
    }
}
