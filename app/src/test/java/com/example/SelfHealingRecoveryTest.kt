package com.example

import com.example.autoplay.SelfHealingRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfHealingRecoveryTest {

    private var fakeNow = 1_000_000L
    private fun recovery() = SelfHealingRecovery(clock = { fakeNow })

    @Test
    fun unknownScreen_waitsThenFallsBackThenStops() {
        val r = recovery()
        val first = r.nextDecision("screen-a")
        assertEquals(SelfHealingRecovery.Step.TRANSITION_FALLBACK, first.step)
        assertEquals(1, first.attempt)

        val second = r.nextDecision("screen-a")
        assertEquals(SelfHealingRecovery.Step.WAIT_AND_RESCAN, second.step)
        assertEquals(2, second.attempt)
        assertTrue(second.waitMs > 0L)

        val third = r.nextDecision("screen-a")
        assertEquals(SelfHealingRecovery.Step.TRANSITION_FALLBACK, third.step)
        assertEquals(3, third.attempt)

        val fourth = r.nextDecision("screen-a")
        assertEquals(SelfHealingRecovery.Step.STOP, fourth.step)
    }

    @Test
    fun newScreen_resetsAttempts() {
        val r = recovery()
        r.nextDecision("screen-a")
        r.nextDecision("screen-a")
        val other = r.nextDecision("screen-b")
        assertEquals(1, other.attempt)
        assertEquals(SelfHealingRecovery.Step.TRANSITION_FALLBACK, other.step)
    }

    @Test
    fun onRecognized_resetsAttempts() {
        val r = recovery()
        r.nextDecision("screen-a")
        r.nextDecision("screen-a")
        r.onRecognized()
        val again = r.nextDecision("screen-a")
        assertEquals(1, again.attempt)
    }

    @Test
    fun learnedCommand_isUsedFirst() {
        val r = recovery()
        assertTrue(r.learn("screen-a", "Chuyển cảnh", 360f, 1120f, 360f, 950f))
        val d = r.nextDecision("screen-a")
        assertEquals(SelfHealingRecovery.Step.LEARNED_COMMAND, d.step)
        val cmd = r.recall("screen-a")
        assertNotNull(cmd)
        assertEquals(360f, cmd!!.firstRefX, 0.01f)
        assertEquals(950f, cmd.secondRefY, 0.01f)
    }

    @Test
    fun learnedCommand_countsRepeatsAndExpires() {
        val r = recovery()
        r.learn("screen-a", "Chuyển cảnh", 360f, 1120f, 360f, 950f)
        r.learn("screen-a", "Chuyển cảnh", 360f, 1120f, 360f, 950f)
        assertEquals(2, r.recall("screen-a")!!.successCount)
        assertEquals(1, r.learnedCount())

        fakeNow += 15L * 24 * 60 * 60 * 1000L
        assertNull(r.recall("screen-a"))
        assertEquals(0, r.learnedCount())
    }

    @Test
    fun learnedBook_capsAtTwentyEntries() {
        val r = recovery()
        for (i in 1..25) {
            fakeNow += 1000L
            r.learn("screen-$i", "Chuyển cảnh", 360f, 1120f, 360f, 950f)
        }
        assertEquals(20, r.learnedCount())
        assertNull(r.recall("screen-1"))
        assertNotNull(r.recall("screen-25"))
    }

    @Test
    fun encodeLoad_roundTrip() {
        val source = recovery()
        source.learn("screen-a", "Chuyển cảnh", 360f, 1120f, 360f, 950f)
        source.learn("screen-b", "Nhãn có | ký tự lạ", 100f, 200f, 300f, 400f)
        val raw = source.encode()

        val restored = SelfHealingRecovery(clock = { fakeNow })
        restored.load(raw)
        assertEquals(2, restored.learnedCount())
        assertEquals(1120f, restored.recall("screen-a")!!.firstRefY, 0.01f)
        assertEquals(400f, restored.recall("screen-b")!!.secondRefY, 0.01f)
    }

    @Test
    fun screenKey_ignoresVolatileNumbersAndSpaces() {
        val a = SelfHealingRecovery.screenKey(listOf("Full Time", "Real Madrid  2 - 1 Barcelona", "68'"))
        val b = SelfHealingRecovery.screenKey(listOf("full time", "real madrid 3 - 0 barcelona", "90'"))
        assertEquals(a, b)
        assertTrue(a.startsWith("full time~real madrid # - # barcelona"))
        assertEquals("blank", SelfHealingRecovery.screenKey(listOf("  ", "")))
    }
}
