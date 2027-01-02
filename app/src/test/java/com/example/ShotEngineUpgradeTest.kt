package com.example

import com.example.autoplay.AutoPlayConfig
import com.example.autoplay.ComboActionType
import com.example.autoplay.FieldEntityPresets
import com.example.autoplay.FieldTacticalPlanner
import com.example.autoplay.LifeProfile
import com.example.football.ShotOutcomeType
import com.example.football.ShotParams3D
import com.example.football.ShotPhysics3D
import com.example.football.ShotStyle3D
import com.example.autoplay.VisionDemoScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotEngineUpgradeTest {

    @Test
    fun shotStylesHaveStrongerDefaultPower() {
        assertTrue(ShotStyle3D.FINESSE.defaultPower >= 86)
        assertTrue(ShotStyle3D.TRIVELA.defaultPower >= 90)
        assertTrue(ShotStyle3D.KNUCKLE.defaultPower >= 95)
        assertTrue(ShotStyle3D.POWER_TOP_BINS.defaultPower >= 98)
        assertTrue(ShotStyle3D.PANENKA_CHIP.defaultPower >= 54)
    }

    @Test
    fun fullPowerShotIsFasterThanHalfPowerShot() {
        val base = ShotParams3D(distanceM = 18f, powerPercent = 100)
        val strong = ShotPhysics3D.simulate(base)
        val weaker = ShotPhysics3D.simulate(base.copy(powerPercent = 50))
        assertTrue("Cú sút 100% phải đạt >= 130 km/h", strong.speedKmh >= 130)
        assertTrue("Cú sút 100% phải nhanh hơn 50%", strong.speedKmh > weaker.speedKmh + 30)
    }

    @Test
    fun deadliestShotIsCachedValidAndScoresFromRealisticDistances() {
        val setups = listOf(
            Triple(9f, 0.2f, false),
            Triple(13f, -0.4f, false),
            Triple(18f, 0.4f, true),
            Triple(24f, -0.6f, true),
            Triple(31f, 0.1f, true),
        )
        for ((distance, keeperX, hasWall) in setups) {
            val first = ShotPhysics3D.solveDeadliestShot(distance, keeperX, 0.3f, hasWall)
            val second = ShotPhysics3D.solveDeadliestShot(distance, keeperX, 0.3f, hasWall)
            assertEquals("Kết quả phải được cache giống hệt nhau", first, second)
            val (params, result) = first
            assertTrue(params.distanceM in 7f..36f)
            assertTrue(params.powerPercent in 45..100)
            assertTrue(params.lateralAngleDeg in -24f..24f)
            assertTrue(params.elevationDeg in 4f..40f)
            assertTrue(
                "Cự ly ${distance}m phải tìm được cú sút vào lưới, thực tế: ${result.outcome}",
                result.outcome == ShotOutcomeType.GOAL || result.outcome == ShotOutcomeType.TOP_BINS_GOLAZO,
            )
        }
    }

    @Test
    fun certaintyReportRespectsGuaranteeAndLaneBlockCap() {
        val params = ShotPhysics3D.solveDeadliestShot(13f, 0.5f, 0.3f, false).first
        val open = ShotPhysics3D.evaluateGoalCertainty(params, laneBlocked = false)
        assertTrue(open.certaintyPercent in 0..100)
        assertTrue(open.totalChecks == 9)
        if (open.isGuaranteedGoal) {
            assertEquals(100, open.certaintyPercent)
            assertEquals(open.totalChecks, open.passedChecks)
        }
        val blocked = ShotPhysics3D.evaluateGoalCertainty(params, laneBlocked = true)
        assertFalse(blocked.isGuaranteedGoal)
        assertTrue(blocked.certaintyPercent <= 52)
        assertEquals(open.passedChecks, blocked.passedChecks)
    }

    @Test
    fun plannerProducesFasterStrongerShotsAcrossAllRadarScenarios() {
        val config = AutoPlayConfig().copy(requireCertainGoalToShoot = false)
        for (scenario in VisionDemoScenario.entries) {
            val entities = FieldEntityPresets.buildScenario(scenario)
            val plan = FieldTacticalPlanner.planFromEntities(
                entities = entities,
                profile = LifeProfile(),
                config = config,
            )
            assertTrue("Vuốt phải nhanh <= 350ms (${scenario.name})", plan.swipeDurationMs <= 350L)
            assertTrue("Lực phải hợp lệ (${scenario.name})", plan.powerPercent in 46..100)
            assertTrue("Spin phải hợp lệ (${scenario.name})", plan.spinPercent in -95..95)
            if (plan.action == ComboActionType.UNIFIED_GUARANTEED_SHOT || plan.action == ComboActionType.UNIFIED_LONG_SHOT) {
                assertTrue(
                    "Lực sút phải mạnh >= 60% (${scenario.name}): ${plan.powerPercent}",
                    plan.powerPercent >= 60,
                )
                assertTrue(
                    "Vị trí kéo bóng phải đủ lực (${scenario.name}): ${plan.pullDownRefY}",
                    plan.pullDownRefY >= 95f,
                )
            }
            if (plan.isGuaranteedGoal) {
                assertEquals(100, plan.certaintyPercent)
            }
        }
    }
}
