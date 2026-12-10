package com.juanvillota.eco.qa

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.juanvillota.eco.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Launch smoke test for the low-vision "Ahora" screen and the hidden screen. */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun exposesTalkAnswerAndStatusControls() {
        compose.waitForTag("talk_button")
        compose.onNodeWithTag("talk_button").assertExists()
        compose.onNodeWithTag("answer_text").assertExists()
        compose.onNodeWithTag("status_text").assertExists()
        compose.onNodeWithTag("now_title").assertExists()
        compose.onNodeWithTag("settings_button").assertExists()
    }

    @Test
    fun settingsButtonOpensAdvancedAndBackClosesIt() {
        compose.waitForTag("settings_button")
        compose.onNodeWithTag("settings_button").performClick()
        compose.waitForTag("advanced_screen", timeoutMs = 20_000)
        Espresso.pressBack()
        compose.waitForTag("now_title", timeoutMs = 20_000)
    }

    @Test
    fun fiveTapsOnTitleOpenAdvancedAndBackClosesIt() {
        compose.waitForTag("now_title")
        compose.onNodeWithTag("now_title").performTouchInput {
            repeat(5) { click() }
        }
        compose.waitForTag("advanced_screen", timeoutMs = 20_000)
        Espresso.pressBack()
        compose.waitForTag("now_title", timeoutMs = 20_000)
    }
}
