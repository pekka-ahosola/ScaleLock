package com.ahosola.scalelock

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.ahosola.scalelock.databinding.ActivityLockBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class LockActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLockBinding
    private lateinit var prefs: Prefs
    private var preview = false
    private var checking = false
    private var lastCheck: HealthConnect.Check? = null

    /** When the "skip today" wait is over, on the elapsed-time clock. 0 = not skipping. */
    private var skipReadyAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLockBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars()
        prefs = Prefs(this)
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)

        onBackPressedDispatcher.addCallback(this) { leave() }
        binding.btnHome.setOnClickListener { leave() }
        binding.btnCheck.setOnClickListener { check() }
        binding.btnScaleApp.setOnClickListener {
            prefs.scaleApp?.let(packageManager::getLaunchIntentForPackage)?.let(::startActivity)
        }
        binding.btnSkip.setOnClickListener {
            skipReadyAt = if (skipReadyAt == 0L) {
                SystemClock.elapsedRealtime() + SKIP_WAIT_SECONDS * 1000
            } else {
                0L
            }
            render()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // Coming back from the scale app is the usual moment for a new weigh-in to appear.
                check()
                while (true) {
                    render()
                    delay(1000)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
    }

    override fun onPause() {
        super.onPause()
        skipReadyAt = 0L // The wait only counts while this screen is open.
    }

    private fun check() {
        if (checking || preview) return
        if (prefs.state() != LockState.WaitingForWeighIn) return
        checking = true
        render()
        lifecycleScope.launch {
            lastCheck = HealthConnect.checkToday(this@LockActivity)
            checking = false
            render()
        }
    }

    private fun render() {
        if (isFinishing) return
        val state = if (preview) LockState.WaitingForWeighIn else prefs.state()
        when (state) {
            LockState.Off, LockState.Unlocked -> finish()
            LockState.WaitingForWeighIn -> renderWaiting()
            is LockState.MorningTimer -> renderTimer(state)
        }
    }

    private fun renderWaiting() = with(binding) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tvTitle.show(getString(R.string.lock_title))
        val body = when {
            preview -> getString(R.string.lock_preview)
            checking -> getString(R.string.lock_checking)
            lastCheck == HealthConnect.Check.FAILED -> getString(R.string.lock_failed)
            else -> getString(R.string.lock_body)
        }
        tvBody.show(body)
        tvTimer.isVisible = false
        btnCheck.isVisible = !preview
        btnCheck.isEnabled = !checking
        val scaleLabel = prefs.scaleApp?.let { appLabel(it) }
        btnScaleApp.isVisible = scaleLabel != null
        btnScaleApp.show(getString(R.string.lock_open_app, scaleLabel))
        tvEnds.show(getString(R.string.lock_ends, prefs.end.display(this@LockActivity)))
        renderSkip()
    }

    private fun renderTimer(state: LockState.MorningTimer) = with(binding) {
        tvTitle.show(getString(R.string.timer_title))
        tvBody.show(getString(R.string.timer_body))
        val left = Duration.between(Instant.now(), state.until).seconds.coerceAtLeast(0) + 1
        tvTimer.text = if (left >= 3600) {
            "%d:%02d:%02d".format(left / 3600, left / 60 % 60, left % 60)
        } else {
            "%d:%02d".format(left / 60, left % 60)
        }
        tvTimer.isVisible = true
        btnCheck.isVisible = false
        btnScaleApp.isVisible = false
        tvEnds.show(getString(R.string.lock_ends, prefs.end.display(this@LockActivity)))
        renderSkip()
    }

    private fun renderSkip() {
        binding.btnSkip.isVisible = !preview
        if (skipReadyAt == 0L) {
            binding.btnSkip.show(getString(R.string.skip))
            return
        }
        val left = (skipReadyAt - SystemClock.elapsedRealtime() + 999) / 1000
        if (left <= 0) {
            prefs.skippedOn = LocalDate.now()
            finish()
        } else {
            binding.btnSkip.show(getString(R.string.skip_waiting, left))
        }
    }

    /** Only touches the view when the text changes, so screen readers aren't interrupted every second. */
    private fun TextView.show(value: String) {
        if (text.toString() != value) text = value
    }

    private fun leave() {
        if (!preview) {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_PREVIEW = "preview"
        const val SKIP_WAIT_SECONDS = 60L
    }
}
