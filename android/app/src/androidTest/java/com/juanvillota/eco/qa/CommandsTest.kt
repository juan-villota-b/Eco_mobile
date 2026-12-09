package com.juanvillota.eco.qa

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.juanvillota.eco.MainActivity
import com.juanvillota.eco.core.ReminderStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drives the text command box end to end. Every assertion below is computed by
 * the deterministic core: no LLM is required for these four commands.
 */
@RunWith(AndroidJUnit4::class)
class CommandsTest {

    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sendCommand(command: String) {
        compose.waitForTag("composer_toggle")
        compose.onNodeWithTag("composer_toggle").performClick()
        compose.waitForTag("command_input")
        compose.onNodeWithTag("command_input").performScrollTo().performClick()
        compose.onNodeWithTag("command_input").performTextInput(command)
        compose.onNodeWithTag("send_button").performScrollTo().performClick()
    }

    @Test
    fun answersTodayDate() {
        sendCommand("¿Qué día es hoy?")
        compose.waitForTaggedText("answer_text", "Hoy es", timeoutMs = 30_000)
    }

    @Test
    fun sumsFiftyThousandPlusTwentyThousand() {
        sendCommand("cuanto es 50 mil mas 20 mil")
        compose.waitForTaggedText("answer_text", "setenta mil pesos", timeoutMs = 30_000)
    }

    @Test
    fun computesChangeFromFiftyThousand() {
        sendCommand("pague con 50 y vale 32")
        compose.waitForTaggedText("answer_text", "dieciocho mil pesos", timeoutMs = 30_000)
    }

    @Test
    fun createsAndCancelsReminder() {
        val before = ReminderStore(context).pending().map { it.id }.toSet()
        sendCommand("recuerdame en 10 minutos tomar agua")
        compose.waitForTaggedText("answer_text", "tomar agua", timeoutMs = 30_000)

        val created = ReminderStore(context).pending().filter { "tomar agua" in it.text }
        assertTrue("ReminderStore no guardó el recordatorio: ${created.map { it.text }}", created.isNotEmpty())
        val reminderId = created.last().id
        assertTrue("El recordatorio ya existía antes: $reminderId", reminderId !in before)

        sendCommand("cancela el recordatorio de tomar agua")
        compose.waitForTaggedText("answer_text", "Cancelé", timeoutMs = 30_000)
        val remaining = ReminderStore(context).pending()
        assertTrue(
            "El recordatorio $reminderId sigue pendiente: ${remaining.map { "${it.id}:${it.text}" }}",
            remaining.none { it.id == reminderId },
        )
    }
}
