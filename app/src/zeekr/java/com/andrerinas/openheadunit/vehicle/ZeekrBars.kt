package com.andrerinas.openheadunit.vehicle

import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.Window
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.aap.AapProjectionActivity

/** The car's bars take the colour of the app's screen, with dark icons on a light one. Over Android Auto they stay black. */
internal object ZeekrBars {
    fun style(window: Window, root: View) {
        val context = root.context
        if (context is AapProjectionActivity || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION") run {
            window.statusBarColor = ContextCompat.getColor(context, R.color.da_background)
            window.navigationBarColor = ContextCompat.getColor(context, R.color.da_background)
        }
        val bars = WindowInsetsControllerCompat(window, window.decorView)
        bars.isAppearanceLightStatusBars = !night
        bars.isAppearanceLightNavigationBars = !night
    }
}
