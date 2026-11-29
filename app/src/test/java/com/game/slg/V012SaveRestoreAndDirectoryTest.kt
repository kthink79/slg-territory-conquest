package com.game.slg

import com.game.slg.core.hero.HeroDirectory
import com.game.slg.core.hero.HeroGrade
import com.game.slg.core.hero.HeroQuery
import com.game.slg.core.hero.HeroRole
import com.game.slg.core.hero.HeroRoster
import com.game.slg.core.hero.HeroSortOption
import com.game.slg.core.map.ThreatCandidate
import com.game.slg.core.map.ThreatLevel
import com.game.slg.core.map.ThreatSummaryEngine
import com.game.slg.core.region.AiLordGenerator
import com.game.slg.core.region.LeaderDirectory
import com.game.slg.core.region.LeaderQuery
import com.game.slg.core.region.LeaderSortOption
import com.game.slg.core.region.LeaderStatus
import com.game.slg.core.region.RegionCatalog
import com.game.slg.core.region.RegionLeaderInfo
import com.game.slg.core.save.CampaignPrefs
import com.game.slg.core.save.CampaignSave
import com.game.slg.core.save.InMemoryCampaignStore
import com.game.slg.core.save.InMemoryPrefStore
import com.game.slg.ui.GameStage
import com.game.slg.ui.LordDirectoryFilter
import com.game.slg.ui.LordQuery
import com.game.slg.ui.LordSort
import com.game.slg.ui.PortraitDecode
import com.game.slg.ui.SlgGameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.12.0 — ③ 저장·재개 버그 수정(절기 주기·자동 진행·AI 대행·오프라인 경과)
 * ④ 영웅·리더 명부 검색·필터 ⑤ 지도 인접 위협 요약 ⑥ 초상화 축소 디코드.
 */
class V012SaveRestoreAndDirectoryTest {

    private val region = RegionCatalog.defaultRegion()
    private val lordId: String = AiLordGenerator.generate(region).first().id

    // ── ③ 저장 코덱 — 네 필드가 실제로 오간다 ──────────────────────

    @Test
    fun `저장 코덱은 절기 주기·자동 진행·AI 대행·마지막 시계를 함께 기록한다`() {
        val prefs = InMemoryPrefStore()
        val save = CampaignSave(
            regionCode = region.code,
            lordId = lordId,
            level = 4,
            xp = 160,
            gold = 1_500,
            food = 2_000,
            troops = 800,
            morale = 70,
            prestige = 62,
            facilities = setOf("COMMAND_CENTER"),
            researchedTechs = setOf("ADMIN_1"),
            alliedTerritories = 2,
            seasonTurn = 9,
            lastTickMillis = 1_700_000_000_000L,
            seasonMinutes = 180,
            autoAdvance = false,
            aiAutopilot = false
        )

        CampaignPrefs.save(prefs, save)
        val loaded = CampaignPrefs.load(prefs)

        assertNotNull(loaded)
        assertEquals(1_700_000_000_000L, loaded!!.lastTickMillis)
        assertEquals(180, loaded.seasonMinutes)
        assertFalse(loaded.autoAdvance)
        assertFalse(loaded.aiAutopilot)
        assertEquals(region.code, loaded.regionCode)
        assertEquals(lordId, loaded.lordId)
        assertEquals(9, loaded.seasonTurn)
        // 키 이름은 기존 저장과 호환된다
        assertEquals(1_700_000_000_000L, prefs.raw("last_tick_millis"))
        assertEquals(180, prefs.raw("season_minutes"))
        assertEquals(false, prefs.raw("auto_advance"))
        assertEquals(false, prefs.raw("ai_autopilot"))
    }

    @Test
    fun `저장값이 없을 때는 기본 절기 설정을 쓴다`() {
        val prefs = InMemoryPrefStore()
        CampaignPrefs.save(
            prefs,
            CampaignSave(regionCode = region.code, lordId = lordId, level = 1, xp = 0, gold = 250, food = 300, troops = 100, morale = 60, prestige = 40)
        )

        val loaded = CampaignPrefs.load(prefs)!!

        assertEquals(0L, loaded.lastTickMillis)
        assertEquals(30, loaded.seasonMinutes)
        assertTrue(loaded.autoAdvance)
        assertTrue(loaded.aiAutopilot)
    }

    @Test
    fun `지역이나 리더가 없으면 저장값을 읽지 않는다`() {
        assertNull(CampaignPrefs.load(InMemoryPrefStore()))
    }

    // ── ③ 재개 — 시계가 되살아나 미접속 경과를 따라잡는다 ──────────

    @Test
    fun `앱을 다시 열면 절기 주기와 자동 진행 설정이 그대로 살아난다`() {
        val save = CampaignSave(
            regionCode = region.code,
            lordId = lordId,
            level = 3,
            xp = 40,
            gold = 900,
            food = 800,
            troops = 500,
            morale = 60,
            prestige = 50,
            lastTickMillis = 1_700_000_000_000L,
            seasonMinutes = 60,
            autoAdvance = false,
            aiAutopilot = false
        )
        val vm = SlgGameViewModel(store = InMemoryCampaignStore(introSeen = true, save = save))
        val state = vm.uiState.value

        assertEquals(GameStage.PLAY, state.stage)
        assertEquals(60, state.clock.seasonMinutes)
        assertEquals(1_700_000_000_000L, state.clock.lastTickMillis)
        assertFalse(state.clock.autoAdvance)
        assertFalse(state.clock.aiAutopilot)
    }

    @Test
    fun `재개 직후 미접속 경과만큼 절기를 따라잡는다`() {
        val now = 1_700_000_000_000L
        val save = CampaignSave(
            regionCode = region.code,
            lordId = lordId,
            level = 3,
            xp = 40,
            gold = 900,
            food = 800,
            troops = 500,
            morale = 60,
            prestige = 50,
            seasonTurn = 5,
            lastTickMillis = now,
            seasonMinutes = 30,
            autoAdvance = true,
            aiAutopilot = true
        )
        val vm = SlgGameViewModel(store = InMemoryCampaignStore(introSeen = true, save = save))
        val before = vm.uiState.value

        // 두 시간 반 = 5절기 — 저장된 시계가 없으면(옛 버그) 0 이 된다
        vm.tickRealTime(now + 150L * 60_000L)
        val after = vm.uiState.value

        assertEquals(5, after.seasonTurn - before.seasonTurn)
        assertTrue("미접속 AI 대행 리포트가 없다", after.offlineReport != null)
        assertTrue(after.localNotification != null)
        assertNotNull(after.clock.lastTickMillis)
    }

    @Test
    fun `자동 진행이 꺼진 저장을 열면 시간이 흘러도 절기가 넘어가지 않는다`() {
        val now = 1_700_000_000_000L
        val save = CampaignSave(
            regionCode = region.code,
            lordId = lordId,
            level = 3,
            xp = 40,
            gold = 900,
            food = 800,
            troops = 500,
            morale = 60,
            prestige = 50,
            seasonTurn = 5,
            lastTickMillis = now,
            seasonMinutes = 30,
            autoAdvance = false,
            aiAutopilot = true
        )
        val vm = SlgGameViewModel(store = InMemoryCampaignStore(introSeen = true, save = save))
        val before = vm.uiState.value

        vm.tickRealTime(now + 150L * 60_000L)

        assertEquals(before.seasonTurn, vm.uiState.value.seasonTurn)
    }

    // ── ④ 영웅 명부 검색·필터 ─────────────────────────────────────

    @Test
    fun `이름으로 영웅을 찾는다`() {
        val hero = HeroRoster.ALL.first()
        val found = HeroDirectory.search(HeroRoster.ALL, HeroQuery(text = hero.name))

        assertTrue(found.any { it.id == hero.id })
        // 띄어쓰기로 나눠도 찾는다
        val tokens = hero.name.chunked(1).joinToString(" ")
        assertTrue(HeroDirectory.search(HeroRoster.ALL, HeroQuery(text = tokens)).any { it.id == hero.id })
    }

    @Test
    fun `역할·등급 필터와 정렬이 함께 걸린다`() {
        val query = HeroQuery(role = HeroRole.ADMIN, grade = HeroGrade.SSR, sort = HeroSortOption.NAME)
        val result = HeroDirectory.search(HeroRoster.ALL, query)

        assertTrue(result.isNotEmpty())
        assertTrue(result.all { it.role == HeroRole.ADMIN && it.grade == HeroGrade.SSR })
        assertEquals(result.map { it.name }.sorted(), result.map { it.name })
    }

    @Test
    fun `없는 이름은 결과가 비고 검색어는 앞뒤 공백을 지운다`() {
        assertEquals(emptyList<Any>(), HeroDirectory.search(HeroRoster.ALL, HeroQuery(text = "없는영웅이름zzz")))
        assertEquals("한서연", HeroDirectory.normalize("  한서연 "))
        assertTrue(HeroDirectory.matches(HeroRoster.ALL.first(), "   "))
    }

    @Test
    fun `보유 여부로 거른다`() {
        val owned = HeroRoster.ALL.take(3).map { it.id }.toSet()
        val result = HeroDirectory.search(
            heroes = HeroRoster.ALL,
            query = HeroQuery(ownedOnly = true),
            ownedOf = { it in owned }
        )

        assertEquals(3, result.size)
        assertTrue(result.all { it.id in owned })
    }

    // ── ④ 리더 명부 검색·필터 ─────────────────────────────────────

    private fun leader(
        id: String,
        name: String,
        stronghold: String,
        troops: Int,
        status: LeaderStatus = LeaderStatus.INDEPENDENT
    ) = RegionLeaderInfo(
        id = id,
        name = name,
        stronghold = stronghold,
        traitLabel = "균형",
        traitIcon = "⚖",
        troops = troops,
        gold = 100,
        food = 100,
        prestige = 50,
        status = status
    )

    @Test
    fun `리더 명부를 이름·거점으로 찾고 관계로 거른다`() {
        val leaders = listOf(
            leader("a", "김철수", "탕정면", 900, LeaderStatus.DIRECT),
            leader("b", "이영희", "배방읍", 1_500),
            leader("c", "박민수", "탕정면", 400, LeaderStatus.MERGED)
        )

        assertEquals(listOf("a"), LeaderDirectory.search(leaders, LeaderQuery(text = "김철수")).map { it.id })
        assertEquals(setOf("a", "c"), LeaderDirectory.search(leaders, LeaderQuery(text = "탕정")).map { it.id }.toSet())
        assertEquals(listOf("a"), LeaderDirectory.search(leaders, LeaderQuery(oursOnly = true)).map { it.id })
        assertEquals(setOf("a", "b"), LeaderDirectory.search(leaders, LeaderQuery(hideBound = true)).map { it.id }.toSet())
        // 병력순 정렬
        assertEquals(listOf("b", "a", "c"), LeaderDirectory.search(leaders, LeaderQuery()).map { it.id })
        // 관계순 — 우리 연합이 먼저
        assertEquals("a", LeaderDirectory.search(leaders, LeaderQuery(sort = LeaderSortOption.STATUS)).first().id)
    }

    @Test
    fun `같은 지역 리더 명부도 병력순·편입만으로 걸러진다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        val lords = vm.uiState.value.lords.filterNot { it.isPlayer }

        val sorted = LordDirectoryFilter.search(lords, LordQuery(sort = LordSort.POWER))
        assertEquals(sorted.map { it.troops }.sortedDescending(), sorted.map { it.troops })

        val oursOnly = LordDirectoryFilter.search(lords, LordQuery(oursOnly = true))
        assertTrue(oursOnly.all { it.incorporated })
        assertTrue(
            LordDirectoryFilter.summaryLabel(LordQuery(), lords.size, lords.size).contains("${lords.size}/${lords.size}명")
        )
    }

    // ── ⑤ 지도 인접 위협 요약 ─────────────────────────────────────

    @Test
    fun `위협은 병력·관계로 무게를 매겨 큰 순서로 줄인다`() {
        val summary = ThreatSummaryEngine.build(
            homeTroops = 1_000,
            candidates = listOf(
                ThreatCandidate("a", "가", 1_500, "경계"),
                ThreatCandidate("b", "나", 400, "중립"),
                ThreatCandidate("c", "다", 900, "경계", ours = true),
                ThreatCandidate("d", "라", 0, "경계")
            )
        )

        assertEquals(2, summary.entries.size)
        assertEquals("a", summary.entries.first().code)
        // 우리 연합(c)과 병력 0(d)은 빠진다
        assertTrue(summary.entries.none { it.code == "c" || it.code == "d" })
        assertEquals(1_900, summary.totalTroops)
        assertEquals(ThreatLevel.CRITICAL, summary.level)
        assertTrue(summary.headline.contains("위협"))
    }

    @Test
    fun `위협이 없으면 안정으로 표시한다`() {
        val summary = ThreatSummaryEngine.build(homeTroops = 1_000, candidates = emptyList())

        assertTrue(summary.isEmpty)
        assertEquals(ThreatLevel.CALM, summary.level)
        assertEquals(0, summary.ratioPercent)
        assertTrue(summary.headline.contains("없음"))
        assertNull(ThreatSummaryEngine.alertLabel(summary))
    }

    @Test
    fun `가까운 비우호 거점만 위협 후보로 모은다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        val state = vm.uiState.value

        val candidates = state.threatCandidates
        assertTrue(candidates.isNotEmpty())
        assertTrue(candidates.all { it.hop == 1 })
        assertFalse(candidates.any { it.code == state.regionCode })
        // 요약은 우리 본진 병력 전체(정규+용병)를 기준으로 한다
        assertEquals(state.totalTroops, state.adjacentThreats.homeTroops)
    }

    // ── ⑥ 초상화 축소 디코드 ──────────────────────────────────────

    @Test
    fun `표시 크기에 맞는 2의 거듭제곱 배율을 고른다`() {
        // 540×810 원본 → 96dp(×2.75 = 264px) 카드
        assertEquals(2, PortraitDecode.sampleSize(540, 810, 264, 396))
        // 38dp(104px) 카드
        assertEquals(4, PortraitDecode.sampleSize(540, 810, 104, 157))
        // 원본보다 큰 표시 → 축소하지 않는다
        assertEquals(1, PortraitDecode.sampleSize(540, 810, 800, 1_200))
        // 잘못된 값 방어
        assertEquals(1, PortraitDecode.sampleSize(0, 0, 100, 150))
        assertEquals(1, PortraitDecode.sampleSize(540, 810, 0, 0))
    }

    @Test
    fun `축소 디코드는 원본보다 훨씬 적은 메모리를 쓴다`() {
        val source = PortraitDecode.decodedBytes(540, 810, 1)
        val sampled = PortraitDecode.decodedBytes(540, 810, 4)

        assertEquals(540 * 810 * 4, source)
        assertTrue(sampled < source / 10)
        assertEquals(135 to 202, PortraitDecode.decodedSize(540, 810, 4))
        assertEquals("12@4", PortraitDecode.cacheKey(12, 4))
    }
}
