package com.yourstudio.netoraanalyzer.ui.common

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BillingError
import com.yourstudio.netoraanalyzer.model.BufferbloatGrade
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.SignalQuality

@get:StringRes
val ConnectionState.label: Int
    get() = when (this) {
        ConnectionState.WIFI -> R.string.network_wifi
        ConnectionState.CELLULAR -> R.string.network_cellular
        ConnectionState.OTHER -> R.string.network_other
        ConnectionState.OFFLINE -> R.string.conn_offline
    }

@get:StringRes
val SignalQuality.label: Int
    get() = when (this) {
        SignalQuality.EXCELLENT -> R.string.signal_excellent
        SignalQuality.GOOD -> R.string.signal_good
        SignalQuality.FAIR -> R.string.signal_fair
        SignalQuality.WEAK -> R.string.signal_weak
    }

@get:ColorRes
val SignalQuality.color: Int
    get() = when (this) {
        SignalQuality.EXCELLENT -> R.color.signal_excellent
        SignalQuality.GOOD -> R.color.signal_good
        SignalQuality.FAIR -> R.color.signal_fair
        SignalQuality.WEAK -> R.color.signal_weak
    }

@get:StringRes
val BufferbloatGrade.message: Int
    get() = when (this) {
        BufferbloatGrade.A -> R.string.bloat_grade_a
        BufferbloatGrade.B -> R.string.bloat_grade_b
        BufferbloatGrade.C -> R.string.bloat_grade_c
        BufferbloatGrade.D -> R.string.bloat_grade_d
        BufferbloatGrade.F -> R.string.bloat_grade_f
    }

@get:ColorRes
val BufferbloatGrade.color: Int
    get() = when (this) {
        BufferbloatGrade.A -> R.color.signal_excellent
        BufferbloatGrade.B -> R.color.signal_good
        BufferbloatGrade.C -> R.color.signal_fair
        BufferbloatGrade.D, BufferbloatGrade.F -> R.color.signal_weak
    }

@get:StringRes
val BillingError.label: Int
    get() = when (this) {
        BillingError.OFFLINE -> R.string.billing_offline
        BillingError.UNAVAILABLE -> R.string.billing_unavailable
        BillingError.FAILED -> R.string.billing_failed
    }
