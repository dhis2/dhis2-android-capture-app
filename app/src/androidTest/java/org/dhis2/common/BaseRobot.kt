package org.dhis2.common

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.FailureHandler
import androidx.test.espresso.IdlingResourceTimeoutException
import androidx.test.espresso.NoMatchingViewException
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.base.DefaultFailureHandler
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.util.TreeIterables
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import org.dhis2.common.idlingresources.ScreenTransitionIdlingResource
import org.hamcrest.Matcher
import java.lang.Thread.sleep

open class BaseRobot {

    fun pressBack(): BaseRobot {
        UiDevice.getInstance(getInstrumentation()).pressBack()
        return this
    }

    fun closeKeyboard() {
        try {
            val instrumentation = getInstrumentation()
            instrumentation.runOnMainSync {
                // Try to find a resumed Activity to obtain a window token
                val activity = try {
                    ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(
                            Stage.RESUMED
                        )
                        .firstOrNull()
                } catch (_: Throwable) {
                    null
                }

                val context = activity ?: return@runOnMainSync
                val view = context.currentFocus ?: context.window?.decorView
                val imm =
                    context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                if (view != null && imm != null) {
                    imm.hideSoftInputFromWindow(view.windowToken, 0)
                    // The keyboard hides asynchronously and resizes the window as it goes:
                    // the next action waits for it instead of tapping a moving view.
                    ScreenTransitionIdlingResource.onKeyboardHideRequested()
                }
            }
        } catch (_: Exception) {
            // Ignore keyboard close failures during cleanup
            // This can happen if the activity is already finishing or doesn't have focus
        }
    }

    fun isKeyboardVisible(): Boolean {
        var visible = false
        getInstrumentation().runOnMainSync {
            val decorView = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)
                .firstOrNull()
                ?.window
                ?.decorView
            visible = decorView
                ?.let { ViewCompat.getRootWindowInsets(it) }
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        return visible
    }

    fun itemWithTextIsDisplayed(
        text: String,
        substring: Boolean,
        composeTestRule: ComposeContentTestRule
    ) {
        composeTestRule.onNodeWithText(text, substring)
            .assertIsDisplayed()
    }

    /**
     * Waits until at least one node matching [matcher] is displayed on screen, not only present
     * in the semantics tree. Use it for content that Compose idling does not wait for, such as a
     * View-based bottom sheet sliding in or state set on an untracked coroutine: the node can
     * exist before it is on screen, so `waitUntilAtLeastOneExists` + `assertIsDisplayed()` races
     * it. Any matching node is accepted: make [matcher] specific enough to identify one node.
     */
    fun ComposeTestRule.waitUntilDisplayed(
        matcher: SemanticsMatcher,
        timeoutMillis: Long = TIMEOUT,
    ) {
        waitUntil("a node ${matcher.description} is displayed", timeoutMillis) {
            val nodes = onAllNodes(matcher)
            nodes.fetchSemanticsNodes().indices.any { index ->
                try {
                    nodes[index].assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
        }
    }

    fun waitToDebounce(millis: Long) {
        sleep(millis)
    }

    /**
     * Waits until the view matched by [viewMatcher] has stopped moving on screen.
     *
     * Use before clicking a view that an animation may still be repositioning, such as one
     * next to a keyboard that is opening or closing.
     */
    fun waitUntilViewIsStable(viewMatcher: Matcher<View>, waitMillis: Long = TIMEOUT) {
        waitForView(viewMatcher, waitMillis.toInt()).perform(waitForStablePosition(waitMillis))
    }

    private fun waitForStablePosition(timeoutMillis: Long): ViewAction = object : ViewAction {

        override fun getConstraints(): Matcher<View> = isDisplayed()

        override fun getDescription(): String = "wait until the view stops moving on screen"

        override fun perform(uiController: UiController, view: View) {
            val deadline = SystemClock.uptimeMillis() + timeoutMillis
            val current = IntArray(2)
            val previous = IntArray(2)
            view.getLocationOnScreen(previous)
            var stableSamples = 0
            while (SystemClock.uptimeMillis() < deadline) {
                uiController.loopMainThreadForAtLeast(STABILITY_POLL_INTERVAL)
                view.getLocationOnScreen(current)
                if (current.contentEquals(previous)) {
                    stableSamples++
                    if (stableSamples >= REQUIRED_STABLE_SAMPLES) return
                } else {
                    stableSamples = 0
                    current.copyInto(previous)
                }
            }
        }
    }

    /** This node's own text entries (does not descend into children). */
    fun SemanticsNode.texts(): List<String> =
        config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()

    /**
     * This node's text plus every descendant's. Needed because an unmerged node
     * carries only its OWN text, while a field's title sits several levels below
     * the tagged node.
     */
    fun SemanticsNode.subtreeTexts(): List<String> =
        texts() + children.flatMap { it.subtreeTexts() }

    fun getString(stringId: Int): String = getInstrumentation().targetContext.getString(stringId)

    inline fun <reified T : Activity> waitUntilActivityVisible() {
        val startTime = System.currentTimeMillis()
        while (!isVisible<T>()) {
            sleep(CONDITION_CHECK_INTERVAL)
            if (System.currentTimeMillis() - startTime >= ACTIVITY_LAUNCH_TIMEOUT) {
                throw AssertionError(
                    "Activity ${T::class.java.simpleName} " +
                            "not visible after $ACTIVITY_LAUNCH_TIMEOUT milliseconds"
                )
            }
        }
    }

    /**
     * Perform action of implicitly waiting for a certain view.
     * This differs from EspressoExtensions.searchFor in that,
     * upon failure to locate an element, it will fetch a new root view
     * in which to traverse searching for our @param match
     *
     * @param viewMatcher ViewMatcher used to find our view
     */
    fun waitForView(
        viewMatcher: Matcher<View>,
        waitMillis: Int = TIMEOUT.toInt(),
        waitMillisPerTry: Long = 100
    ): ViewInteraction {

        // Derive the max tries
        val maxTries = waitMillis / waitMillisPerTry.toInt()

        var tries = 0
        val defaultFailureHandler = DefaultFailureHandler(getInstrumentation().targetContext)
        val failureHandler = FailureHandler { error, matcher ->
            if (error is NoMatchingViewException) {
                throw error
            }
            defaultFailureHandler.handle(error, matcher)
        }

        for (i in 0..maxTries)
            try {
                // Track the amount of times we've tried
                tries++

                // Search the root for the view
                onView(isRoot())
                    .withFailureHandler(failureHandler)
                    .perform(searchFor(viewMatcher))

                // If we're here, we found our view. Now return it
                return onView(viewMatcher)

            } catch (e: Exception) {

                if (tries == maxTries) throw e
                // Retrying on idling timeouts blocks ~26s per attempt and leaves
                // IdlingResourceRegistry's internal callback registered, corrupting state
                // for subsequent tests. Fail fast so Espresso cleans up normally.
                if (e is IdlingResourceTimeoutException || e.cause is IdlingResourceTimeoutException) throw e
                sleep(waitMillisPerTry)
            }

        throw Exception("Error finding a view matching $viewMatcher")
    }

    /**
     * Perform action of waiting for a certain view within a single root view
     * @param matcher Generic Matcher used to find our view
     */
    fun searchFor(matcher: Matcher<View>): ViewAction {

        return object : ViewAction {

            override fun getConstraints(): Matcher<View> {
                return isRoot()
            }

            override fun getDescription(): String {
                return "searching for view $matcher in the root view"
            }

            override fun perform(uiController: UiController, view: View) {

                var tries = 0
                val childViews: Iterable<View> = TreeIterables.breadthFirstViewTraversal(view)

                // Look for the match in the tree of childviews
                childViews.forEach {
                    tries++
                    if (matcher.matches(it)) {
                        // found the view
                        return
                    }
                }

                throw NoMatchingViewException.Builder()
                    .withRootView(view)
                    .withViewMatcher(matcher)
                    .build()
            }
        }
    }

    /**
     * True once an instance of [T] is resumed. The task's top activity is not enough: the system
     * reports it as soon as the launch starts, while the previous screen is still the one shown.
     */
    inline fun <reified T : Activity> isVisible(): Boolean {
        var resumed = false
        getInstrumentation().runOnMainSync {
            resumed = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)
                .any { it is T }
        }
        return resumed
    }

    companion object {
        const val TIMEOUT = 5000L
        const val ACTIVITY_LAUNCH_TIMEOUT = 15000L
        const val CONDITION_CHECK_INTERVAL = 200L
        private const val STABILITY_POLL_INTERVAL = 50L
        private const val REQUIRED_STABLE_SAMPLES = 2
    }
}
