package com.ahosola.scalelock

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/** Runs the real screens and service on a simulated phone, and saves pictures of the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class AppTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val prefs = Prefs(app)
    private val video = "com.example.video"

    @Before fun setUp() {
        // A lock that covers the whole day, so the tests don't depend on the time they run.
        prefs.start = LocalTime.MIDNIGHT
        prefs.end = LocalTime.of(23, 59)
        prefs.blockedApps = setOf(video)
        install(video, "Video")
        install("com.example.scale", "My Scale")
        install("com.example.chat", "Chat")
    }

    private fun install(pkg: String, label: String) {
        val pm = shadowOf(app.packageManager)
        val component = ComponentName(pkg, "$pkg.Main")
        pm.addActivityIfNotPresent(component)
        pm.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        )
        pm.getInternalMutablePackageInfo(pkg).applicationInfo!!.nonLocalizedLabel = label
    }

    private fun service() = Robolectric.buildService(AppBlockerService::class.java).create().get()

    private fun AppBlockerService.opened(pkg: String) {
        @Suppress("DEPRECATION")
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        event.packageName = pkg
        onAccessibilityEvent(event)
    }

    private fun lockShown() = shadowOf(app).nextStartedActivity
        ?.component?.className == LockActivity::class.java.name

    private fun picture(activity: Activity, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        val v = activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `covers a blocked app but not others`() {
        val s = service()
        s.opened("com.example.chat")
        assertFalse(lockShown())
        s.opened(video)
        assertTrue(lockShown())
    }

    @Test fun `stops covering after the weigh-in and timer`() {
        val s = service()
        prefs.timerMinutes = 30
        prefs.weighedInAt = Instant.now()
        s.opened(video)
        assertTrue(lockShown())
        prefs.timerMinutes = 0
        s.opened(video)
        assertFalse(lockShown())
    }

    @Test fun `never covers the scale app`() {
        prefs.scaleApp = video
        service().apply { opened(video) }
        assertFalse(lockShown())
    }

    @Test fun `notification shade does not hide which app is open`() {
        val s = service()
        prefs.enabled = false
        s.opened(video)
        s.opened("com.android.systemui")
        assertFalse(lockShown())
        prefs.enabled = true
        val connected = AppBlockerService::class.java.getDeclaredMethod("onServiceConnected")
        connected.isAccessible = true
        connected.invoke(s)
        app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(lockShown())
    }

    @Test fun `phone maker's own dialer and home screen are protected`() {
        val pm = shadowOf(app.packageManager)
        val home = ComponentName("com.sec.android.app.launcher", "Home")
        pm.addActivityIfNotPresent(home)
        pm.addIntentFilterForActivity(
            home, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        )
        assertTrue("com.sec.android.app.launcher" in ProtectedApps.find(app))
        assertTrue(app.packageName in ProtectedApps.find(app))
    }

    @Test fun `skip waits a minute, then unlocks today only`() {
        val c = Robolectric.buildActivity(LockActivity::class.java).setup()
        val a = c.get()
        a.findViewById<android.view.View>(R.id.btnSkip).performClick()
        shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.SECONDS)
        assertNull(prefs.skippedOn)
        assertFalse(a.isFinishing)
        shadowOf(Looper.getMainLooper()).idleFor(12, TimeUnit.SECONDS)
        assertEquals(LocalDate.now(), prefs.skippedOn)
        assertTrue(a.isFinishing)
    }

    @Test fun `leaving the lock screen cancels the skip`() {
        val c = Robolectric.buildActivity(LockActivity::class.java).setup()
        c.get().findViewById<android.view.View>(R.id.btnSkip).performClick()
        c.pause()
        shadowOf(Looper.getMainLooper()).idleFor(90, TimeUnit.SECONDS)
        assertNull(prefs.skippedOn)
    }

    @Test fun `start cannot be set after end`() {
        prefs.end = LocalTime.of(11, 0)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.setTime(isStart = true, LocalTime.of(12, 0))
        assertEquals(LocalTime.MIDNIGHT, prefs.start)
        a.setTime(isStart = true, LocalTime.of(6, 15))
        assertEquals(LocalTime.of(6, 15), prefs.start)
    }

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-420dpi")
    @Test fun `picture in dark mode`() {
        picture(Robolectric.buildActivity(MainActivity::class.java).setup().get(), "main_dark")
    }

    @Test fun `pictures of every screen`() {
        picture(Robolectric.buildActivity(LockActivity::class.java).setup().get(), "lock_no_scale_app")
        prefs.scaleApp = "com.example.scale"
        val lock = Robolectric.buildActivity(LockActivity::class.java).setup().get()
        // The simulated phone has no Health Connect, so show the text a real phone shows.
        shadowOf(Looper.getMainLooper()).idle()
        lock.findViewById<android.widget.TextView>(R.id.tvBody).setText(R.string.lock_body)
        val v = lock.window.decorView
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(v.width, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(v.height, android.view.View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, v.width, v.height)
        picture(lock, "lock")
        prefs.weighedInAt = Instant.now().minus(5, ChronoUnit.MINUTES)
        picture(Robolectric.buildActivity(LockActivity::class.java).setup().get(), "timer")
        prefs.start = LocalTime.of(5, 0)
        prefs.end = LocalTime.of(11, 0)
        picture(Robolectric.buildActivity(MainActivity::class.java).setup().get(), "main")
        picture(Robolectric.buildActivity(PrivacyActivity::class.java).setup().get(), "privacy")
        val picker = Robolectric.buildActivity(AppPickerActivity::class.java).setup().get()
        repeat(20) {
            Thread.sleep(50)
            shadowOf(Looper.getMainLooper()).idle()
        }
        picture(picker, "picker")
        assertNotNull(picker)
    }
}
