package com.andrerinas.openheadunit.vehicle

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.utils.AppLog
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** The Zeekr edition's own settings: a tap changes a value, which is kept at once. */
internal object ZeekrSettingsDialog {
    private class Row(val title: Int, val description: Int, val value: () -> Int, val tap: () -> Unit)

    fun show(activity: Activity) {
        val settings = ZeekrSettings(activity)
        fun onOff(on: Boolean) = if (on) R.string.zeekr_on else R.string.zeekr_off
        val rows = listOf(
            Row(R.string.zeekr_layout, R.string.zeekr_layout_description, {
                when (settings.layout) {
                    ZeekrSettings.Layout.AUTO -> R.string.zeekr_layout_auto
                    ZeekrSettings.Layout.SIDE -> R.string.zeekr_layout_side
                    ZeekrSettings.Layout.CENTRE -> R.string.zeekr_layout_centre
                }
            }) { settings.layout = ZeekrSettings.Layout.values().let { all -> all[(settings.layout.ordinal + 1) % all.size] } },
            Row(R.string.zeekr_hud_map, R.string.zeekr_hud_map_description, { onOff(settings.hudMap) }) { settings.hudMap = !settings.hudMap },
            Row(R.string.zeekr_hud_dark, R.string.zeekr_hud_dark_description, { onOff(settings.hudDark) }) { settings.hudDark = !settings.hudDark },
            Row(R.string.zeekr_media, R.string.zeekr_media_description, { onOff(settings.mediaCenter) }) { settings.mediaCenter = !settings.mediaCenter },
            Row(R.string.zeekr_media_select, R.string.zeekr_media_select_description, { onOff(settings.mediaSelect) }) { settings.mediaSelect = !settings.mediaSelect },
            Row(R.string.zeekr_bluetooth_music, R.string.zeekr_bluetooth_music_description, { onOff(settings.dropBluetoothMusic) }) {
                settings.dropBluetoothMusic = !settings.dropBluetoothMusic
            },
            Row(R.string.zeekr_car_data, R.string.zeekr_car_data_description, { R.string.zeekr_check }) { checkCarData(activity) },
        )
        val dialog = MaterialAlertDialogBuilder(activity, R.style.DarkAlertDialog)
            .setTitle(R.string.zeekr_settings)
            .setPositiveButton(android.R.string.ok, null)
        val list = ListView(dialog.context)
        val adapter = RowAdapter(dialog.context, rows)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            rows[position].tap()
            adapter.notifyDataSetChanged()
        }
        dialog.setView(list).show()
    }

    private class RowAdapter(private val context: Context, private val rows: List<Row>) : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, reused: View?, parent: ViewGroup): View {
            val view = reused ?: android.view.LayoutInflater.from(context).inflate(android.R.layout.simple_list_item_2, parent, false)
            val row = rows[position]
            val title = context.getString(row.title) + ": " + context.getString(row.value())
            view.findViewById<TextView>(android.R.id.text1).text = title
            view.findViewById<TextView>(android.R.id.text2).setText(row.description)
            return view
        }
    }

    /** Shows what the car answers, and puts it into the log for the report. Nothing of it goes to the phone. */
    private fun checkCarData(activity: Activity) {
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            val missing = ZeekrCarData.PERMISSIONS.filter {
                activity.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            // Android shows nothing when it knows no such permission; the check below then says what is missing.
            if (missing.isNotEmpty() && !asked) {
                asked = true
                activity.requestPermissions(missing.toTypedArray(), 0)
                return
            }
        }
        Thread({
            val lines = ZeekrCarData.read(activity.applicationContext)
            lines.forEach { AppLog.i("ZeekrCarData: $it") }
            activity.runOnUiThread {
                if (!activity.isFinishing) MaterialAlertDialogBuilder(activity, R.style.DarkAlertDialog)
                    .setTitle(R.string.zeekr_car_data)
                    .setMessage(lines.joinToString("\n"))
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }, "zeekr-car-data").start()
    }

    private var asked = false
}
