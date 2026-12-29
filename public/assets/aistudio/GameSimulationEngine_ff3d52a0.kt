package com.example.engine

import com.example.model.AutomationRule
import com.example.model.DebugLogEntry
import com.example.model.GameBlueprint
import com.example.model.GameGenre
import com.example.model.LogSeverity
import com.example.model.RuleAction
import com.example.model.RuleTrigger
import com.example.model.TestMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class EntityKind { ENEMY, COLLECTIBLE, PROJECTILE, POWERUP }

data class SimEntity(
    val id: Long,
    val kind: EntityKind,
    val x: Float, // normalized 0..1
    val y: Float, // normalized 0..1
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val hp: Int = 1,
    val lane: Int = 1,
)

data class Vec2(val x: Float, val y: Float)

data class SimParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val colorRole: Int, // 0=primary, 1=accent, 2=hazard
)

data class SimulationState(
    val playerX: Float = 0.5f,
    val playerY: Float = 0.78f,
    val playerVx: Float = 0f,
    val playerVy: Float = 0f,
    val playerRadius: Float = 0.042f,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val score: Long = 0L,
    val wave: Int = 1,
    val gameOver: Boolean = false,
    val entities: List<SimEntity> = emptyList(),
    val particles: List<SimParticle> = emptyList(),
    val tickCount: Long = 0L,
    val elapsedMs: Long = 0L,
    val shieldRemainingMs: Long = 0L,
    val dashRemainingMs: Long = 0L,
    val invulnRemainingMs: Long = 0L,
    val currentLane: Int = 1,
    val onGround: Boolean = true,
    // Debug telemetry
    val activeRuleId: String? = null,
    val activeRuleName: String = "—",
    val lastAction: String = "WAIT",
    val nearestEnemyPos: Vec2? = null,
    val nearestEnemyDist: Float = 1f,
    val nearestItemPos: Vec2? = null,
    val nearestItemDist: Float = 1f,
    val avoidVector: Vec2 = Vec2(0f, 0f),
    val ruleHitCounts: Map<String, Int> = emptyMap(),
    val logs: List<DebugLogEntry> = emptyList(),
    val fpsEstimate: Int = 60,
    val lastEvalMs: Long = 0L,
)

data class ManualInput(
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    val dragTargetX: Float? = null,
    val dragTargetY: Float? = null,
    val jumpPressed: Boolean = false,
    val shootPressed: Boolean = false,
    val dashPressed: Boolean = false,
    val shieldPressed: Boolean = false,
)

class GameSimulationEngine {
    private var nextEntityId = 1L
    private var nextLogId = 1L
    private var spawnAccumulator = 0f
    private var itemAccumulator = 0f
    private var shootCooldownMs = 0L
    private var lastBotDecisionMs = -9999L
    private val ruleCooldowns = mutableMapOf<String, Long>()
    private val rng = Random(System.currentTimeMillis())

    var state: SimulationState = SimulationState()
        private set

    fun reset(blueprint: GameBlueprint) {
        nextEntityId = 1L
        spawnAccumulator = 0f
        itemAccumulator = 0f
        shootCooldownMs = 0L
        lastBotDecisionMs = -9999L
        ruleCooldowns.clear()
        val startY = when (blueprint.genreEnum()) {
            GameGenre.PLATFORM_DODGER -> FLOOR_Y
            GameGenre.LANE_RUNNER -> 0.80f
            else -> 0.76f
        }
        state = SimulationState(
            playerX = 0.5f,
            playerY = startY,
            currentLane = 1,
            onGround = true,
            logs = listOf(
                DebugLogEntry(
                    id = nextLogId++,
                    tick = 0L,
                    tag = "INIT",
                    message = "Khởi động sandbox: ${blueprint.genreEnum().labelVi} (${blueprint.rules.count { it.enabled }} quy tắc bật)",
                    severity = LogSeverity.RULE,
                )
            ),
        )
        // Seed initial entities so the canvas immediately feels alive!
        seedInitialEntities(blueprint)
    }

    private fun seedInitialEntities(blueprint: GameBlueprint) {
        val list = mutableListOf<SimEntity>()
        val genre = blueprint.genreEnum()
        if (genre == GameGenre.PLATFORM_DODGER) {
            list += SimEntity(nextEntityId++, EntityKind.COLLECTIBLE, 0.72f, FLOOR_Y - 0.14f, -0.22f, 0f, 0.032f)
            list += SimEntity(nextEntityId++, EntityKind.ENEMY, 0.94f, FLOOR_Y, -0.30f, 0f, 0.038f)
        } else {
            list += SimEntity(nextEntityId++, EntityKind.COLLECTIBLE, 0.25f, 0.24f, 0f, 0.16f, 0.030f, lane = 0)
            list += SimEntity(nextEntityId++, EntityKind.ENEMY, 0.75f, 0.14f, 0f, 0.26f, 0.038f, lane = 2)
            list += SimEntity(nextEntityId++, EntityKind.COLLECTIBLE, 0.50f, 0.42f, 0f, 0.14f, 0.030f, lane = 1)
        }
        state = state.copy(entities = list)
    }

    fun step(
        dtSecRaw: Float,
        blueprint: GameBlueprint,
        mode: TestMode,
        manualInput: ManualInput,
    ): SimulationState {
        if (state.gameOver) return state
        val dt = dtSecRaw.coerceIn(0.008f, 0.05f)
        val dtMs = (dt * 1000f).toLong().coerceAtLeast(1L)
        val genre = blueprint.genreEnum()

        var px = state.playerX
        var py = state.playerY
        var pvx = state.playerVx
        var pvy = state.playerVy
        var hp = state.hp
        var score = state.score
        var shieldMs = max(0L, state.shieldRemainingMs - dtMs)
        var dashMs = max(0L, state.dashRemainingMs - dtMs)
        var invulnMs = max(0L, state.invulnRemainingMs - dtMs)
        var lane = state.currentLane
        var onGround = state.onGround
        shootCooldownMs = max(0L, shootCooldownMs - dtMs)

        val elapsedMs = state.elapsedMs + dtMs
        val tick = state.tickCount + 1L
        val logs = state.logs.toMutableList()
        val hitCounts = state.ruleHitCounts.toMutableMap()
        val entities = state.entities.toMutableList()
        val particles = state.particles.mapNotNull { p ->
            val nl = p.life - dt * 2.2f
            if (nl <= 0f) null else p.copy(x = p.x + p.vx * dt, y = p.y + p.vy * dt, life = nl)
        }.toMutableList()

        fun addLog(tag: String, message: String, severity: LogSeverity) {
            logs.add(0, DebugLogEntry(nextLogId++, tick, tag, message, severity))
            if (logs.size > MAX_LOGS) {
                logs.removeAt(logs.lastIndex)
            }
        }

        // Spawn entities based on blueprint rate
        val hazardInterval = (1.35f / blueprint.spawnRate.toFloat()).coerceIn(0.32f, 2.8f)
        val itemInterval = (1.9f / blueprint.spawnRate.toFloat()).coerceIn(0.55f, 3.2f)
        spawnAccumulator += dt
        itemAccumulator += dt

        val enemySpeedBase = 0.24f * blueprint.enemySpeed.toFloat()
        if (spawnAccumulator >= hazardInterval && entities.count { it.kind == EntityKind.ENEMY } < 10) {
            spawnAccumulator = 0f
            when (genre) {
                GameGenre.LANE_RUNNER -> {
                    val spawnLane = rng.nextInt(3)
                    entities += SimEntity(
                        id = nextEntityId++,
                        kind = EntityKind.ENEMY,
                        x = laneToX(spawnLane),
                        y = -0.05f,
                        vx = 0f,
                        vy = enemySpeedBase * 1.15f,
                        radius = 0.044f,
                        lane = spawnLane,
                    )
                }
                GameGenre.PLATFORM_DODGER -> {
                    val flying = rng.nextFloat() < 0.35f
                    entities += SimEntity(
                        id = nextEntityId++,
                        kind = EntityKind.ENEMY,
                        x = 1.06f,
                        y = if (flying) FLOOR_Y - 0.19f else FLOOR_Y,
                        vx = -enemySpeedBase * 1.25f,
                        vy = 0f,
                        radius = if (flying) 0.032f else 0.040f,
                    )
                }
                else -> {
                    val spawnX = rng.nextFloat() * 0.84f + 0.08f
                    val drift = (rng.nextFloat() - 0.5f) * 0.12f * blueprint.enemySpeed.toFloat()
                    entities += SimEntity(
                        id = nextEntityId++,
                        kind = EntityKind.ENEMY,
                        x = spawnX,
                        y = -0.05f,
                        vx = drift,
                        vy = enemySpeedBase,
                        radius = 0.038f,
                    )
                }
            }
        }

        if (itemAccumulator >= itemInterval && entities.count { it.kind == EntityKind.COLLECTIBLE || it.kind == EntityKind.POWERUP } < 6) {
            itemAccumulator = 0f
            val isPowerUp = rng.nextFloat() < 0.18f
            val kind = if (isPowerUp) EntityKind.POWERUP else EntityKind.COLLECTIBLE
            when (genre) {
                GameGenre.LANE_RUNNER -> {
                    val spawnLane = rng.nextInt(3)
                    entities += SimEntity(
                        id = nextEntityId++,
                        kind = kind,
                        x = laneToX(spawnLane),
                        y = -0.04f,
                        vx = 0f,
                        vy = enemySpeedBase * 0.85f,
                        radius = 0.030f,
                        lane = spawnLane,
                    )
                }
                GameGenre.PLATFORM_DODGER -> {
                    entities += SimEntity(
                        id = nextEntityId++,
                        kind = kind,
                        x = 1.05f,
                        y = FLOOR_Y - (0.04f + rng.nextFloat() * 0.24f),
                        vx = -enemySpeedBase * 0.9f,
                        vy = 0f,
                        radius = 0.030f,
                    )
                }
                else -> {
                    entities += SimEntity(
                        id = nextEntityId++,
                        kind = kind,
                        x = rng.nextFloat() * 0.82f + 0.09f,
                        y = -0.04f,
                        vx = 0f,
                        vy = enemySpeedBase * 0.72f,
                        radius = 0.030f,
                    )
                }
            }
        }

        // Sensor scan
        val enemies = entities.filter { it.kind == EntityKind.ENEMY }
        val items = entities.filter { it.kind == EntityKind.COLLECTIBLE || it.kind == EntityKind.POWERUP }
        val nearestEnemy = enemies.minByOrNull { hypot(it.x - px, it.y - py) }
        val nearestEnemyDist = nearestEnemy?.let { hypot(it.x - px, it.y - py) } ?: 1f
        val nearestItem = items.minByOrNull { hypot(it.x - px, it.y - py) }
        val nearestItemDist = nearestItem?.let { hypot(it.x - px, it.y - py) } ?: 1f

        val sensorR = blueprint.sensorRadius.toFloat().coerceIn(0.08f, 0.60f)
        val playerSpeedBase = 0.62f * blueprint.playerSpeed.toFloat() * (if (dashMs > 0L) 1.8f else 1f)

        var activeRuleId = state.activeRuleId
        var activeRuleName = state.activeRuleName
        var lastAction = state.lastAction
        var avoidVector = Vec2(0f, 0f)
        val evalStart = System.nanoTime()

        fun fireProjectile(targetX: Float? = null, targetY: Float? = null) {
            if (shootCooldownMs > 0L) return
            shootCooldownMs = 190L
            val vx: Float
            val vy: Float
            if (targetX != null && targetY != null) {
                val dx = targetX - px
                val dy = targetY - py
                val d = hypot(dx, dy).coerceAtLeast(0.001f)
                vx = (dx / d) * 1.15f
                vy = (dy / d) * 1.15f
            } else {
                vx = if (genre == GameGenre.PLATFORM_DODGER) 1.15f else 0f
                vy = if (genre == GameGenre.PLATFORM_DODGER) 0f else -1.15f
            }
            entities += SimEntity(
                id = nextEntityId++,
                kind = EntityKind.PROJECTILE,
                x = px,
                y = py - 0.03f,
                vx = vx,
                vy = vy,
                radius = 0.016f,
            )
        }

        // Control logic: MANUAL vs AUTO_BOT / STEP
        if (mode == TestMode.MANUAL) {
            activeRuleId = null
            activeRuleName = "Điều khiển thủ công"
            if (manualInput.dragTargetX != null && manualInput.dragTargetY != null) {
                val dx = manualInput.dragTargetX - px
                val dy = manualInput.dragTargetY - py
                pvx = (dx * 5.2f).coerceIn(-playerSpeedBase * 1.4f, playerSpeedBase * 1.4f)
                if (!blueprint.gravityEnabled && genre != GameGenre.PLATFORM_DODGER && genre != GameGenre.LANE_RUNNER) {
                    pvy = (dy * 5.2f).coerceIn(-playerSpeedBase * 1.4f, playerSpeedBase * 1.4f)
                }
            } else {
                pvx = manualInput.moveX * playerSpeedBase
                if (!blueprint.gravityEnabled && genre != GameGenre.PLATFORM_DODGER && genre != GameGenre.LANE_RUNNER) {
                    pvy = manualInput.moveY * playerSpeedBase
                }
            }
            if (manualInput.jumpPressed && (onGround || !blueprint.gravityEnabled)) {
                pvy = -0.92f
                onGround = false
                lastAction = "JUMP"
            }
            if (manualInput.shootPressed) {
                fireProjectile()
                lastAction = "SHOOT"
            }
            if (manualInput.dashPressed && dashMs <= 0L) {
                dashMs = 340L
                invulnMs = max(invulnMs, 260L)
                lastAction = "DASH"
            }
            if (manualInput.shieldPressed && shieldMs <= 0L) {
                shieldMs = 2200L
                lastAction = "SHIELD"
            }
            if (abs(pvx) > 0.05f && lastAction == "WAIT") lastAction = "MOVE"
        } else {
            // AUTO_BOT or STEP mode executes generated AutomationRules!
            val reactionReady = mode == TestMode.STEP || (elapsedMs - lastBotDecisionMs >= blueprint.botReactionMs)
            if (reactionReady) {
                lastBotDecisionMs = elapsedMs
                val activeRules = blueprint.rules
                    .filter { it.enabled }
                    .sortedByDescending { it.priority }

                var matchedRule: AutomationRule? = null
                for (rule in activeRules) {
                    val lastFired = ruleCooldowns[rule.id] ?: -99999L
                    if (mode != TestMode.STEP && elapsedMs - lastFired < rule.cooldownMs) continue

                    val threshold = rule.conditionValue.toFloat().coerceIn(0.05f, 0.95f)
                    val isTriggered = when (rule.triggerEnum()) {
                        RuleTrigger.ENEMY_NEAR -> nearestEnemy != null && nearestEnemyDist <= max(threshold, 0.08f) && nearestEnemyDist <= sensorR * 1.6f
                        RuleTrigger.PROJECTILE_INCOMING -> nearestEnemy != null && nearestEnemy.y < py && abs(nearestEnemy.x - px) < 0.16f && nearestEnemyDist <= max(threshold, 0.12f)
                        RuleTrigger.ITEM_VISIBLE -> nearestItem != null && nearestItemDist <= max(threshold, 0.30f)
                        RuleTrigger.HP_LOW -> (hp.toFloat() / state.maxHp.toFloat()) <= threshold
                        RuleTrigger.LANE_BLOCKED -> nearestEnemy != null && abs(nearestEnemy.x - px) < 0.11f && nearestEnemy.y < py && (py - nearestEnemy.y) < threshold * 0.85f
                        RuleTrigger.SCORE_MILESTONE -> {
                            val step = max(30L, (threshold * 200f).toLong())
                            score > 0L && (score % step) < 12L
                        }
                        RuleTrigger.TIMER_INTERVAL -> {
                            val periodMs = max(300L, (threshold * 1800f).toLong())
                            elapsedMs - lastFired >= periodMs
                        }
                    }
                    if (isTriggered) {
                        matchedRule = rule
                        break
                    }
                }

                if (matchedRule != null) {
                    ruleCooldowns[matchedRule.id] = elapsedMs
                    activeRuleId = matchedRule.id
                    activeRuleName = matchedRule.name
                    val act = matchedRule.actionEnum()
                    lastAction = act.name
                    hitCounts[matchedRule.id] = (hitCounts[matchedRule.id] ?: 0) + 1

                    if (hitCounts[matchedRule.id]!! <= 2 || hitCounts[matchedRule.id]!! % 4 == 0 || mode == TestMode.STEP) {
                        addLog(
                            tag = "RULE P${matchedRule.priority}",
                            message = "${matchedRule.name} → ${act.labelVi} (enemy=${"%.2f".format(nearestEnemyDist)}, hp=$hp%)",
                            severity = LogSeverity.RULE,
                        )
                    }

                    when (act) {
                        RuleAction.DODGE -> {
                            if (nearestEnemy != null) {
                                val awayX = if (nearestEnemy.x >= px) -1f else 1f
                                val awayY = if (genre == GameGenre.PLATFORM_DODGER) 0f else if (nearestEnemy.y >= py) -0.4f else 0.3f
                                avoidVector = Vec2(awayX * 0.22f, awayY * 0.16f)
                                if (genre == GameGenre.LANE_RUNNER) {
                                    lane = (lane + if (awayX > 0) 1 else -1).coerceIn(0, 2)
                                } else {
                                    pvx = awayX * playerSpeedBase * 1.15f
                                    if (!blueprint.gravityEnabled && genre != GameGenre.PLATFORM_DODGER) {
                                        pvy = awayY * playerSpeedBase
                                    }
                                    if (genre == GameGenre.PLATFORM_DODGER && onGround && abs(nearestEnemy.x - px) < 0.28f) {
                                        pvy = -0.92f
                                        onGround = false
                                    }
                                }
                            }
                        }
                        RuleAction.DASH -> {
                            dashMs = 340L
                            invulnMs = max(invulnMs, 260L)
                            val dirX = when {
                                nearestEnemy != null -> if (nearestEnemy.x >= px) -1f else 1f
                                nearestItem != null -> if (nearestItem.x >= px) 1f else -1f
                                else -> if (px > 0.5f) -1f else 1f
                            }
                            avoidVector = Vec2(dirX * 0.28f, 0f)
                            if (genre == GameGenre.LANE_RUNNER) {
                                lane = (lane + if (dirX > 0) 1 else -1).coerceIn(0, 2)
                            } else {
                                pvx = dirX * playerSpeedBase * 1.55f
                            }
                        }
                        RuleAction.MOVE_TO_TARGET, RuleAction.COLLECT -> {
                            if (nearestItem != null) {
                                val dx = nearestItem.x - px
                                val dy = nearestItem.y - py
                                if (genre == GameGenre.LANE_RUNNER) {
                                    lane = nearestItem.lane.coerceIn(0, 2)
                                } else {
                                    pvx = dx.coerceIn(-1f, 1f) * 2.6f * playerSpeedBase
                                    if (!blueprint.gravityEnabled && genre != GameGenre.PLATFORM_DODGER) {
                                        pvy = dy.coerceIn(-1f, 1f) * 2.0f * playerSpeedBase
                                    }
                                }
                            }
                        }
                        RuleAction.SHOOT -> {
                            if (nearestEnemy != null) {
                                fireProjectile(nearestEnemy.x, nearestEnemy.y)
                            } else {
                                fireProjectile()
                            }
                        }
                        RuleAction.JUMP -> {
                            if (onGround || !blueprint.gravityEnabled) {
                                pvy = -0.94f
                                onGround = false
                            }
                        }
                        RuleAction.SHIELD -> {
                            shieldMs = 2200L
                            addLog("ACTION", "Kích hoạt khiên bảo vệ (2.2s)", LogSeverity.ACTION)
                        }
                        RuleAction.WAIT -> {
                            pvx *= 0.4f
                            if (!blueprint.gravityEnabled) pvy *= 0.4f
                        }
                    }
                } else {
                    // Fallback gentle centering drift when no rule fires
                    activeRuleId = null
                    activeRuleName = "Chờ kích hoạt"
                    lastAction = "WAIT"
                    pvx *= 0.85f
                    if (!blueprint.gravityEnabled && genre != GameGenre.PLATFORM_DODGER) {
                        pvy = (0.76f - py) * 0.8f
                    }
                }
            }
        }

        // Integrate player physics
        if (genre == GameGenre.LANE_RUNNER) {
            val targetX = laneToX(lane)
            px += (targetX - px) * min(1f, dt * 11f)
            py = 0.80f
        } else {
            px += pvx * dt
            if (blueprint.gravityEnabled || genre == GameGenre.PLATFORM_DODGER) {
                if (!onGround || pvy < 0f) {
                    pvy += GRAVITY * dt
                    py += pvy * dt
                    if (py >= FLOOR_Y) {
                        py = FLOOR_Y
                        pvy = 0f
                        onGround = true
                    }
                }
                px = 0.22f.coerceAtLeast(px).coerceAtMost(0.60f)
            } else {
                py += pvy * dt
                py = py.coerceIn(0.14f, 0.90f)
                px = px.coerceIn(0.08f, 0.92f)
            }
        }

        // Update entities & resolve collisions
        val toRemove = mutableSetOf<Long>()
        val updatedEntities = entities.map { e ->
            e.copy(x = e.x + e.vx * dt, y = e.y + e.vy * dt)
        }.toMutableList()

        // Projectile vs Enemy collisions
        val projectiles = updatedEntities.filter { it.kind == EntityKind.PROJECTILE }
        for (proj in projectiles) {
            for (enemy in updatedEntities.filter { it.kind == EntityKind.ENEMY }) {
                if (enemy.id in toRemove || proj.id in toRemove) continue
                if (hypot(proj.x - enemy.x, proj.y - enemy.y) < proj.radius + enemy.radius) {
                    toRemove += enemy.id
                    toRemove += proj.id
                    score += 25L
                    spawnBurst(particles, enemy.x, enemy.y, 2)
                    addLog("SCORE", "Bắn hạ mục tiêu +25đ (Tổng: $score)", LogSeverity.SCORE)
                }
            }
        }

        // Player vs Entities
        for (e in updatedEntities) {
            if (e.id in toRemove) continue
            if (e.x < -0.18f || e.x > 1.18f || e.y < -0.18f || e.y > 1.18f) {
                toRemove += e.id
                continue
            }
            val dist = hypot(e.x - px, e.y - py)
            if (dist < state.playerRadius + e.radius) {
                when (e.kind) {
                    EntityKind.COLLECTIBLE -> {
                        toRemove += e.id
                        score += 15L
                        spawnBurst(particles, e.x, e.y, 1)
                        addLog("SCORE", "Thu thập vật phẩm +15đ", LogSeverity.SCORE)
                    }
                    EntityKind.POWERUP -> {
                        toRemove += e.id
                        hp = min(100, hp + 15)
                        shieldMs = max(shieldMs, 1800L)
                        score += 20L
                        spawnBurst(particles, e.x, e.y, 0)
                        addLog("ACTION", "Nhặt tăng lực: +15 HP & Khiên", LogSeverity.ACTION)
                    }
                    EntityKind.ENEMY -> {
                        toRemove += e.id
                        if (shieldMs > 0L) {
                            shieldMs = 0L
                            score += 10L
                            spawnBurst(particles, e.x, e.y, 0)
                            addLog("ACTION", "Khiên chặn va chạm! +10đ", LogSeverity.ACTION)
                        } else if (invulnMs <= 0L) {
                            hp = max(0, hp - 20)
                            invulnMs = 650L
                            spawnBurst(particles, px, py, 2)
                            addLog("HIT", "Va chạm chướng ngại! -20 HP (Còn $hp%)", LogSeverity.HIT)
                        }
                    }
                    EntityKind.PROJECTILE -> Unit
                }
            }
        }

        val finalEntities = updatedEntities.filterNot { it.id in toRemove }
        val gameOver = hp <= 0
        if (gameOver) {
            addLog("WARN", "Kết thúc lượt thử nghiệm — Điểm: $score", LogSeverity.WARN)
        }
        val evalMs = (System.nanoTime() - evalStart) / 1_000_000L
        val wave = 1 + (score / 120L).toInt()
        val fps = (1f / dt).toInt().coerceIn(1, 120)

        state = state.copy(
            playerX = px,
            playerY = py,
            playerVx = pvx,
            playerVy = pvy,
            hp = hp,
            score = score,
            wave = wave,
            gameOver = gameOver,
            entities = finalEntities,
            particles = particles,
            tickCount = tick,
            elapsedMs = elapsedMs,
            shieldRemainingMs = shieldMs,
            dashRemainingMs = dashMs,
            invulnRemainingMs = invulnMs,
            currentLane = lane,
            onGround = onGround,
            activeRuleId = activeRuleId,
            activeRuleName = activeRuleName,
            lastAction = lastAction,
            nearestEnemyPos = nearestEnemy?.let { Vec2(it.x, it.y) },
            nearestEnemyDist = nearestEnemyDist,
            nearestItemPos = nearestItem?.let { Vec2(it.x, it.y) },
            nearestItemDist = nearestItemDist,
            avoidVector = avoidVector,
            ruleHitCounts = hitCounts,
            logs = logs,
            fpsEstimate = fps,
            lastEvalMs = evalMs,
        )
        return state
    }

    fun clearLogs() {
        state = state.copy(logs = emptyList())
    }

    private fun spawnBurst(list: MutableList<SimParticle>, x: Float, y: Float, role: Int) {
        repeat(8) {
            val angle = rng.nextFloat() * 6.28318f
            val speed = 0.14f + rng.nextFloat() * 0.28f
            list += SimParticle(
                x = x,
                y = y,
                vx = kotlin.math.cos(angle) * speed,
                vy = kotlin.math.sin(angle) * speed,
                life = 1f,
                colorRole = role,
            )
        }
    }

    private fun laneToX(lane: Int): Float = when (lane.coerceIn(0, 2)) {
        0 -> 0.22f
        1 -> 0.50f
        else -> 0.78f
    }

    companion object {
        const val FLOOR_Y = 0.80f
        private const val GRAVITY = 2.45f
        private const val MAX_LOGS = 40
    }
}
