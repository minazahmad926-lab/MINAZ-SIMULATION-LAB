package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeActivityRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun ensureCleanAuthState() {
        val ctx = composeActivityRule.activity.applicationContext
        if (FirebaseApp.getApps(ctx).isEmpty()) {
            FirebaseApp.initializeApp(ctx)
        }
        FirebaseAuth.getInstance().signOut()
    }

    @Test
    fun mainActivity_launchesIntoMinazAuthScreen_notHelloAndroid() {
        composeActivityRule.waitForIdle()

        composeActivityRule.onAllNodesWithText("Hello Android", substring = true, ignoreCase = true)
            .assertCountEquals(0)

        composeActivityRule.onNodeWithText("OWNER SECURITY BOUNDARY")
            .performScrollTo()
            .assertIsDisplayed()

        composeActivityRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
    }
}
