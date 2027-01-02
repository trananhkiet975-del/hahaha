package com.example

import com.example.autoplay.AutonomousDecisionBrain
import com.example.football.FootballPosition
import com.example.autoplay.LifeProfile
import com.example.autoplay.OptionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortugueseSupportTest {

    @Test
    fun inferProfileUpdatesReadsPortugueseRelationshipLabels() {
        val texts = listOf(
            "Confiança do técnico: 44%",
            "Entrosamento: 58%",
            "Relação com a mídia: 35%",
            "Empresário: 61%",
            "Amor dos fãs: 72%",
        )
        val updated = AutonomousDecisionBrain.inferProfileUpdates(texts, LifeProfile())
        assertEquals(44, updated.coachTrust)
        assertEquals(58, updated.teammateBond)
        assertEquals(35, updated.mediaRating)
        assertEquals(61, updated.agentBond)
        assertEquals(72, updated.fanLove)
        assertEquals("Truyền thông" to 35, updated.weakestRelationship())
    }

    @Test
    fun portuguesePressConferenceBlocksBlameAndPicksPositiveAnswer() {
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = listOf(
                "Culpar o árbitro pela derrota",
                "Agradecer aos torcedores e elogiar os companheiros",
            ),
            profile = LifeProfile(mediaRating = 40),
            allowLuxurySpend = false,
            screenContext = "Coletiva de imprensa após o jogo: o repórter pergunta sobre a partida",
        )
        val chosen = analysis.botDecision!!
        assertEquals("Agradecer aos torcedores e elogiar os companheiros", chosen.chosenLabel)
        assertEquals(OptionCategory.RELATIONSHIP_INTERVIEW, chosen.category)
        val toxic = analysis.items.first { it.label.startsWith("Culpar") }
        assertTrue(toxic.netScore < 0)
    }

    @Test
    fun portugueseNoCommentIsSafeFallbackOverToxicOption() {
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = listOf(
                "Sem comentários sobre a arbitragem",
                "Reclamar da tática ruim e culpar o técnico",
            ),
            profile = LifeProfile(),
            allowLuxurySpend = false,
            screenContext = "Entrevista pós-jogo com o jornalista",
        )
        val chosen = analysis.botDecision!!
        assertEquals("Sem comentários sobre a arbitragem", chosen.chosenLabel)
        assertEquals(OptionCategory.CONTINUE_NEUTRAL, chosen.category)
    }

    @Test
    fun licensedClubAliasMatchesTargetRealMadrid() {
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = listOf(
                "Proposta do Barcelona Azulgrana",
                "Proposta do Madrid Blanco",
            ),
            profile = LifeProfile(),
            allowLuxurySpend = false,
            trophyHunterMode = true,
            targetClubName = "Real Madrid",
            prioritizeTop1Club = true,
        )
        val chosen = analysis.botDecision!!
        assertEquals("Proposta do Madrid Blanco", chosen.chosenLabel)
        assertEquals(OptionCategory.TRANSFER_CONTRACT, chosen.category)
    }

    @Test
    fun portugueseTrainingDrillBeatsNightOutOption() {
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = listOf(
                "Dormir tarde na balada com os amigos",
                "Treino de velocidade e controle de bola",
            ),
            profile = LifeProfile(position = FootballPosition.WINGER),
            allowLuxurySpend = false,
            healthyLifestyleOnly = true,
        )
        val chosen = analysis.botDecision!!
        assertEquals("Treino de velocidade e controle de bola", chosen.chosenLabel)
        assertEquals(OptionCategory.TRAINING, chosen.category)
        val party = analysis.items.first { it.label.startsWith("Dormir") }
        assertTrue(party.isBlockedUnsafe)
    }
}
