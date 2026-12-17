package org.dhis2

import android.app.Activity
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.rules.ExternalResource
import timber.log.Timber
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class LazyActivityScenarioRule<A : Activity> : ExternalResource {

    constructor(launchActivity: Boolean, startActivityIntentSupplier: () -> Intent) {
        this.launchActivity = launchActivity
        scenarioSupplier = { ActivityScenario.launch<A>(startActivityIntentSupplier()) }
    }

    constructor(launchActivity: Boolean, startActivityIntent: Intent) {
        this.launchActivity = launchActivity
        scenarioSupplier = { ActivityScenario.launch<A>(startActivityIntent) }
    }

    constructor(launchActivity: Boolean, startActivityClass: Class<A>) {
        this.launchActivity = launchActivity
        scenarioSupplier = { ActivityScenario.launch<A>(startActivityClass) }
    }

    private var launchActivity: Boolean

    private var scenarioSupplier: () -> ActivityScenario<A>

    private var scenario: ActivityScenario<A>? = null

    private var scenarioLaunched: Boolean = false

    override fun before() {
        if (launchActivity) {
            launch()
        }
    }

    // close() waits for the main thread to go idle, which a busy screen can prevent for ever.
    override fun after() {
        val scenario = scenario ?: return
        val closing = FutureTask { scenario.close() }
        Thread(closing, "ActivityScenarioClose").apply { isDaemon = true }.start()
        try {
            closing.get(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            logMainThread()
            finishActivities()
            // Let the abandoned close() end too, or it can act on the next test's screen.
            try {
                closing.get(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (_: ExecutionException) {
            } catch (_: TimeoutException) {
            }
            throw AssertionError(
                "Activity did not close within $CLOSE_TIMEOUT_SECONDS s: the main thread never went idle",
                e,
            )
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }

    // What keeps the main thread busy: its stack and its queued messages.
    private fun logMainThread() {
        val looper = Looper.getMainLooper()
        Timber.tag("RUNNER_LOG").w(looper.thread.stackTrace.joinToString("\n", "Main thread:\n"))
        looper.dump({ Timber.tag("RUNNER_LOG").w(it) }, "")
    }

    // Posted, so a blocked main thread cannot hang this too.
    private fun finishActivities() {
        Handler(Looper.getMainLooper()).post {
            val activities = ActivityLifecycleMonitorRegistry.getInstance()
            Stage.entries
                .filter { it != Stage.DESTROYED }
                .flatMap(activities::getActivitiesInStage)
                .forEach(Activity::finish)
        }
    }

    fun launch(newIntent: Intent? = null) {
        if (scenarioLaunched) throw IllegalStateException("Scenario has already been launched!")

        newIntent?.let { scenarioSupplier = { ActivityScenario.launch<A>(it) } }

        scenario = scenarioSupplier()
        scenarioLaunched = true
    }

    fun getScenario(): ActivityScenario<A> = checkNotNull(scenario)

    private companion object {
        const val CLOSE_TIMEOUT_SECONDS = 20L
    }
}

inline fun <reified A : Activity> lazyActivityScenarioRule(
    launchActivity: Boolean = true,
    noinline intentSupplier: () -> Intent
): LazyActivityScenarioRule<A> =
    LazyActivityScenarioRule(launchActivity, intentSupplier)

inline fun <reified A : Activity> lazyActivityScenarioRule(
    launchActivity: Boolean = true,
    intent: Intent? = null
): LazyActivityScenarioRule<A> = if (intent == null) {
    LazyActivityScenarioRule(launchActivity, A::class.java)
} else {
    LazyActivityScenarioRule(launchActivity, intent)
}