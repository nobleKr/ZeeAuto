package com.andrerinas.openheadunit.vehicle

import android.content.Context

/** The Zeekr edition's own choices, kept apart from DiAuto's settings. All but the last apply at once. */
internal class ZeekrSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("zeekr", Context.MODE_PRIVATE)

    enum class Layout { AUTO, SIDE, CENTRE }

    /** Where the dashboard shows the map; [Layout.AUTO] follows the layout chosen in the car. */
    var layout: Layout
        get() = Layout.values().getOrElse(prefs.getInt("cluster-layout", 0)) { Layout.AUTO }
        set(value) = prefs.edit().putInt("cluster-layout", value.ordinal).apply()

    enum class Card { OFF, HOME, EVERYWHERE }

    /** Where the dashboard map also shows as a card on the centre screen while Android Auto is in the background. */
    var card: Card
        get() = Card.values().getOrElse(prefs.getInt("map-card", 0)) { Card.OFF }
        set(value) = prefs.edit().putInt("map-card", value.ordinal).apply()

    var hudMap: Boolean by flag("hud-map", true)

    /** Land black and roads lit, as the stock HUD map; otherwise the map as the phone draws it. */
    var hudDark: Boolean by flag("hud-dark", true)

    /** The same colours for the dashboard map. */
    var dashboardDark: Boolean by flag("cluster-dark", false)

    /** The charge in a corner of the HUD, on the 001's only. */
    var hudBattery: Boolean by flag("hud-battery", false)

    /** The lanes before a turn on the dashboard, where the phone sends them. */
    var lanes: Boolean by flag("cluster-lanes", true)

    /**
     * Also report the navigation's state as the stock one does. Off at first: the car's driver assistance is
     * told by the same message, and there is no route of the car's own behind it.
     */
    var navigationState: Boolean by flag("navigation-state", false)
    var mediaCenter: Boolean by flag("media-center", true)

    /** Select the phone as the car's music source by itself, as opposed to when the driver picks it. */
    var mediaSelect: Boolean by flag("media-select", true)

    /** Drop the car's own Bluetooth music link to the phone during a session. */
    var dropBluetoothMusic: Boolean by flag("drop-bluetooth-music", false)

    private fun flag(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<ZeekrSettings, Boolean> {
        override fun getValue(thisRef: ZeekrSettings, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, default)
        override fun setValue(thisRef: ZeekrSettings, property: kotlin.reflect.KProperty<*>, value: Boolean) =
            prefs.edit().putBoolean(key, value).apply()
    }
}
