package org.dhis2.common.idlingresources

import android.app.Activity
import android.app.Instrumentation.ActivityMonitor
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.IdlingResource
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import timber.log.Timber

/**
 * Busy while the screen is changing, so Espresso and Compose don't act on it:
 * an activity is launching, starting or closing, or the soft keyboard is moving, still
 * closing after its dialog went away, or hid less than [SETTLE_MILLIS] ago.
 * Each busy period is capped at [MAX_BUSY_MILLIS], so it can slow a test but never hang it.
 */
object ScreenTransitionIdlingResource : IdlingResource {
    private const val SETTLE_MILLIS = 300L
    private const val LAUNCH_GRACE_MILLIS = 1_000L
    private const val POLL_MILLIS = 50L
    private const val MAX_BUSY_MILLIS = 5_000L
    private const val NONE = -1L

    private val TRANSITIONAL_STAGES =
        listOf(
            Stage.PRE_ON_CREATE,
            Stage.CREATED,
            Stage.STARTED,
            Stage.RESTARTED,
        )
    private val CLOSING_STAGES = listOf(Stage.PAUSED, Stage.STOPPED)

    private val handler = Handler(Looper.getMainLooper())
    private var callback: IdlingResource.ResourceCallback? = null

    // Written from the test thread by ActivityScenario launches.
    @Volatile
    private var launchRequestedAt = NONE

    private var imeAnimating = false
    private var quietUntil = NONE
    private var keyboardWasVisible = false

    private var busySince = NONE
    private var busyReason: String? = null
    private var gaveUp = false

    @Volatile
    private var lastIdle = true

    private var observedDecorView: View? = null

    private val inputMethodManager: InputMethodManager by lazy {
        getInstrumentation().targetContext.getSystemService(InputMethodManager::class.java)
    }

    private val launchMonitor =
        object : ActivityMonitor() {
            // Only observes: returning null lets the start go ahead.
            override fun onStartActivity(intent: Intent): ActivityResult? {
                launchRequestedAt = SystemClock.uptimeMillis()
                return null
            }
        }

    private val lifecycleCallback =
        ActivityLifecycleCallback { activity, stage ->
            launchRequestedAt = NONE
            if (stage == Stage.RESUMED) {
                observeKeyboard(activity)
            }
            if (stage == Stage.DESTROYED && activity.window?.decorView === observedDecorView) {
                stopObservingKeyboard()
            }
        }

    private val poll =
        object : Runnable {
            override fun run() {
                if (isIdleNow) {
                    callback?.onTransitionToIdle()
                } else {
                    handler.postDelayed(this, POLL_MILLIS)
                }
            }
        }

    /** Call once before each test. */
    fun start() {
        getInstrumentation().runOnMainSync {
            reset()
            // Before API 26 the monitor is never notified and would match every start.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getInstrumentation().addMonitor(launchMonitor)
            }
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(lifecycleCallback)
            ActivityLifecycleMonitorRegistry
                .getInstance()
                .getActivitiesInStage(Stage.RESUMED)
                .firstOrNull()
                ?.let { observeKeyboard(it) }
        }
    }

    /** Call once after each test. */
    fun stop() {
        getInstrumentation().runOnMainSync {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getInstrumentation().removeMonitor(launchMonitor)
            }
            ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(lifecycleCallback)
            stopObservingKeyboard()
            reset()
        }
    }

    /** Covers the frames between asking the keyboard to hide and it starting to move. */
    fun onKeyboardHideRequested() {
        quietUntil = SystemClock.uptimeMillis() + SETTLE_MILLIS
    }

    override fun getName(): String = "ScreenTransitionIdlingResource"

    override fun registerIdleTransitionCallback(callback: IdlingResource.ResourceCallback) {
        this.callback = callback
    }

    override fun isIdleNow(): Boolean {
        // View state is only readable on the main thread; other callers get the last answer.
        if (Looper.myLooper() != Looper.getMainLooper()) return lastIdle

        val now = SystemClock.uptimeMillis()
        val reason = busyReason(now)
        val idle =
            when {
                reason == null -> {
                    if (busySince != NONE) {
                        Timber.tag("RUNNER_LOG").d("Screen settled after ${now - busySince} ms")
                    }
                    busySince = NONE
                    busyReason = null
                    gaveUp = false
                    true
                }

                gaveUp -> true

                busySince == NONE -> {
                    busySince = now
                    busyReason = reason
                    false
                }

                now - busySince > MAX_BUSY_MILLIS -> {
                    Timber
                        .tag("RUNNER_LOG")
                        .w("Screen still changing after $MAX_BUSY_MILLIS ms ($busyReason); not waiting")
                    gaveUp = true
                    launchRequestedAt = NONE
                    imeAnimating = false
                    quietUntil = NONE
                    true
                }

                else -> false
            }
        if (!idle) {
            handler.removeCallbacks(poll)
            handler.postDelayed(poll, POLL_MILLIS)
        }
        lastIdle = idle
        return idle
    }

    private fun busyReason(now: Long): String? {
        // Before the early returns, so a hide during another wait still gets its settle time.
        val keyboardVisible = isKeyboardVisible()
        if (keyboardWasVisible && !keyboardVisible) {
            quietUntil = now + SETTLE_MILLIS
        }
        keyboardWasVisible = keyboardVisible

        if (launchRequestedAt != NONE) {
            if (now - launchRequestedAt < LAUNCH_GRACE_MILLIS) return "activity launch requested"
            launchRequestedAt = NONE
        }
        val activities = ActivityLifecycleMonitorRegistry.getInstance()
        TRANSITIONAL_STAGES.forEach { stage ->
            activities.getActivitiesInStage(stage).firstOrNull()?.let {
                return "${it.javaClass.simpleName} is $stage"
            }
        }
        CLOSING_STAGES.forEach { stage ->
            activities.getActivitiesInStage(stage).firstOrNull { it.isFinishing }?.let {
                return "${it.javaClass.simpleName} is closing"
            }
        }
        if (imeAnimating) return "soft keyboard is animating"
        if (keyboardVisible && !inputMethodManager.isAcceptingText) return "soft keyboard is closing"
        if (now < quietUntil) return "soft keyboard is settling"
        return null
    }

    // The activity's insets also include a keyboard opened by one of its dialogs.
    private fun isKeyboardVisible(): Boolean =
        observedDecorView
            ?.let { ViewCompat.getRootWindowInsets(it) }
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true

    // The keyboard's own animation; window size is unreliable on edge-to-edge screens.
    private fun observeKeyboard(activity: Activity) {
        val decorView = activity.window?.decorView ?: return
        if (decorView === observedDecorView) return
        stopObservingKeyboard()
        observedDecorView = decorView
        ViewCompat.setWindowInsetsAnimationCallback(
            decorView,
            object : WindowInsetsAnimationCompat.Callback(
                WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE,
            ) {
                override fun onStart(
                    animation: WindowInsetsAnimationCompat,
                    bounds: WindowInsetsAnimationCompat.BoundsCompat,
                ): WindowInsetsAnimationCompat.BoundsCompat {
                    if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) {
                        imeAnimating = true
                    }
                    return bounds
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: List<WindowInsetsAnimationCompat>,
                ): WindowInsetsCompat = insets

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) {
                        imeAnimating = false
                        quietUntil = SystemClock.uptimeMillis() + SETTLE_MILLIS
                    }
                }
            },
        )
    }

    private fun stopObservingKeyboard() {
        observedDecorView?.let { ViewCompat.setWindowInsetsAnimationCallback(it, null) }
        observedDecorView = null
    }

    private fun reset() {
        handler.removeCallbacks(poll)
        launchRequestedAt = NONE
        imeAnimating = false
        quietUntil = NONE
        keyboardWasVisible = false
        busySince = NONE
        busyReason = null
        gaveUp = false
        lastIdle = true
    }
}
