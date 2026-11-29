package com.game.slg.core.save

/**
 * 진행 저장 직렬화 — v0.12.0
 *
 * 기존 [CampaignSave] 필드를 플랫폼 저장소(SharedPreferences)에 쓰고 읽는 일은
 * `ui/AndroidCampaignStore` 가 맡아 왔는데, 그 클래스는 안드로이드 Context 가 있어야 만들어져
 * JVM 단위 테스트로 저장·재개를 검증할 수 없었다.
 *
 * v0.12.0 버그 수정(2026-11-29): `load()`·`save()` 에 네 필드
 * (**절기 주기 `season_minutes` · 자동 진행 `auto_advance` · AI 대행 `ai_autopilot` ·
 * 오프라인 경과 기준 시각 `last_tick_millis`**)가 빠져 있어, 앱을 다시 열면
 * 절기 시계·자동 진행·AI 대행 설정이 초기값으로 되돌아가고 미접속 경과 시간이 사라졌다.
 *
 * 그래서 키·타입 변환을 이 순수 코덱으로 옮겼다. 안드로이드 쪽은 얇은 어댑터만 남는다.
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 왕복(저장 → 재개)을 검증한다.
 */

/** 저장소 읽기 — SharedPreferences 의 타입별 getter 와 같은 모양 */
interface PrefReader {
    fun string(key: String): String?
    fun int(key: String, fallback: Int): Int
    fun long(key: String, fallback: Long): Long
    fun bool(key: String, fallback: Boolean): Boolean
    fun stringSet(key: String): Set<String>?
}

/** 저장소 쓰기 — SharedPreferences.Editor 와 같은 모양 (체이닝) */
interface PrefWriter {
    fun putString(key: String, value: String?): PrefWriter
    fun putInt(key: String, value: Int): PrefWriter
    fun putLong(key: String, value: Long): PrefWriter
    fun putBool(key: String, value: Boolean): PrefWriter
    fun putStringSet(key: String, value: Set<String>): PrefWriter

    /** 실제 반영 */
    fun apply()
}

object CampaignPrefs {

    // ── 키 ────────────────────────────────────────────────────────
    const val KEY_INTRO_SEEN = "intro_seen"
    const val KEY_REGION = "region_code"
    const val KEY_LORD = "lord_id"
    const val KEY_LEVEL = "level"
    const val KEY_XP = "xp"
    const val KEY_GOLD = "gold"
    const val KEY_FOOD = "food"
    const val KEY_TROOPS = "troops"
    const val KEY_MORALE = "morale"
    const val KEY_PRESTIGE = "prestige"
    const val KEY_FACILITIES = "facilities"
    const val KEY_TECHS = "techs"
    const val KEY_ALLIED = "allied"
    const val KEY_STAGE = "promotion_stage"
    const val KEY_AUTHORITY = "council_authority"
    const val KEY_SPAWN_TURNS = "spawn_turns"
    const val KEY_HEROES = "owned_heroes"
    const val KEY_HERO_SLOTS = "hero_slots"
    const val KEY_HERO_AFFINITY = "hero_affinity"
    const val KEY_TERRITORIES = "territories"
    const val KEY_MERCENARIES = "mercenaries"
    const val KEY_WEAPON_TECH = "weapon_tech"
    const val KEY_START_MODE = "start_mode"
    const val KEY_HERO_CAREER = "hero_career"
    const val KEY_FACTIONS = "faction_states"
    const val KEY_PENDING_DISPOSITION = "pending_disposition"
    const val KEY_HERO_DISCOVERY = "hero_discovery"
    const val KEY_LORD_STATES = "lord_states"
    const val KEY_SEASON_TURN = "season_turn"
    const val KEY_ADJACENT_DAMAGE = "adjacent_damage"
    const val KEY_ADMIN_TIER = "admin_tier"
    const val KEY_CONQUESTS = "conquests"
    const val KEY_WAR_AGENDAS = "war_agendas"

    // ── v0.12.0 에서 살린 네 필드 ──────────────────────────────────
    /** 마지막 시계 정렬 시각 (epoch millis) — 미접속 경과를 계산한다 */
    const val KEY_LAST_TICK = "last_tick_millis"
    /** 절기 1회에 걸리는 시간(분) */
    const val KEY_SEASON_MINUTES = "season_minutes"
    /** 자동 절기 진행 켜기/끄기 */
    const val KEY_AUTO_ADVANCE = "auto_advance"
    /** 미접속 동안 AI 대행 켜기/끄기 */
    const val KEY_AI_AUTOPILOT = "ai_autopilot"

    /** 저장값이 없으면 null — 지역·리더 id 가 둘 다 있어야 재개할 수 있다 */
    fun load(reader: PrefReader): CampaignSave? {
        val regionCode = reader.string(KEY_REGION) ?: return null
        val lordId = reader.string(KEY_LORD) ?: return null
        val heroIds: Set<String> = reader.stringSet(KEY_HEROES) ?: emptySet()
        return CampaignSave(
            regionCode = regionCode,
            lordId = lordId,
            level = reader.int(KEY_LEVEL, 1),
            xp = reader.int(KEY_XP, 0),
            gold = reader.int(KEY_GOLD, 250),
            food = reader.int(KEY_FOOD, 300),
            troops = reader.int(KEY_TROOPS, 100),
            morale = reader.int(KEY_MORALE, 60),
            prestige = reader.int(KEY_PRESTIGE, 40),
            facilities = reader.stringSet(KEY_FACILITIES) ?: emptySet<String>(),
            researchedTechs = reader.stringSet(KEY_TECHS) ?: emptySet<String>(),
            alliedTerritories = reader.int(KEY_ALLIED, 0),
            promotionStage = reader.string(KEY_STAGE) ?: "DISTRICT_LORD",
            councilAuthorityBonus = reader.int(KEY_AUTHORITY, 0),
            spawnTurns = reader.int(KEY_SPAWN_TURNS, 0),
            ownedHeroes = if (heroIds.isEmpty()) {
                com.game.slg.core.hero.HeroRosterState.STARTING_IDS.toSet()
            } else heroIds,
            heroPlacements = (reader.stringSet(KEY_HERO_SLOTS) ?: emptySet<String>())
                .mapNotNull { entry ->
                    val parts = entry.split(':')
                    if (parts.size == 2) parts[0] to parts[1] else null
                }
                .toMap(),
            heroAffinity = (reader.stringSet(KEY_HERO_AFFINITY) ?: emptySet<String>())
                .mapNotNull { entry ->
                    val parts = entry.split(':')
                    parts.getOrNull(0)?.let { id -> id to (parts.getOrNull(1)?.toIntOrNull() ?: 80) }
                }
                .toMap(),
            territories = (reader.stringSet(KEY_TERRITORIES) ?: emptySet<String>()).sorted(),
            mercenaries = (reader.stringSet(KEY_MERCENARIES) ?: emptySet<String>()).sorted(),
            weaponTech = (reader.stringSet(KEY_WEAPON_TECH) ?: emptySet<String>())
                .mapNotNull { entry ->
                    val parts = entry.split(':')
                    parts.getOrNull(0)?.let { name -> name to (parts.getOrNull(1)?.toIntOrNull() ?: 0) }
                }
                .toMap(),
            startMode = reader.string(KEY_START_MODE) ?: "LORD",
            heroCareer = reader.string(KEY_HERO_CAREER),
            factionStates = (reader.stringSet(KEY_FACTIONS) ?: emptySet<String>()).sorted(),
            pendingDisposition = (reader.stringSet(KEY_PENDING_DISPOSITION) ?: emptySet<String>()).sorted(),
            heroDiscovery = (reader.stringSet(KEY_HERO_DISCOVERY) ?: emptySet<String>())
                .mapNotNull { entry ->
                    val index = entry.indexOf('|')
                    if (index <= 0) null
                    else entry.substring(0, index) to entry.substring(index + 1)
                }
                .toMap(),
            lordStates = (reader.stringSet(KEY_LORD_STATES) ?: emptySet<String>()).sorted(),
            seasonTurn = reader.int(KEY_SEASON_TURN, 0),
            adjacentDamage = (reader.stringSet(KEY_ADJACENT_DAMAGE) ?: emptySet<String>()).sorted(),
            adminTier = reader.string(KEY_ADMIN_TIER) ?: "DONG",
            conquests = (reader.stringSet(KEY_CONQUESTS) ?: emptySet<String>()).sorted(),
            warAgendas = (reader.stringSet(KEY_WAR_AGENDAS) ?: emptySet<String>()).sorted(),
            // v0.12.0 — 재실행 후에도 절기 주기·자동진행·AI대행·오프라인 경과가 유지된다
            lastTickMillis = reader.long(KEY_LAST_TICK, 0L),
            seasonMinutes = reader.int(KEY_SEASON_MINUTES, 30),
            autoAdvance = reader.bool(KEY_AUTO_ADVANCE, true),
            aiAutopilot = reader.bool(KEY_AI_AUTOPILOT, true)
        )
    }

    /** 저장 — null 이면 호출 쪽에서 저장소를 비운다(인트로 시청 표시만 남긴다) */
    fun save(writer: PrefWriter, save: CampaignSave) {
        writer
            .putString(KEY_REGION, save.regionCode)
            .putString(KEY_LORD, save.lordId)
            .putInt(KEY_LEVEL, save.level)
            .putInt(KEY_XP, save.xp)
            .putInt(KEY_GOLD, save.gold)
            .putInt(KEY_FOOD, save.food)
            .putInt(KEY_TROOPS, save.troops)
            .putInt(KEY_MORALE, save.morale)
            .putInt(KEY_PRESTIGE, save.prestige)
            .putStringSet(KEY_FACILITIES, save.facilities)
            .putStringSet(KEY_TECHS, save.researchedTechs)
            .putInt(KEY_ALLIED, save.alliedTerritories)
            .putString(KEY_STAGE, save.promotionStage)
            .putInt(KEY_AUTHORITY, save.councilAuthorityBonus)
            .putInt(KEY_SPAWN_TURNS, save.spawnTurns)
            .putStringSet(KEY_HEROES, save.ownedHeroes)
            .putStringSet(
                KEY_HERO_SLOTS,
                save.heroPlacements.map { (id, role) -> "$id:$role" }.toSet()
            )
            .putStringSet(
                KEY_HERO_AFFINITY,
                save.heroAffinity.map { (id, value) -> "$id:$value" }.toSet()
            )
            .putStringSet(KEY_TERRITORIES, save.territories.toSet())
            .putStringSet(KEY_MERCENARIES, save.mercenaries.toSet())
            .putStringSet(
                KEY_WEAPON_TECH,
                save.weaponTech.map { (name, level) -> "$name:$level" }.toSet()
            )
            .putString(KEY_START_MODE, save.startMode)
            .putString(KEY_HERO_CAREER, save.heroCareer)
            .putStringSet(KEY_FACTIONS, save.factionStates.toSet())
            .putStringSet(KEY_PENDING_DISPOSITION, save.pendingDisposition.toSet())
            .putStringSet(
                KEY_HERO_DISCOVERY,
                save.heroDiscovery.map { (id, raw) -> "$id|$raw" }.toSet()
            )
            .putStringSet(KEY_LORD_STATES, save.lordStates.toSet())
            .putInt(KEY_SEASON_TURN, save.seasonTurn)
            .putStringSet(KEY_ADJACENT_DAMAGE, save.adjacentDamage.toSet())
            .putString(KEY_ADMIN_TIER, save.adminTier)
            .putStringSet(KEY_CONQUESTS, save.conquests.toSet())
            .putStringSet(KEY_WAR_AGENDAS, save.warAgendas.toSet())
            // v0.12.0
            .putLong(KEY_LAST_TICK, save.lastTickMillis)
            .putInt(KEY_SEASON_MINUTES, save.seasonMinutes)
            .putBool(KEY_AUTO_ADVANCE, save.autoAdvance)
            .putBool(KEY_AI_AUTOPILOT, save.aiAutopilot)
            .apply()
    }
}

/** 테스트·미리보기용 메모리 저장소 (PrefReader + PrefWriter) */
class InMemoryPrefStore(
    private val values: MutableMap<String, Any?> = mutableMapOf()
) : PrefReader, PrefWriter {

    private val pendingWrites = mutableMapOf<String, Any?>()

    override fun string(key: String): String? = values[key] as? String

    override fun int(key: String, fallback: Int): Int = values[key] as? Int ?: fallback

    override fun long(key: String, fallback: Long): Long = values[key] as? Long ?: fallback

    override fun bool(key: String, fallback: Boolean): Boolean = values[key] as? Boolean ?: fallback

    @Suppress("UNCHECKED_CAST")
    override fun stringSet(key: String): Set<String>? = values[key] as? Set<String>

    override fun putString(key: String, value: String?): PrefWriter = also {
        pendingWrites[key] = value
    }

    override fun putInt(key: String, value: Int): PrefWriter = also { pendingWrites[key] = value }

    override fun putLong(key: String, value: Long): PrefWriter = also { pendingWrites[key] = value }

    override fun putBool(key: String, value: Boolean): PrefWriter = also { pendingWrites[key] = value }

    override fun putStringSet(key: String, value: Set<String>): PrefWriter = also {
        pendingWrites[key] = value.toSet()
    }

    override fun apply() {
        values.putAll(pendingWrites)
        pendingWrites.clear()
    }

    /** 테스트에서 저장된 원값을 직접 확인할 때 */
    fun raw(key: String): Any? = values[key]
}
