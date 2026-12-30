package com.ahosola.scalelock

import android.content.Context
import android.content.pm.PackageManager
import android.text.format.DateFormat
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Shown in the phone's own 12- or 24-hour style. */
fun LocalTime.display(context: Context): String =
    format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"))

fun Context.appLabel(pkg: String): String? = try {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    null
}

/** Android 15+ draws apps behind the system bars, so keep content clear of them and the keyboard. */
fun View.padForSystemBars() {
    val (l, t, r, b) = listOf(paddingLeft, paddingTop, paddingRight, paddingBottom)
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val i = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or
                WindowInsetsCompat.Type.ime()
        )
        v.updatePadding(l + i.left, t + i.top, r + i.right, b + i.bottom)
        insets
    }
}
