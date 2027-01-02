package com.example

import com.example.autoplay.AutonomousDecisionBrain
import com.example.autoplay.LifeProfile
import com.example.autoplay.OptionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationshipInterviewTest {

    @Test
    fun inferProfileUpdatesReadsRelationshipValues() {
        val texts = listOf(
            "Coach Trust: 41%",
            "Teammate Bond: 55%",
            "Media Rating: 37%",
            "Agent Bond: 62%",
            "Fan Love: 58%",
        )
        val updated = AutonomousDecisionBrain.inferProfileUpdates(texts, LifeProfile())
        assertEquals(41, updated.coachTrust)
        assertEquals(55, updated.teammateBond)
        assertEquals(37, updated.mediaRating)
        assertEquals(62, updated.agentBond)
        assertEquals(58, updated.fanLove)
        assertEquals("Truyền thông" to 37, updated.weakestRelationship())
    }

    @Test
    fun inferProfileUpdatesReadsVietnameseRelationshipLabels() {
        val texts = listOf("HLV: 47%", "Đồng đội: 66%", "Truyền thông: 39%", "Người đại diện: 54%", "Người hâm mộ: 71%")
        val updated = AutonomousDecisionBrain.inferProfileUpdates(texts, LifeProfile())
        assertEquals(47, updated.coachTrust)
        assertEquals(66, updated.teammateBond)
        assertEquals(39, updated.mediaRating)
        assertEquals(54, updated.agentBond)
        assertEquals(71, updated.fanLove)
    }

    @Test
    fun inferProfileUpdatesIgnoresUnrelatedNumbers() {
        val base = LifeProfile()
        val texts = listOf("HLV 4-4-2", "Truyền thông đưa tin 3-0", "Coach praised the 2 goals")
        val updated = AutonomousDecisionBrain.inferProfileUpdates(texts, base)
        assertEquals(base.coachTrust, updated.coachTrust)
        assertEquals(base.mediaRating, updated.mediaRating)
        assertEquals(base.teammateBond, updated.teammateBond)
    }

    @Test
    fun pressConferenceLiftsWeakestRelationship() {
        val profile = LifeProfile(coachTrust = 88, teammateBond = 90, mediaRating = 30, agentBond = 85, fanLove = 86)
        val options = listOf(
            "Praise the team spirit after the win",
            "Stay humble and respect the media",
        )
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = options,
            profile = profile,
            allowLuxurySpend = false,
            screenContext = "Post-match press conference with the reporter",
        )
        val chosen = analysis.botDecision
        assertNotNull(chosen)
        assertEquals("Stay humble and respect the media", chosen!!.chosenLabel)
        assertEquals(OptionCategory.RELATIONSHIP_INTERVIEW, chosen.category)
        assertTrue(chosen.reasonVi.contains("Truyền thông"))
    }

    @Test
    fun pressConferenceBlocksToxicAnswer() {
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = listOf(
                "Blame the referee for the defeat",
                "Thank the fans and stay humble",
                "Buy now to unlock premium answers",
            ),
            profile = LifeProfile(mediaRating = 45),
            allowLuxurySpend = false,
            screenContext = "Interview: the journalist asks what do you think about the match",
        )
        val chosen = analysis.botDecision!!
        assertEquals("Thank the fans and stay humble", chosen.chosenLabel)
        val toxic = analysis.items.first { it.label.startsWith("Blame") }
        assertTrue(toxic.netScore < 0)
        val unsafe = analysis.items.first { it.label.startsWith("Buy now") }
        assertTrue(unsafe.isBlockedUnsafe)
    }

    @Test
    fun sponsorOptionLiftsLowAgentBond() {
        val profile = LifeProfile(coachTrust = 85, teammateBond = 86, mediaRating = 84, agentBond = 38, fanLove = 85)
        val options = listOf(
            "Keep working hard in training",
            "Announce a new sponsorship deal with your agent",
        )
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = options,
            profile = profile,
            allowLuxurySpend = false,
            screenContext = "Media day: the agent waits for your answer",
        )
        val chosen = analysis.botDecision!!
        assertEquals("Announce a new sponsorship deal with your agent", chosen.chosenLabel)
        assertTrue(chosen.reasonVi.contains("Người đại diện"))
    }

    @Test
    fun balancePrefersLiftingLowCoachTrustOverMaxedTeamBond() {
        val profile = LifeProfile(coachTrust = 50, teammateBond = 95, mediaRating = 80, agentBond = 80, fanLove = 80)
        val options = listOf(
            "Praise the team after the win",
            "Trust the coach and his plan",
        )
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = options,
            profile = profile,
            allowLuxurySpend = false,
            screenContext = "Press conference after the match",
        )
        assertEquals("Trust the coach and his plan", analysis.botDecision!!.chosenLabel)
    }
}
