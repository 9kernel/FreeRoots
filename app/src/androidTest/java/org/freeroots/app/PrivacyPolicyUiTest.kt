package org.freeroots.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.ViewMatchers.isClickable
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.freeroots.app.ui.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PrivacyPolicyUiTest {
    @Test fun opensPolicyInBrowserOnlyWhenExternalConnectionsAreAllowed() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val blocked = booleanPreferencesKey("network_disabled")
        val previous = runBlocking { context.settings.data.first()[blocked] }
        val opened = CountDownLatch(1)
        val url = AtomicReference<String>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_VIEW || intent.data?.host != "9kernel.github.io") return null
                url.set(intent.dataString)
                opened.countDown()
                return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            runBlocking { context.settings.edit { it[blocked] = true } }
            ActivityScenario.launch(MainActivity::class.java).use {
                onView(allOf(withText(R.string.more), isDescendantOfA(withId(R.id.navigation)))).perform(click())
                onView(allOf(withText(R.string.settings), isClickable())).perform(scrollTo(), click())
                onView(allOf(withText(R.string.privacy_policy), isClickable())).perform(scrollTo(), click())
                assertFalse(opened.await(1, TimeUnit.SECONDS))
                runBlocking { context.settings.edit { it[blocked] = false } }
                onView(allOf(withText(R.string.privacy_policy), isClickable())).perform(click())
                assertTrue(opened.await(5, TimeUnit.SECONDS))
                assertEquals("https://9kernel.github.io/FreeRoots/privacy.html", url.get())
            }
        } finally {
            instrumentation.removeMonitor(monitor)
            runBlocking { context.settings.edit { if (previous == null) it.remove(blocked) else it[blocked] = previous } }
        }
    }
}
