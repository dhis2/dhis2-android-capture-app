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
 * closing, or hid less than [SETTLE_MILLIS] ago.
 * A cause still busy after [MAX_BUSY_MILLIS] is logged and ignored until it clears, so the
 * resource can slow a test but never hang it.
 */
object ScreenTransitionIdlingResource : IdlingResource {
    private const val SETTLE_MILLIS = 300L
    private const val LAUNCH_GRACE_MILLIS = 1_000L
    private const val KEYBOARD_HIDE_TIMEOUT_MILLIS = 2_000L
    private const val POLL_MILLIS = 50L
    private const val MAX_BUSY_MILLIS = 5_000L
    private const val NONE = -1L

    private enum class Cause { LAUNCH, ACTIVITY, KEYBOARD }

    private class Busy(
        val cause: Cause,
        val reason: String,
    )

    private val TRANSITIONAL_STAGES =
        listOf(
            Stage.PRE_ON_CREATE,
            Stage.CREATED,
            Stage.STARTED,
            Stage.RESTARTED,
        )

    // An activity that called finish() stays RESUMED until the system pauses it.
    private val CLOSING_STAGES = listOf(Stage.RESUMED, Stage.PAUSED, Stage.STOPPED)

    private val handler = Handler(Looper.getMainLooper())
    private var callback: IdlingResource.ResourceCallback? = null

    // Written from the test thread by ActivityScenario launches.
    @Volatile
    private var launchRequestedAt = NONE

    @Volatile
    private var resumedActivity: Activity? = null

    // The activity on screen when the launch was requested.
    @Volatile
    private var launchingActivity: Activity? = null

    private var imeAnimating = false
    private var hideRequestedAt = NONE
    private var quietUntil = NONE
    private var keyboardWasVisible = false

    private var busySince = NONE
    private val causeSince = mutableMapOf<Cause, Long>()
    private val ignoredCauses = mutableSetOf<Cause>()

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
                launchingActivity = resumedActivity
                launchRequestedAt = SystemClock.uptimeMillis()
                return null
            }
        }

    private val lifecycleCallback =
        ActivityLifecycleCallback { activity, stage ->
            // The launched activity exists, so the stage checks take over. Or the launching one
            // stopped (another app opened) or resumed (onNewIntent), so nothing will be created.
            val launchArrived =
                stage == Stage.PRE_ON_CREATE ||
                    stage == Stage.RESTARTED ||
                    (activity === launchingActivity && (stage == Stage.STOPPED || stage == Stage.RESUMED))
            if (launchArrived) clearLaunch()
            if (stage == Stage.RESUMED) {
                resumedActivity = activity
                observeKeyboard(activity)
            }
            if (stage == Stage.DESTROYED) {
                if (activity === resumedActivity) resumedActivity = null
                if (activity === launchingActivity) launchingActivity = null
                if (activity.window?.decorView === observedDecorView) stopObservingKeyboard()
            }
        }

    // isIdleNow reschedules this while busy and reports the transition to idle.
    private val poll = Runnable { isIdleNow() }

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
                ?.let {
                    resumedActivity = it
                    observeKeyboard(it)
                }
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

    /** Call on the main thread right after asking the keyboard to hide. */
    fun onKeyboardHideRequested() {
        if (isKeyboardVisible()) {
            hideRequestedAt = SystemClock.uptimeMillis()
        }
    }

    override fun getName(): String = "ScreenTransitionIdlingResource"

    override fun registerIdleTransitionCallback(callback: IdlingResource.ResourceCallback) {
        this.callback = callback
    }

    override fun isIdleNow(): Boolean {
        // View state is only readable on the main thread; other callers get the last answer.
        if (Looper.myLooper() != Looper.getMainLooper()) return lastIdle

        val now = SystemClock.uptimeMillis()
        val idle = activeBusy(now) == null
        if (idle) {
            if (busySince != NONE) {
                Timber.tag("RUNNER_LOG").d("Screen settled after ${now - busySince} ms")
            }
            busySince = NONE
        } else {
            if (busySince == NONE) busySince = now
            handler.removeCallbacks(poll)
            handler.postDelayed(poll, POLL_MILLIS)
        }
        // Espresso only learns that a busy resource went idle through this callback, and
        // fails the test if this method says idle first.
        if (idle && !lastIdle) callback?.onTransitionToIdle()
        lastIdle = idle
        return idle
    }

    private fun activeBusy(now: Long): Busy? {
        val causes = busyCauses(now)
        val present = causes.map { it.cause }.toSet()
        ignoredCauses.retainAll(present)
        // Each cause gets its own MAX_BUSY_MILLIS, counted from when it started.
        causeSince.keys.retainAll(present)
        present.forEach { causeSince.getOrPut(it) { now } }
        var active = causes.firstOrNull { it.cause !in ignoredCauses }
        while (active != null && now - causeSince.getValue(active.cause) > MAX_BUSY_MILLIS) {
            Timber
                .tag("RUNNER_LOG")
                .w("Screen still changing after $MAX_BUSY_MILLIS ms (${active.reason}); not waiting for it")
            giveUp(active.cause)
            active = causes.firstOrNull { it.cause !in ignoredCauses }
        }
        return active
    }

    private fun clearLaunch() {
        launchRequestedAt = NONE
        launchingActivity = null
    }

    // Clears the state behind a cause, so a stale flag cannot keep it ignored.
    private fun giveUp(cause: Cause) {
        ignoredCauses += cause
        when (cause) {
            Cause.LAUNCH -> clearLaunch()
            Cause.ACTIVITY -> Unit
            Cause.KEYBOARD -> {
                imeAnimating = false
                hideRequestedAt = NONE
                quietUntil = NONE
            }
        }
    }

    private fun busyCauses(now: Long): List<Busy> {
        val keyboardVisible = isKeyboardVisible()
        if (keyboardWasVisible && !keyboardVisible) {
            quietUntil = now + SETTLE_MILLIS
        }
        keyboardWasVisible = keyboardVisible

        val causes = mutableListOf<Busy>()
        if (launchRequestedAt != NONE) {
            if (now - launchRequestedAt < LAUNCH_GRACE_MILLIS) {
                causes += Busy(Cause.LAUNCH, "activity launch requested")
            } else {
                clearLaunch()
            }
        }
        activityReason()?.let { causes += Busy(Cause.ACTIVITY, it) }
        keyboardReason(now, keyboardVisible)?.let { causes += Busy(Cause.KEYBOARD, it) }
        return causes
    }

    private fun activityReason(): String? {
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
        return null
    }

    private fun keyboardReason(
        now: Long,
        keyboardVisible: Boolean,
    ): String? {
        if (hideRequestedAt != NONE) {
            if (keyboardVisible && now - hideRequestedAt < KEYBOARD_HIDE_TIMEOUT_MILLIS) {
                return "soft keyboard is hiding"
            }
            hideRequestedAt = NONE
        }
        return when {
            imeAnimating -> "soft keyboard is animating"
            keyboardVisible && !inputMethodManager.isAcceptingText -> "soft keyboard is closing"
            now < quietUntil -> "soft keyboard is settling"
            else -> null
        }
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
        // An animation cut off here never reports its end.
        if (imeAnimating) {
            imeAnimating = false
            quietUntil = SystemClock.uptimeMillis() + SETTLE_MILLIS
        }
    }

    private fun reset() {
        handler.removeCallbacks(poll)
        if (!lastIdle) callback?.onTransitionToIdle()
        clearLaunch()
        resumedActivity = null
        imeAnimating = false
        hideRequestedAt = NONE
        quietUntil = NONE
        keyboardWasVisible = false
        busySince = NONE
        causeSince.clear()
        ignoredCauses.clear()
        lastIdle = true
    }
}
