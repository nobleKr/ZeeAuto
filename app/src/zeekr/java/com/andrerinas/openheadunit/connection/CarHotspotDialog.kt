package com.andrerinas.openheadunit.connection

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.inputmethod.EditorInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.utils.Settings
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Asks for the hotspot's name and password. They are saved in the app only, never written to the car. */
internal object CarHotspotDialog {
    fun show(activity: Activity, onClosed: () -> Unit, onSaved: () -> Unit) {
        val settings = Settings(activity)
        val padding = (24 * activity.resources.displayMetrics.density).toInt()
        val name = EditText(activity).apply {
            setHint(R.string.setup_hotspot_name)
            setText(settings.hotspotSsid)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_NEXT or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val secret = EditText(activity).apply {
            setHint(R.string.setup_hotspot_password)
            setText(settings.hotspotPassword)
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val fields = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, padding / 2)
            addView(TextView(activity).apply { setText(R.string.car_hotspot_ask) })
            addView(name)
            addView(secret)
            addView(CheckBox(activity).apply {
                setText(R.string.setup_show_password)
                setOnCheckedChangeListener { _, checked ->
                    secret.transformationMethod = if (checked) null else PasswordTransformationMethod.getInstance()
                    secret.setSelection(secret.text.length)
                }
            })
        }
        val dialog = MaterialAlertDialogBuilder(activity, R.style.DarkAlertDialog)
            .setTitle(R.string.setup_car_hotspot_details)
            .setView(ScrollView(activity).apply { addView(fields) })
            .setPositiveButton(R.string.setup_save_details, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnDismissListener { onClosed() }
        dialog.setOnShowListener {
            // Set here so that a mistake keeps the dialog open.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val ssid = name.text.toString().trim()
                val key = secret.text.toString()
                when {
                    !validName(ssid) -> name.error = activity.getString(R.string.setup_invalid_hotspot_name)
                    !validKey(key) -> secret.error = activity.getString(R.string.setup_invalid_hotspot_password)
                    else -> {
                        settings.saveHotspotDetails(ssid, key)
                        dialog.dismiss()
                        onSaved()
                    }
                }
            }
        }
        dialog.show()
    }

    // The same limits as the form in Connection setup.
    internal fun validName(value: String) =
        value.isNotEmpty() && '\u0000' !in value && value.toByteArray(Charsets.UTF_8).size <= 32
    internal fun validKey(value: String) = value.length in 8..63 && value.all { it.code in 32..126 }
}
