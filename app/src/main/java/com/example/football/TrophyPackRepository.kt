package com.example.football

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class TrophyCategory(val labelVi: String) {
    CLUB_DOMESTIC("Tập thể • Quốc nội"),
    CLUB_CONTINENTAL("Tập thể • Châu lục & Thế giới"),
    NATIONAL_TEAM("Đội tuyển Quốc gia"),
    INDIVIDUAL("Danh hiệu Cá nhân"),
}

data class TrophyTarget(
    val id: String,
    val titleVi: String,
    val codeKey: String,
    val category: TrophyCategory,
    val priorityWeight: Int,
    val strategyTipVi: String,
)

data class PackClub(
    val id: String,
    val name: String,
    val abbrev: String,
    val avgTop11: Float,
    val squadSize: Int,
)

data class PackPlayer(
    val name: String,
    val club: String,
    val pos: String,
    val age: Int,
    val ovr: Float,
    val shoot: Int,
    val aim: Int,
    val curve: Int,
    val penal: Int,
)

data class PackCoach(
    val name: String,
    val club: String,
    val total: Int,
)

data class PackCompetition(
    val key: String,
    val name: String,
)

data class FootballLegacyPackData(
    val packName: String,
    val clubsCount: Int,
    val leaguesCount: Int,
    val competitionsCount: Int,
    val nationalTeamsCount: Int,
    val stadiumsCount: Int,
    val coachesCount: Int,
    val legendsCount: Int,
    val totalPlayers: Int,
    val realPlayers: Int,
    val worldComps: List<PackCompetition>,
    val continentalComps: List<PackCompetition>,
    val topClubs: List<PackClub>,
    val topPlayers: List<PackPlayer>,
    val topCoaches: List<PackCoach>,
    val legends: List<String>,
)

object TrophyPackRepository {
    private const val ASSET_FILE = "football_legacy_pack_summary.json"
    private const val PREFS_NAME = "playforge_trophy_prefs"
    private const val KEY_CONQUERED = "conquered_ids"
    private const val KEY_TARGET_CLUB = "target_club_id"

    @Volatile private var cachedPack: FootballLegacyPackData? = null

    val ALL_TROPHIES: List<TrophyTarget> = listOf(
        // Club Domestic
        TrophyTarget("liga", "Vô địch Quốc gia (League)", "liga", TrophyCategory.CLUB_DOMESTIC, 95, "Tăng tốc Simulation trận yếu, dồn thể lực 100% ở các vòng tranh top 1."),
        TrophyTarget("copa", "Cúp Quốc gia (National Cup)", "copa", TrophyCategory.CLUB_DOMESTIC, 88, "Giữ Energy ≥ 55% trước vòng knock-out, dùng Full 2-step Shot + Spin."),
        TrophyTarget("copaliga", "Cúp Liên đoàn (League Cup)", "copaliga_*", TrophyCategory.CLUB_DOMESTIC, 74, "Xoay tua nhẹ giữa mùa nhưng bật Sút 3D từ Tứ kết trở đi."),
        TrophyTarget("supercopa", "Siêu cúp Quốc gia", "supercopa_*", TrophyCategory.CLUB_DOMESTIC, 78, "Tối ưu điểm rơi thể lực đầu mùa để thắng ngay trận tranh cúp 1 lượt."),
        // Club Continental & World
        TrophyTarget("champions", "Champions League / C1 Châu lục", "champions", TrophyCategory.CLUB_CONTINENTAL, 100, "Chuyển sang CLB Top 10 OVR (≥ 84.5), ưu tiên Sút góc chữ A 3D trận knock-out."),
        TrophyTarget("europa", "Europa League / C2 Châu lục", "europa", TrophyCategory.CLUB_CONTINENTAL, 82, "Chinh phục trước khi lên đội hình Champions League để đủ bộ C1+C2."),
        TrophyTarget("conference", "Conference League / C3", "conference", TrophyCategory.CLUB_CONTINENTAL, 70, "Thích hợp giai đoạn tuổi 17-20 khi khoác áo CLB tầm trung."),
        TrophyTarget("supereuropa", "Siêu cúp Châu Âu / Recopa", "supereuropa", TrophyCategory.CLUB_CONTINENTAL, 85, "Mở khóa ngay sau khi vô địch Champions/Europa League."),
        TrophyTarget("mundialito", "Club World Cup (Mundialito)", "mundialito", TrophyCategory.CLUB_CONTINENTAL, 96, "Mục tiêu lớn nhất cấp CLB — luôn bảo toàn Health ≥ 70% trước giải."),
        TrophyTarget("intercontinental", "Cúp Liên lục địa", "intercontinental", TrophyCategory.CLUB_CONTINENTAL, 86, "Thâu tóm cùng chuỗi ăn ba để đạt trọn bộ cúp thế giới cấp CLB."),
        // National Team
        TrophyTarget("mundial", "World Cup (ĐTQG)", "mundial", TrophyCategory.NATIONAL_TEAM, 100, "Giữ quan hệ HLV + CĐV ≥ 70% để luôn được gọi lên ĐTQG và đá chính."),
        TrophyTarget("continental_nt", "Vô địch Lục địa (Euro/Copa/AFC/CAF)", "cont_*", TrophyCategory.NATIONAL_TEAM, 92, "Đảm bảo không chấn thương cuối mùa giải CLB trước đợt tập trung."),
        TrophyTarget("olimpicos", "Huy chương Vàng Olympic", "olimpicos", TrophyCategory.NATIONAL_TEAM, 78, "Săn sớm ở giai đoạn cầu thủ trẻ (18-23 tuổi)."),
        // Individual Awards
        TrophyTarget("ballon_dor", "Quả Bóng Vàng (Ballon d'Or)", "ballon_dor", TrophyCategory.INDIVIDUAL, 100, "Vô địch C1/World Cup + top ghi bàn & giữ Form ≥ 85% suốt cả mùa."),
        TrophyTarget("golden_boot", "Vua phá lưới (League & C1)", "golden_boot", TrophyCategory.INDIVIDUAL, 96, "Dùng Bot Tự động dứt điểm Tổng hợp + ưu tiên góc thoáng HSV."),
        TrophyTarget("mvp_season", "Cầu thủ Xuất sắc nhất (MVP)", "mvp", TrophyCategory.INDIVIDUAL, 94, "Trả lời họp báo khiêm tốn, duy trì 5 quan hệ cân bằng ≥ 70%."),
        TrophyTarget("golden_boy", "Cầu thủ Trẻ Xuất sắc (Golden Boy)", "golden_boy", TrophyCategory.INDIVIDUAL, 84, "Tuổi ≤ 21 phải xin cho mượn nếu dự bị để cày số phút & bàn thắng."),
        TrophyTarget("assist_king", "Vua kiến tạo / Team of the Year", "toty", TrophyCategory.INDIVIDUAL, 80, "Chọn Rê bóng / Chuyền vòng vàng khi bị kèm chặt 2 hậu vệ."),
        TrophyTarget("all_time_scorer", "Kỷ lục ghi bàn CLB & ĐTQG", "records", TrophyCategory.INDIVIDUAL, 90, "Tự nghỉ khi Energy < 40% để kéo dài sự nghiệp đỉnh cao tới tuổi 40."),
    )

    fun getCachedPackData(): FootballLegacyPackData? = cachedPack

    suspend fun loadPackDataAsync(context: Context): FootballLegacyPackData {
        cachedPack?.let { return it }
        return withContext(Dispatchers.IO) {
            loadPackData(context.applicationContext)
        }
    }

    @Synchronized
    fun loadPackData(context: Context): FootballLegacyPackData {
        cachedPack?.let { return it }
        val jsonText = context.applicationContext.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        val root = JSONObject(jsonText)
        val stats = root.getJSONObject("stats")

        fun parseComps(key: String): List<PackCompetition> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(PackCompetition(o.optString("key"), o.optString("name")))
                }
            }
        }

        val clubsArr = root.optJSONArray("topClubs")
        val clubs = buildList {
            if (clubsArr != null) {
                for (i in 0 until clubsArr.length()) {
                    val o = clubsArr.optJSONObject(i) ?: continue
                    add(
                        PackClub(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            abbrev = o.optString("abbrev"),
                            avgTop11 = o.optDouble("avgTop11", 80.0).toFloat(),
                            squadSize = o.optInt("squadSize", 25),
                        ),
                    )
                }
            }
        }

        val playersArr = root.optJSONArray("topPlayers")
        val players = buildList {
            if (playersArr != null) {
                for (i in 0 until playersArr.length()) {
                    val o = playersArr.optJSONObject(i) ?: continue
                    add(
                        PackPlayer(
                            name = o.optString("name"),
                            club = o.optString("club"),
                            pos = o.optString("pos"),
                            age = o.optInt("age"),
                            ovr = o.optDouble("ovr", 85.0).toFloat(),
                            shoot = o.optInt("shoot"),
                            aim = o.optInt("aim"),
                            curve = o.optInt("curve"),
                            penal = o.optInt("penal"),
                        ),
                    )
                }
            }
        }

        val coachesArr = root.optJSONArray("topCoaches")
        val coaches = buildList {
            if (coachesArr != null) {
                for (i in 0 until coachesArr.length()) {
                    val o = coachesArr.optJSONObject(i) ?: continue
                    add(PackCoach(o.optString("name"), o.optString("club"), o.optInt("total")))
                }
            }
        }

        val legendsArr = root.optJSONArray("legends")
        val legends = buildList {
            if (legendsArr != null) {
                for (i in 0 until legendsArr.length()) {
                    add(legendsArr.optString(i))
                }
            }
        }

        val parsed = FootballLegacyPackData(
            packName = root.optString("packName", "Catalogo completo"),
            clubsCount = stats.optInt("clubs", 2866),
            leaguesCount = stats.optInt("leagues", 157),
            competitionsCount = stats.optInt("competitions", 114),
            nationalTeamsCount = stats.optInt("nationalTeams", 37),
            stadiumsCount = stats.optInt("stadiums", 1969),
            coachesCount = stats.optInt("coaches", 1762),
            legendsCount = stats.optInt("legends", 25),
            totalPlayers = stats.optInt("totalPlayers", 0),
            realPlayers = stats.optInt("realPlayers", 0),
            worldComps = parseComps("worldCompetitions"),
            continentalComps = parseComps("continentalCompetitions"),
            topClubs = clubs,
            topPlayers = players,
            topCoaches = coaches,
            legends = legends,
        )
        cachedPack = parsed
        return parsed
    }

    @Volatile var onChanged: (() -> Unit)? = null

    fun getConqueredIds(context: Context): Set<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_CONQUERED, emptySet())?.toSet() ?: emptySet()
    }

    fun setConqueredIds(context: Context, ids: Set<String>, notifyCloud: Boolean = false) {
        val allowed = ALL_TROPHIES.map { it.id }.toSet()
        val sanitized = ids.filter { it in allowed }.toSet()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CONQUERED, sanitized)
            .apply()
        if (notifyCloud) onChanged?.invoke()
    }

    fun toggleConquered(context: Context, trophyId: String): Set<String> {
        val current = getConqueredIds(context).toMutableSet()
        if (!current.add(trophyId)) {
            current.remove(trophyId)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CONQUERED, current)
            .apply()
        onChanged?.invoke()
        return current
    }

    fun getTargetClubId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_TARGET_CLUB, "rma") ?: "rma"
    }

    fun setTargetClubId(context: Context, clubId: String, notifyCloud: Boolean = true) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TARGET_CLUB, clubId)
            .apply()
        if (notifyCloud) onChanged?.invoke()
    }

    fun buildExportableReportText(data: FootballLegacyPackData, conquered: Set<String>, targetClubName: String): String {
        return buildString {
            appendLine("=== BÁO CÁO FOOTBALL LEGACY: ${data.packName} ===")
            appendLine("Quy mô: ${data.clubsCount} CLB | ${data.leaguesCount} giải đấu | ${data.competitionsCount} cúp | ${data.realPlayers} cầu thủ thật | ${data.nationalTeamsCount} ĐTQG | ${data.legendsCount} huyền thoại")
            appendLine("CLB mục tiêu: $targetClubName | Tiến độ danh hiệu: ${conquered.size}/${ALL_TROPHIES.size}")
            appendLine()
            appendLine("--- TOP 10 CLB MẠNH NHẤT ---")
            data.topClubs.take(10).forEachIndexed { i, c ->
                appendLine("${i + 1}. ${c.name} (${c.abbrev}) — OVR Top 11: ${c.avgTop11}")
            }
            appendLine()
            appendLine("--- TOP 15 CẦU THỦ CHỈ SỐ CAO NHẤT ---")
            data.topPlayers.take(15).forEachIndexed { i, p ->
                appendLine("${i + 1}. ${p.name} (${p.pos}, ${p.age}t, ${p.club}) — OVR ${p.ovr} | Sút:${p.shoot} Ngắm:${p.aim} Xoáy:${p.curve} Pen:${p.penal}")
            }
            appendLine()
            appendLine("--- CHECKLIST 100% DANH HIỆU & CHIẾN LƯỢC TỰ ĐỘNG ---")
            ALL_TROPHIES.forEach { t ->
                val mark = if (t.id in conquered) "[x]" else "[ ]"
                appendLine("$mark ${t.titleVi} (${t.category.labelVi}) — ${t.strategyTipVi}")
            }
        }
    }
}
