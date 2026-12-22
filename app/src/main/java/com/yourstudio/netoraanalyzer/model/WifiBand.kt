package com.yourstudio.netoraanalyzer.model

import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R

/** WiFi band with the frequency range (MHz) and channels used to chart it. */
enum class WifiBand(
    @StringRes val label: Int,
    val axis: IntRange,
    val tickChannels: List<Int>,
    /**
     * Channels worth recommending: the non-overlapping ones on 2.4 GHz, those without radar
     * restrictions on 5 GHz and the preferred scanning channels on 6 GHz.
     */
    val candidates: List<Int>
) {
    GHZ_2_4(R.string.band_24, 2400..2495, listOf(1, 3, 5, 7, 9, 11, 13), listOf(1, 6, 11)),
    GHZ_5(
        R.string.band_5, 5160..5905, listOf(36, 64, 100, 128, 149, 173),
        listOf(36, 40, 44, 48, 149, 153, 157, 161)
    ),
    GHZ_6(
        R.string.band_6, 5935..7125, listOf(1, 49, 97, 145, 193, 233),
        listOf(5, 21, 37, 53, 69, 85)
    );

    /** Center of a 20 MHz channel in MHz. */
    fun frequencyOf(channel: Int): Int = when (this) {
        GHZ_2_4 -> if (channel == 14) 2484 else 2407 + channel * 5
        GHZ_5 -> 5000 + channel * 5
        GHZ_6 -> if (channel == 2) 5935 else 5950 + channel * 5
    }

    fun channelOf(frequency: Int): Int = when (this) {
        GHZ_2_4 -> if (frequency == 2484) 14 else (frequency - 2407) / 5
        GHZ_5 -> (frequency - 5000) / 5
        GHZ_6 -> if (frequency == 5935) 2 else (frequency - 5950) / 5
    }

    companion object {
        /** Null for frequencies outside the three consumer bands, such as 60 GHz. */
        fun of(frequency: Int): WifiBand? = when (frequency) {
            in 2412..2484 -> GHZ_2_4
            in 5160..5900 -> GHZ_5
            in 5935..7125 -> GHZ_6
            else -> null
        }
    }
}
