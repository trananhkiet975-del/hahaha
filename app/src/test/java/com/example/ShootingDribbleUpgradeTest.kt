package com.example

import com.example.autoplay.AutoPlayConfig
import com.example.autoplay.ComboActionType
import com.example.autoplay.DetectedBall
import com.example.autoplay.DetectedGoal
import com.example.autoplay.DetectedGoalkeeper
import com.example.autoplay.FieldEntityVisionDetector
import com.example.autoplay.FieldTacticalPlanner
import com.example.autoplay.LifeProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Khoá hành vi nâng cấp từ video gameplay:
 * - "CHẠM BÓNG ĐỂ DỨT ĐIỂM" (cờ tapBallToFinish)
 * - "KÉO ĐỂ DI CHUYỂN" (cờ dribbleForwardSteer): vòng vàng xa khung thành -> kéo chếch lên tiến bóng
 */
class ShootingDribbleUpgradeTest {

    private val goal = DetectedGoal(
        leftX = 0.24f, rightX = 0.76f, topY = 0.14f, bottomY = 0.25f, confidence = 0.94f, detected = true,
    )

    private fun farCentralEntities(): com.example.autoplay.FieldEntities {
        val gk = DetectedGoalkeeper(x = 0.50f, y = 0.22f, radius = 0.032f, confidence = 0.9f, detected = true)
        val ball = DetectedBall(x = 0.50f, y = 0.82f, radius = 0.024f, confidence = 0.9f, detected = true)
        return FieldEntityVisionDetector.buildFieldEntities(goal, gk, ball, emptyList())
    }

    @Test
    fun yellowRingFarFromGoalDribblesForwardUpward() {
        val plan = FieldTacticalPlanner.planFromEntities(
            entities = farCentralEntities(),
            profile = LifeProfile(),
            config = AutoPlayConfig(),
            isYellowDribbleSignal = true,
        )
        assertTrue("Khoảng cách phải đủ xa (>=22m): ${plan.distanceMeters}", plan.distanceMeters >= 22)
        assertTrue("Phải rê tiến thay vì chuyền: ${plan.action}", plan.shouldDribbleFirst)
        assertFalse("Không được là đường chuyền: ${plan.action}", plan.shouldPassInstead)
        assertTrue(
            "Rê tiến kéo chếch lên (pullDownRefY âm): ${plan.pullDownRefY}",
            plan.pullDownRefY < 0f,
        )
        assertTrue(
            plan.action == ComboActionType.DRIBBLE_EVADE_LEFT || plan.action == ComboActionType.DRIBBLE_EVADE_RIGHT,
        )
        assertTrue(plan.reasonVi.contains("tiến"))
    }

    @Test
    fun turningOffForwardDribbleNeverPullsUpward() {
        val plan = FieldTacticalPlanner.planFromEntities(
            entities = farCentralEntities(),
            profile = LifeProfile(),
            config = AutoPlayConfig().copy(dribbleForwardSteer = false),
            isYellowDribbleSignal = true,
        )
        assertFalse(
            "Tắt rê tiến thì không được vừa rê vừa kéo lên: ${plan.pullDownRefY}",
            plan.shouldDribbleFirst && !plan.shouldPassInstead && plan.pullDownRefY < 0f,
        )
    }

    @Test
    fun allInOneTracksShootingAndDribbleToggles() {
        assertTrue(AutoPlayConfig().isAllInOneEnabled)
        assertFalse(AutoPlayConfig(tapBallToFinish = false).isAllInOneEnabled)
        assertFalse(AutoPlayConfig(dribbleForwardSteer = false).isAllInOneEnabled)
    }
}
