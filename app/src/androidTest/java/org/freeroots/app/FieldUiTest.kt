package org.freeroots.app

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.NoMatchingViewException
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.datastore.preferences.core.edit
import org.freeroots.app.ui.MainActivity
import org.freeroots.app.settings
import org.hamcrest.Matchers.allOf
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldUiTest {
    @Test fun launchesAndOpensPrimaryTabsAndPlantingForm() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        context.getSharedPreferences("route", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE).edit().putBoolean("seen", true).commit()
        kotlinx.coroutines.runBlocking {
            context.settings.edit { it[org.freeroots.app.ui.onlinePref] = false }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            shown(R.string.dashboard_intro)
            shown(R.string.add_tree).perform(click())
            waitFor { onView(withHint(R.string.name)).check(matches(isDisplayed())) }
            shown(R.string.back).perform(click())
            tab(R.string.trees).perform(click())
            shown(R.string.add_tree)
            tab(R.string.journal).perform(click())
            shown(R.string.quick_note)
            tab(R.string.more).perform(click())
            onView(allOf(withText(R.string.routes), isClickable())).perform(
                androidx.test.espresso.action.ViewActions.scrollTo(), click())
            shown(R.string.current_position)
            tab(R.string.map).perform(click())
            waitFor { onView(withText(R.string.map_group)).check(matches(isDisplayed())) }
            onView(withText(R.string.map_saved)).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click())
            shown(R.string.offline_regions)
            onView(withText(R.string.offline_regions)).perform(click())
            shown(R.string.import_map)
        }
    }

    @Test fun gettingStartedIsAvailableFromHelp() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        context.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE).edit().putBoolean("seen", true).commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            tab(R.string.more).perform(click())
            onView(allOf(withText(R.string.help), isClickable())).perform(
                androidx.test.espresso.action.ViewActions.scrollTo(), click())
            shown(R.string.getting_started).perform(click())
            shown(R.string.dashboard_subtitle)
            onView(withText(R.string.add_tree)).perform(androidx.test.espresso.action.ViewActions.scrollTo())
                .check(matches(isDisplayed()))
        }
    }

    private fun tab(label: Int) = onView(allOf(withText(label), isDescendantOfA(withId(R.id.navigation))))
        .check(matches(isDisplayed()))

    private fun shown(text: Int) = waitFor { onView(withText(text)).check(matches(isDisplayed())) }

    private inline fun <T> waitFor(assertion: () -> T): T {
        val end = SystemClock.elapsedRealtime() + 4_000
        while (true) {
            try {
                return assertion()
            } catch (error: NoMatchingViewException) {
                if (SystemClock.elapsedRealtime() >= end) throw error
                SystemClock.sleep(80)
            }
        }
    }
}
