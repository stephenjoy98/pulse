package io.github.stephenjoy98.pulse.touch

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout

/**
 * A page with one text box and the keyboard open, for the emulator test: a password box with `--ez password true`, a
 * PIN box with `--ez pin true`, a box for numbers with `--ez number true`, else an ordinary one. Debug builds only.
 */
class FieldsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val field = EditText(this)
        field.hint = "Type here"
        field.inputType = when {
            intent.getBooleanExtra("password", false) -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            intent.getBooleanExtra("pin", false) -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            intent.getBooleanExtra("number", false) -> InputType.TYPE_CLASS_NUMBER
            else -> InputType.TYPE_CLASS_TEXT
        }
        setContentView(LinearLayout(this).apply {
            setPadding(48, 300, 48, 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
        })
        field.requestFocus()
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    }
}
