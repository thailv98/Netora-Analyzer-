package com.yourstudio.netoraanalyzer.ui.common

import androidx.annotation.DrawableRes

data class MenuRow(
    @DrawableRes val icon: Int,
    val title: String,
    val subtitle: String,
    val onClick: (() -> Unit)? = null
)
