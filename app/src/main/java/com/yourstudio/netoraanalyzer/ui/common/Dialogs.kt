package com.yourstudio.netoraanalyzer.ui.common

import android.app.Activity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import com.yourstudio.netoraanalyzer.R

private const val MAX_NAME_LENGTH = 60

/** Asks for one short text; blank input is ignored. */
fun Activity.promptText(
    @StringRes title: Int,
    @StringRes hint: Int,
    initial: String = "",
    onText: (String) -> Unit
) {
    val view = layoutInflater.inflate(R.layout.dialog_text, null)
    view.findViewById<TextInputLayout>(R.id.editDialogLayout).setHint(hint)
    val input = view.findViewById<EditText>(R.id.editDialog)
    input.setText(initial)
    input.selectAll()
    fun submit() {
        val text = input.text.toString().trim().take(MAX_NAME_LENGTH)
        if (text.isNotEmpty()) onText(text)
    }

    val dialog = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setView(view)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(R.string.action_save) { _, _ -> submit() }
        .create()
    input.setOnEditorActionListener { _, action, _ ->
        if (action == EditorInfo.IME_ACTION_DONE) {
            submit()
            dialog.dismiss()
        }
        action == EditorInfo.IME_ACTION_DONE
    }
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
    input.requestFocus()
}

/** Tests move up to 100 MB on metered connections, which may cost money. */
fun Activity.confirmMeteredTest(onConfirm: () -> Unit) {
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.speed_metered_title)
        .setMessage(R.string.speed_metered_message)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(R.string.action_start_test) { _, _ -> onConfirm() }
        .show()
}
