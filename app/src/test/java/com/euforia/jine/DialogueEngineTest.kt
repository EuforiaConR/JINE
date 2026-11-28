package com.euforia.jine

import com.euforia.jine.data.model.AME_PACK_ID
import com.euforia.jine.data.model.PCHAN_PACK_ID
import com.euforia.jine.data.model.dialogue.DialogueAction
import com.euforia.jine.data.model.dialogue.DialogueAction.End
import com.euforia.jine.data.model.dialogue.DialogueAction.SendSticker
import com.euforia.jine.data.model.dialogue.DialogueAction.SendText
import com.euforia.jine.data.model.dialogue.DialogueAction.ShowChoices
import com.euforia.jine.data.model.dialogue.DialogueAction.Wait
import com.euforia.jine.data.model.dialogue.DialogueDefinition
import com.euforia.jine.data.model.dialogue.DialogueNode
import com.euforia.jine.data.model.dialogue.DialogueOption
import com.euforia.jine.domain.dialogue.DialogueEngine
import com.euforia.jine.domain.dialogue.DialogueExecutionException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DialogueEngineTest {
    @Test
    fun noChoicesAndZeroWaitsNeedNoImplicitDelays() = runTest {
        val emitted = mutableListOf<Pair<String, Long>>()
        DialogueEngine.execute(
            linear(SendText("first"), Wait(75), SendText("second"), Wait(0), SendText("third"), End),
            sendText = { emitted.add(it to testScheduler.currentTime) },
            sendSticker = { pack, id -> error("Unexpected sticker: $pack/$id") },
            awaitChoice = { error("This dialogue has no choices") }
        )
        assertEquals(listOf("first" to 0L, "second" to 75L, "third" to 75L), emitted)
    }

    @Test
    fun rejectsAnUnknownChoiceReturnedByTheHost() = runTest {
        val failure = runCatching {
            DialogueEngine.execute(
                singleChoice(),
                sendText = { error("Unexpected text") },
                sendSticker = { pack, id -> error("Unexpected sticker: $pack/$id") },
                awaitChoice = { "obsolete" }
            )
        }.exceptionOrNull()
        assertTrue(failure is DialogueExecutionException)
    }

    @Test
    fun publishesTextAndStickersInActionOrderWithOnlyExplicitDelays() = runTest {
        val definition = DialogueDefinition("mixed", "entry", mapOf(
            "entry" to DialogueNode(listOf(
                SendText("intro"), SendSticker("imajidorishiteru"), Wait(75), SendSticker("love", PCHAN_PACK_ID),
                ShowChoices(listOf(DialogueOption("yes", "yes.key", "yes"), DialogueOption("no", "no.key", "no")))
            )),
            "yes" to DialogueNode(listOf(SendSticker("zzz"), SendSticker("zzz"), SendText("yes"), End)),
            "no" to DialogueNode(listOf(SendSticker("kawaikunai"), End))
        ))
        val events = mutableListOf<Pair<String, Long>>()
        DialogueEngine.execute(
            definition,
            sendText = { events.add("text:$it" to testScheduler.currentTime) },
            sendSticker = { pack, id -> events.add("sticker:$pack/$id" to testScheduler.currentTime) },
            awaitChoice = { options ->
                assertEquals(listOf("yes", "no"), options.map { it.id })
                events.add("choice" to testScheduler.currentTime)
                delay(20)
                "yes"
            }
        )
        assertEquals(listOf(
            "text:intro" to 0L, "sticker:ame/imajidorishiteru" to 0L, "sticker:pchan/love" to 75L,
            "choice" to 75L, "sticker:ame/zzz" to 95L, "sticker:ame/zzz" to 95L, "text:yes" to 95L
        ), events)
    }

    @Test
    fun cancellingWaitOrPromptPreventsFutureActions() = runTest {
        val texts = mutableListOf<String>()
        val stickers = mutableListOf<Pair<String, String>>()
        val waiting = launch {
            DialogueEngine.execute(
                linear(SendText("before"), SendSticker("amechan"), Wait(900), SendSticker("love", PCHAN_PACK_ID), SendText("after"), End),
                sendText = { texts.add(it) },
                sendSticker = { pack, id -> stickers.add(pack to id) },
                awaitChoice = { error("Unexpected choice") }
            )
        }
        runCurrent()
        waiting.cancel()
        advanceTimeBy(1_000)
        assertEquals(listOf("before"), texts)
        assertEquals(listOf(AME_PACK_ID to "amechan"), stickers)

        val answer = CompletableDeferred<String>()
        val prompting = launch {
            DialogueEngine.execute(
                singleChoice(SendSticker("late", PCHAN_PACK_ID), SendText("end"), End),
                sendText = { texts.add(it) },
                sendSticker = { pack, id -> stickers.add(pack to id) },
                awaitChoice = { answer.await() }
            )
        }
        runCurrent()
        prompting.cancel()
        answer.complete("go")
        runCurrent()
        assertEquals(listOf("before"), texts)
        assertEquals(listOf(AME_PACK_ID to "amechan"), stickers)
    }

    @Test
    fun checksCancellationEvenBetweenImmediateEffects() = runTest {
        val texts = mutableListOf<String>()
        launch {
            val context = currentCoroutineContext()
            DialogueEngine.execute(
                linear(SendText("before"), Wait(0), SendSticker("love", PCHAN_PACK_ID), SendText("after"), End),
                sendText = {
                    texts.add(it)
                    context.cancel()
                },
                sendSticker = { pack, id -> error("Unexpected sticker: $pack/$id") },
                awaitChoice = { error("Unexpected choice") }
            )
        }
        runCurrent()
        assertEquals(listOf("before"), texts)
    }

    private fun linear(vararg actions: DialogueAction) =
        DialogueDefinition("linear", "entry", mapOf("entry" to DialogueNode(actions.toList())))

    private fun singleChoice(vararg ending: DialogueAction = arrayOf(SendText("end"), End)) = DialogueDefinition(
        "single-choice", "entry",
        mapOf(
            "entry" to DialogueNode(listOf(ShowChoices(listOf(DialogueOption("go", "go.key", "end"))))),
            "end" to DialogueNode(ending.toList())
        )
    )
}
