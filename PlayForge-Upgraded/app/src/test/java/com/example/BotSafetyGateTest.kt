package com.example

import com.example.autoplay.BotSafetyGate
import com.example.autoplay.BotSafetyGate.UnknownAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotSafetyGateTest {
    private val game = "com.some.footballgame"

    private fun lockedGate() = BotSafetyGate().apply {
        onRecognizedFrame(game)
        onRecognizedFrame(game)
    }

    @Test
    fun locksOnlyAfterTwoRecognizedFrames() {
        val gate = BotSafetyGate()
        assertFalse(gate.onRecognizedFrame(game))
        assertNull(gate.lockedPackage)
        assertTrue(gate.onRecognizedFrame(game))
        assertEquals(game, gate.lockedPackage)
    }

    @Test
    fun unknownFrameBreaksLockCandidate() {
        val gate = BotSafetyGate()
        gate.onRecognizedFrame(game)
        gate.onUnknownFrame()
        assertFalse(gate.onRecognizedFrame(game))
    }

    @Test
    fun neverTapsBlindBeforeGameIsLocked() {
        val gate = BotSafetyGate()
        repeat(50) { assertEquals(UnknownAction.WAIT, gate.onUnknownFrame()) }
    }

    @Test
    fun neverLocksSystemOrStoreApps() {
        val gate = BotSafetyGate()
        repeat(5) { assertFalse(gate.onRecognizedFrame("com.android.vending")) }
        assertFalse(gate.lockWithoutVision("com.android.settings"))
        assertNull(gate.lockedPackage)
    }

    @Test
    fun rejectsOtherAppsAfterLock() {
        assertFalse(lockedGate().onRecognizedFrame("com.facebook.katana"))
    }

    @Test
    fun blindTapsAreDelayedThenCapped() {
        val gate = lockedGate()
        val actions = List(27) { gate.onUnknownFrame() }
        assertEquals(8, actions.count { it == UnknownAction.BLIND_TAP })
        assertEquals(UnknownAction.STOP, actions.last())
        assertEquals(UnknownAction.WAIT, actions.first())
    }

    @Test
    fun progressResetsBlindTapBudget() {
        val gate = lockedGate()
        repeat(24) { gate.onUnknownFrame() }
        gate.onProgress()
        val actions = List(3) { gate.onUnknownFrame() }
        assertEquals(UnknownAction.BLIND_TAP, actions.last())
    }

    @Test
    fun detectsRealMoneyPromptsButNotInGameCurrency() {
        assertTrue(BotSafetyGate.looksLikeRealMoneyPrompt(listOf("Google Play", "Xác nhận")))
        assertTrue(BotSafetyGate.looksLikeRealMoneyPrompt(listOf("Gói VIP 49.000 ₫")))
        assertFalse(BotSafetyGate.looksLikeRealMoneyPrompt(listOf("Salary €20,000", "Continue")))
    }
}
