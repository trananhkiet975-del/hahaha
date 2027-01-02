package com.example

import com.example.autoplay.AutoPlayConfig
import com.example.autoplay.ComboActionType
import com.example.autoplay.DetectedBall
import com.example.autoplay.DetectedGoal
import com.example.autoplay.DetectedGoalkeeper
import com.example.autoplay.DetectedOpponent
import com.example.autoplay.FieldEntityVisionDetector
import com.example.autoplay.FieldTacticalPlanner
import com.example.autoplay.LifeProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossDecisionTest {

    private val goal = DetectedGoal(
        leftX = 0.24f, rightX = 0.76f, topY = 0.14f, bottomY = 0.25f, confidence = 0.94f, detected = true,
    )

    private fun wideWingEntities(): com.example.autoplay.FieldEntities {
        val gk = DetectedGoalkeeper(x = 0.46f, y = 0.22f, radius = 0.032f, confidence = 0.9f, detected = true)
        val ball = DetectedBall(x = 0.88f, y = 0.44f, radius = 0.024f, confidence = 0.9f, detected = true)
        val opponents = listOf(
            DetectedOpponent(x = 0.30f, y = 0.36f, radius = 0.03f, confidence = 0.8f),
            DetectedOpponent(x = 0.62f, y = 0.38f, radius = 0.03f, confidence = 0.8f),
        )
        return FieldEntityVisionDetector.buildFieldEntities(goal, gk, ball, opponents)
    }

    @Test
    fun wideWingOnPassRingChoosesCrossToFarPost() {
        val plan = FieldTacticalPlanner.planFromEntities(
            entities = wideWingEntities(),
            profile = LifeProfile(),
            config = AutoPlayConfig(),
            isYellowDribbleSignal = true,
        )
        assertEquals(ComboActionType.CROSS_INTO_BOX, plan.action)
        assertTrue(plan.shouldPassInstead)
        assertTrue("Tạt phải nhắm cột xa bên phải: ${plan.targetX}", plan.targetX > goal.centerX)
        assertTrue("Bóng ở cánh phải nên phải vuốt chếch sang trái về cột xa: ${plan.aimOffsetRefX}", plan.aimOffsetRefX < 0)
        assertTrue("Lực tạt phải đủ mạnh: ${plan.powerPercent}", plan.powerPercent in 66..92)
        assertTrue("Phải kéo đủ dài để bóng bay xa: ${plan.pullDownRefY}", plan.pullDownRefY > 95f)
        assertTrue(plan.cornerLabelVi.contains("phải"))
    }

    @Test
    fun centralPositionStillShootsInsteadOfCrossing() {
        val gk = DetectedGoalkeeper(x = 0.50f, y = 0.22f, radius = 0.032f, confidence = 0.9f, detected = true)
        val ball = DetectedBall(x = 0.50f, y = 0.62f, radius = 0.024f, confidence = 0.9f, detected = true)
        val entities = FieldEntityVisionDetector.buildFieldEntities(goal, gk, ball, emptyList())
        val config = AutoPlayConfig().copy(
            requireCertainGoalToShoot = false,
            balancePassShootEnabled = false,
            autoDribbleLongShotCombo = false,
        )
        val plan = FieldTacticalPlanner.planFromEntities(entities, LifeProfile(), config, isYellowDribbleSignal = false)
        assertNotEquals(ComboActionType.CROSS_INTO_BOX, plan.action)
        assertFalse(plan.shouldPassInstead)
        assertTrue(
            plan.action == ComboActionType.UNIFIED_GUARANTEED_SHOT || plan.action == ComboActionType.UNIFIED_LONG_SHOT,
        )
    }

    @Test
    fun closelyPressedWingerDoesNotCross() {
        val gk = DetectedGoalkeeper(x = 0.46f, y = 0.22f, radius = 0.032f, confidence = 0.9f, detected = true)
        val ball = DetectedBall(x = 0.88f, y = 0.44f, radius = 0.024f, confidence = 0.9f, detected = true)
        val opponents = listOf(
            DetectedOpponent(x = 0.80f, y = 0.46f, radius = 0.03f, confidence = 0.9f),
        )
        val entities = FieldEntityVisionDetector.buildFieldEntities(goal, gk, ball, opponents)
        val plan = FieldTacticalPlanner.planFromEntities(entities, LifeProfile(), AutoPlayConfig(), isYellowDribbleSignal = true)
        assertNotEquals(ComboActionType.CROSS_INTO_BOX, plan.action)
    }

    @Test
    fun allInOneStateReflectsCrossToggle() {
        assertTrue(AutoPlayConfig().isAllInOneEnabled)
        assertFalse(AutoPlayConfig(autoCrossFromWide = false).isAllInOneEnabled)
    }

    @Test
    fun crossCanBeDisabledByConfig() {
        val plan = FieldTacticalPlanner.planFromEntities(
            entities = wideWingEntities(),
            profile = LifeProfile(),
            config = AutoPlayConfig().copy(autoCrossFromWide = false),
            isYellowDribbleSignal = true,
        )
        assertNotEquals(ComboActionType.CROSS_INTO_BOX, plan.action)
    }
}
