package com.ahosola.scalelock

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.view.accessibility.AccessibilityManager
import androidx.appcompat.app.AppCompatActivity
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.ahosola.scalelock.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    private var health = HealthConnect.Status.NEEDS_PERMISSION

    private val askHealth =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
            refresh()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars()
        prefs = Prefs(this)

        with(binding) {
            switchEnabled.isChecked = prefs.enabled
            switchEnabled.setOnCheckedChangeListener { _, on ->
                prefs.enabled = on
                render()
            }
            rowHealth.setOnClickListener { setUpHealthConnect() }
            rowService.setOnClickListener { explainAccessibility() }
            rowApps.setOnClickListener {
                startActivity(Intent(this@MainActivity, AppPickerActivity::class.java))
            }
            rowScale.setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, AppPickerActivity::class.java)
                        .putExtra(AppPickerActivity.EXTRA_SCALE, true)
                )
            }
            rowStart.setOnClickListener { pickTime(isStart = true) }
            rowEnd.setOnClickListener { pickTime(isStart = false) }
            rowTimer.setOnClickListener { pickTimer() }
            btnPreview.setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, LockActivity::class.java)
                        .putExtra(LockActivity.EXTRA_PREVIEW, true)
                )
            }
            btnPrivacy.setOnClickListener {
                startActivity(Intent(this@MainActivity, PrivacyActivity::class.java))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        render()
        lifecycleScope.launch {
            health = HealthConnect.status(this@MainActivity)
            if (health == HealthConnect.Status.READY &&
                prefs.state() == LockState.WaitingForWeighIn
            ) {
                HealthConnect.checkToday(this@MainActivity)
            }
            render()
        }
    }

    private fun render() = with(binding) {
        val serviceOn = isServiceOn()
        val apps = prefs.blockedApps.size
        val ready = health == HealthConnect.Status.READY && serviceOn && apps > 0

        tvStatus.text = when {
            !prefs.enabled -> getString(R.string.status_off)
            !ready -> getString(R.string.status_setup)
            else -> when (val s = prefs.state()) {
                LockState.WaitingForWeighIn -> getString(R.string.status_locked)
                is LockState.MorningTimer -> getString(
                    R.string.status_timer,
                    s.until.atZone(ZoneId.systemDefault()).toLocalTime().display(this@MainActivity)
                )
                LockState.Unlocked -> getString(R.string.status_unlocked)
                LockState.Off -> getString(R.string.status_idle, prefs.start.display(this@MainActivity))
            }
        }

        tvHealth.setText(
            when (health) {
                HealthConnect.Status.READY -> R.string.done
                HealthConnect.Status.NEEDS_PERMISSION -> R.string.health_allow
                HealthConnect.Status.NEEDS_INSTALL -> R.string.health_install
                HealthConnect.Status.UNSUPPORTED -> R.string.health_unsupported
            }
        )
        tvService.setText(if (serviceOn) R.string.done else R.string.service_turn_on)
        tvApps.text = if (apps == 0) {
            getString(R.string.apps_none)
        } else {
            resources.getQuantityString(R.plurals.apps_count, apps, apps)
        }
        tvScale.text = prefs.scaleApp?.let { appLabel(it) } ?: getString(R.string.scale_none)

        tvStart.text = prefs.start.display(this@MainActivity)
        tvEnd.text = prefs.end.display(this@MainActivity)
        tvTimer.text = timerLabel(prefs.timerMinutes)
    }

    private fun setUpHealthConnect() {
        when (health) {
            HealthConnect.Status.NEEDS_INSTALL -> open(HealthConnect.installIntent())
            HealthConnect.Status.UNSUPPORTED -> message(R.string.health_unsupported)
            else -> askHealth.launch(setOf(HealthConnect.PERMISSION))
        }
    }

    /** Says what the accessibility permission is for, and gets a clear yes, before opening settings. */
    private fun explainAccessibility() {
        if (isServiceOn()) {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_body)
            .setNegativeButton(R.string.disclosure_no, null)
            .setPositiveButton(R.string.disclosure_yes) { _, _ ->
                open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
    }

    private fun pickTime(isStart: Boolean) {
        val current = if (isStart) prefs.start else prefs.end
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(
                if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H
            )
            .setHour(current.hour)
            .setMinute(current.minute)
            .setTitleText(if (isStart) R.string.start else R.string.end)
            .build()
        picker.addOnPositiveButtonClickListener {
            setTime(isStart, LocalTime.of(picker.hour, picker.minute))
        }
        picker.show(supportFragmentManager, "time")
    }

    internal fun setTime(isStart: Boolean, time: LocalTime) {
        val valid = if (isStart) time.isBefore(prefs.end) else time.isAfter(prefs.start)
        if (!valid) {
            message(R.string.time_order)
            return
        }
        if (isStart) prefs.start = time else prefs.end = time
        render()
    }

    private fun pickTimer() {
        val options = intArrayOf(0, 10, 15, 20, 30, 45, 60, 90, 120)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.timer_pick)
            .setSingleChoiceItems(
                options.map(::timerLabel).toTypedArray(),
                options.indexOf(prefs.timerMinutes)
            ) { dialog, i ->
                prefs.timerMinutes = options[i]
                dialog.dismiss()
                render()
            }
            .show()
    }

    private fun timerLabel(minutes: Int) =
        if (minutes == 0) getString(R.string.timer_none) else getString(R.string.minutes, minutes)

    private fun isServiceOn(): Boolean =
        getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo?.serviceInfo?.packageName == packageName }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            message(R.string.cannot_open)
        }
    }

    private fun message(text: Int) = Snackbar.make(binding.root, text, Snackbar.LENGTH_LONG).show()
}
