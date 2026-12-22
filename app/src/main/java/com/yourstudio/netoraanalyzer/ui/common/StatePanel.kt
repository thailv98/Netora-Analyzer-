package com.yourstudio.netoraanalyzer.ui.common

import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.yourstudio.netoraanalyzer.R

/** Drives view_state.xml: the one look for loading, empty, permission and error states. */
class StatePanel(private val root: View) {
    private val progress: View = root.findViewById(R.id.stateProgress)
    private val icon: ImageView = root.findViewById(R.id.stateIcon)
    private val title: TextView = root.findViewById(R.id.stateTitle)
    private val message: TextView = root.findViewById(R.id.stateMessage)
    private val button: Button = root.findViewById(R.id.stateButton)

    fun showLoading() {
        root.isVisible = true
        progress.isVisible = true
        icon.isVisible = false
        title.setText(R.string.state_loading)
        message.isVisible = false
        button.isVisible = false
    }

    fun show(
        @DrawableRes iconRes: Int,
        titleText: CharSequence,
        messageText: CharSequence,
        @StringRes action: Int? = null,
        onAction: () -> Unit = {}
    ) {
        root.isVisible = true
        progress.isVisible = false
        icon.isVisible = true
        icon.setImageResource(iconRes)
        title.text = titleText
        message.isVisible = true
        message.text = messageText
        button.isVisible = action != null
        action?.let(button::setText)
        button.setOnClickListener { onAction() }
    }

    fun hide() {
        root.isVisible = false
    }
}
