package com.luma.core.ui.ads

import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RewardGateTest {
    @Test
    fun duplicateTapsAndCallbacksCannotReplaceOrRepeatTheAction() = runBlocking {
        val gate = RewardGate<String>(this)
        var views = 0
        val ads = RewardedAds { views++; AdResult.EARNED }
        gate.request("original")
        gate.confirm(ads)
        gate.confirm(ads)
        gate.request("replacement")
        yield()
        val actions = mutableListOf<String>()
        repeat(2) {
            gate.applyReward { item, complete ->
                actions += item
                complete(true)
                complete(false)
            }
        }
        assertEquals(1, views)
        assertEquals(listOf("original"), actions)
        assertNull(gate.target)
    }

    @Test
    fun cancelledLoadCannotGrantTheNextRequest() = runBlocking {
        val gate = RewardGate<Long>(this)
        lateinit var callback: Continuation<AdResult>
        gate.request(1L)
        gate.confirm { suspendCoroutine { callback = it } }
        yield()
        gate.dismiss()
        gate.request(2L)
        callback.resume(AdResult.EARNED)
        yield()
        assertEquals(RewardGate.Phase.CONFIRM, gate.phase)
        gate.applyReward { _, _ -> error("Stale reward") }
    }

    @Test
    fun noFillAndSkipDoNotGrantAndFailedExportCanRetryWithoutAnAd() = runBlocking {
        val gate = RewardGate<Long>(this)
        gate.request(7L)
        for (result in listOf(AdResult.UNAVAILABLE, AdResult.SKIPPED)) {
            gate.confirm { result }
            yield()
            gate.applyReward { _, _ -> error("Unearned reward") }
        }
        gate.confirm { AdResult.EARNED }
        yield()
        gate.applyReward { _, done -> done(false) }
        assertEquals(RewardGate.Phase.RETRY_ACTION, gate.phase)
        gate.confirm { error("Unexpected second ad") }
        gate.applyReward { _, done -> done(true) }
        assertNull(gate.target)
    }
}
