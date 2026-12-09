package com.juanvillota.eco.qa

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.juanvillota.eco.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Clicks the packaged samples through the UI and checks the spoken answers. */
@RunWith(AndroidJUnit4::class)
class VisionUiTest {

    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun sampleTwoHundredThousandIsAnnounced() {
        compose.waitForTag("sample_20000")
        compose.onNodeWithTag("sample_20000").performScrollTo().performClick()
        compose.waitForTaggedText(
            "answer_text",
            "veinte mil pesos",
            timeoutMs = 60_000,
        )
    }

    @Test
    fun twoBanknoteSampleIsAnnouncedWithBothDenominations() {
        compose.waitForTag("sample_two")
        compose.onNodeWithTag("sample_two").performScrollTo().performClick()
        compose.waitForTaggedText(
            "answer_text",
            "Veo 2 billetes",
            "cien mil pesos",
            "cinco mil pesos",
            timeoutMs = 60_000,
        )
    }
}
