package com.juanvillota.eco.qa

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.llm.LlmManager
import java.io.File
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.AfterClass
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Text-only conversation suite for the local 1.2B model.
 *
 * Each parameter is a typed message, so no microphone is involved. The model is
 * loaded once for the class and each test checks that the answer is non-empty
 * and not one of the old canned replies. It is slow on the emulator (CPU-only),
 * so it is kept separate from the 15 UI/integration tests.
 */
@RunWith(Parameterized::class)
class ConversationTextTest(private val prompt: String) {

    @Test
    fun answersTheMessage() = runBlocking {
        val started = SystemClock.elapsedRealtime()
        val answer = withTimeoutOrNull(180_000) {
            manager.chat(prompt, maxTokens = 64)
        }?.trim().orEmpty()
        val elapsed = SystemClock.elapsedRealtime() - started
        Log.i(TAG, "CONVERSATION ${elapsed}ms")
        Log.i(TAG, "  USER: $prompt")
        Log.i(TAG, "  ECO : $answer")
        assertFalse("Respuesta vacía para: $prompt", answer.isBlank())
        assertFalse(
            "Respuesta enlatada para: $prompt -> $answer",
            answer.lowercase().let {
                it == "¿puedo ayudarte?" ||
                    it == "¿en qué puedo ayudarte?" ||
                    it.contains("cuentame con una idea")
            },
        )
        synchronized(seen) { seen += answer.lowercase() }
    }

    companion object {
        private const val TAG = "EcoQaConversation"
        private lateinit var manager: LlmManager
        private val seen = Collections.synchronizedSet(mutableSetOf<String>())

        @JvmStatic
        @BeforeClass
        fun loadModelOnce() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val model = File(context.filesDir, "models/LFM2.5-1.2B-Instruct-Q4_0.gguf")
            Assume.assumeTrue(
                "Modelo 1.2B no instalado en ${model.absolutePath} (${model.length()} bytes)",
                model.isFile && model.length() > 0L,
            )
            manager = LlmManager(context)
            val loaded = runBlocking { withTimeoutOrNull(120_000) { manager.loadModel(model.absolutePath) } }
            assertTrue("No se pudo cargar el modelo 1.2B", loaded == true)
            assertTrue("LlmManager no está listo", manager.ready)
            Log.i(TAG, "Modelo 1.2B cargado para la suite de conversación")
        }

        @JvmStatic
        @AfterClass
        fun unloadModel() {
            if (::manager.isInitialized) {
                manager.unload()
                val deadline = SystemClock.elapsedRealtime() + 30_000
                while (manager.ready && SystemClock.elapsedRealtime() < deadline) {
                    Thread.sleep(200)
                }
            }
            Log.i(TAG, "Conversación terminada: ${seen.size} respuestas únicas")
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun prompts(): List<Array<Any>> = PROMPTS.map { arrayOf(it) }

        val PROMPTS = listOf(
            "Explica en dos frases qué es la fotosíntesis.",
            "¿Cuál es la capital de Colombia y por qué es importante?",
            "Cuéntame algo interesante sobre la Luna.",
            "¿Por qué el cielo se ve azul durante el día?",
            "Dame un consejo práctico para ahorrar dinero este mes.",
            "Escribe una frase motivadora para empezar la mañana.",
            "¿Qué diferencia hay entre un río y un arroyo?",
            "Resume en una frase qué es internet.",
            "Explícame cómo funciona un semáforo de cuatro vías.",
            "Dime tres frutas colombianas y una característica de cada una.",
            "¿Qué es la energía solar y para qué se usa?",
            "Explícame como si tuviera diez años qué es un volcán.",
            "¿Qué hace un ingeniero electrónico en su trabajo?",
            "Cuéntame un dato curioso sobre los delfines.",
            "¿Cuánto es veinticinco por cuatro? Responde con el número.",
            "¿Qué significa la palabra biodiversidad?",
            "Dame una idea para organizar una mañana con poco tiempo.",
            "¿Por qué es importante dormir bien?",
            "Describe el café colombiano en una sola frase.",
            "¿Qué es la inteligencia artificial en palabras sencillas?",
            "Explícame la diferencia entre clima y tiempo.",
            "¿Qué puedo cocinar con arroz y huevo? Dame una receta corta.",
            "Escribe un saludo corto y cálido para un amigo.",
            "¿Qué es un agujero negro y por qué atrae materia?",
            "Dime algo útil que pueda hacer hoy para reciclar mejor.",
        )
    }
}
