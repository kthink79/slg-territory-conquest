package com.game.slg

import com.game.slg.core.hero.HeroRoster
import com.game.slg.core.hero.TournamentEngine
import com.game.slg.core.hero.TournamentSide
import com.game.slg.core.region.SeasonEventEngine
import com.game.slg.core.region.SeasonEventKind
import com.game.slg.ui.GameStage
import com.game.slg.ui.SlgGameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.12.0 — ① 절기별 랜덤 이벤트 ② 천하제일 영웅 비무대회.
 *
 * 사용자 요청(2026-11-29)을 순수 엔진과 뷰모델 양쪽에서 검증한다.
 */
class V012SeasonEventAndTournamentTest {

    // ── ① 절기 이벤트 엔진 ─────────────────────────────────────────

    @Test
    fun `같은 시드와 같은 절기면 이벤트 결과가 같다`() {
        for (turn in 1..24) {
            val first = SeasonEventEngine.roll(seasonTurn = turn, seed = 4242L, seasonName = "봄")
            val second = SeasonEventEngine.roll(seasonTurn = turn, seed = 4242L, seasonName = "봄")
            assertEquals("절기 $turn", first?.kind, second?.kind)
        }
    }

    @Test
    fun `절기가 바뀔 때 확률만큼 이벤트가 붙는다`() {
        val rolls = (1..60).map { turn ->
            SeasonEventEngine.roll(seasonTurn = turn, seed = 20261129L)
        }
        val fired = rolls.filterNotNull()
        assertTrue("이벤트가 한 번도 안 붙었다", fired.isNotEmpty())
        assertTrue("이벤트가 매번 붙는다", fired.size < rolls.size)
        // 붙은 이벤트의 계절 이름·남은 절기가 채워진다
        fired.forEach { event ->
            assertEquals(SeasonEventEngine.durationOf(event.kind), event.remainingTurns)
            assertTrue(event.headline.isNotBlank())
            assertTrue(event.detail.isNotBlank())
        }
    }

    @Test
    fun `직전 이벤트와 같은 종류가 연달아 나오지 않는다`() {
        var previous: com.game.slg.core.region.SeasonEvent? = null
        repeat(40) { index ->
            val next = SeasonEventEngine.roll(
                seasonTurn = index + 1,
                seed = 777L,
                previous = previous
            )
            if (next != null) {
                if (previous != null) assertNotEquals(previous!!.kind, next.kind)
                previous = next
            }
        }
    }

    @Test
    fun `혹한기는 행군 페널티, 대풍년은 식량 보너스를 준다`() {
        val cold = SeasonEventKind.COLD_SNAP
        val harvest = SeasonEventKind.GREAT_HARVEST
        assertTrue(SeasonEventEngine.effectsOf(cold).combatPercent < 0)
        assertTrue(SeasonEventEngine.effectsOf(cold).foodPercent < 0)
        assertTrue(SeasonEventEngine.effectsOf(harvest).foodPercent > 0)
        assertTrue(SeasonEventEngine.effectsOf(harvest).goldPercent > 0)
        // 황금 상단은 자금 + 연구 할인
        assertTrue(SeasonEventEngine.effectsOf(SeasonEventKind.GOLDEN_CARAVAN).goldPercent > 0)
        assertTrue(SeasonEventEngine.effectsOf(SeasonEventKind.GOLDEN_CARAVAN).researchDiscountPercent > 0)
    }

    @Test
    fun `보너스 계산은 수입에 비례하고 음수 효과도 반영된다`() {
        val harvest = com.game.slg.core.region.SeasonEvent(SeasonEventKind.GREAT_HARVEST, seasonTurn = 3)
        val cold = com.game.slg.core.region.SeasonEvent(SeasonEventKind.COLD_SNAP, seasonTurn = 4, remainingTurns = 2)

        assertEquals(400, SeasonEventEngine.foodBonus(harvest, 1_000))
        assertEquals(150, SeasonEventEngine.goldBonus(harvest, 1_000))
        assertEquals(-200, SeasonEventEngine.foodBonus(cold, 1_000))
        assertEquals(-15, SeasonEventEngine.combatPercent(cold))
        assertEquals(0, SeasonEventEngine.combatPercent(null))
        assertEquals(0, SeasonEventEngine.goldBonus(null, 1_000))
    }

    @Test
    fun `이벤트는 절기가 바뀌면 한 칸 줄고 끝나면 사라진다`() {
        val cold = com.game.slg.core.region.SeasonEvent(
            SeasonEventKind.COLD_SNAP,
            seasonTurn = 1,
            remainingTurns = 2
        )
        val once = SeasonEventEngine.tick(cold)
        assertNotNull(once)
        assertEquals(1, once!!.remainingTurns)
        assertNull(SeasonEventEngine.tick(once))
        assertNull(SeasonEventEngine.tick(null))
    }

    @Test
    fun `뷰모델은 절기를 넘기면 이벤트를 붙이고 기록을 남긴다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)

        repeat(12) { vm.advanceSeason() }

        val state = vm.uiState.value
        assertTrue("절기 이벤트 기록이 없다", state.seasonEventLog.isNotEmpty())
        assertTrue(
            "이벤트 기록 문구",
            state.seasonEventLog.all { it.startsWith("[절기 이벤트]") }
        )
        assertTrue(state.seasonEventLog.size <= 4)
    }

    @Test
    fun `이벤트가 붙은 절기에는 상태 배지가 보인다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        repeat(12) { vm.advanceSeason() }

        val state = vm.uiState.value
        val event = state.seasonEvent
        assertNotNull("12절기 안에 이벤트가 한 번도 안 붙었다", event)
        val badge = state.seasonEventBadge
        assertNotNull(badge)
        assertTrue(badge!!.contains(event!!.kind.title))
    }

    // ── ② 비무대회 엔진 ────────────────────────────────────────────

    @Test
    fun `8강 토너먼트는 8명이 4-2-1 경기를 치러 우승자를 낸다`() {
        val ours = HeroRoster.ALL.take(3)
        val result = TournamentEngine.run(ourHeroes = ours, seed = 12345L)

        assertEquals(TournamentEngine.BRACKET_SIZE, result.fighters.size)
        assertEquals(listOf(4, 2, 1), result.rounds.map { it.duels.size })
        assertEquals(listOf("8강", "4강", "결승"), result.rounds.map { it.label })
        assertEquals(3, result.fighters.count { it.side == TournamentSide.OUR })
        assertEquals(5, result.fighters.count { it.side == TournamentSide.RIVAL })
        // 우승자는 반드시 출전자 중 한 명이고 결승 승자다
        val final = result.rounds.last().duels.single()
        assertEquals(final.winnerName, result.champion.name)
        assertTrue(result.fighters.any { it.name == result.champion.name })
    }

    @Test
    fun `같은 시드와 대표면 대회 결과가 같다`() {
        val ours = HeroRoster.ALL.take(3)
        val first = TournamentEngine.run(ours, seed = 99L)
        val second = TournamentEngine.run(ours, seed = 99L)

        assertEquals(first.champion.name, second.champion.name)
        assertEquals(
            first.rounds.flatMap { round -> round.duels.map { it.winnerName } },
            second.rounds.flatMap { round -> round.duels.map { it.winnerName } }
        )
    }

    @Test
    fun `타 세력 출전자는 우리 영웅을 뺀 서로 다른 영웅 5명이다`() {
        val ours = HeroRoster.ALL.take(3).map { it.id }.toSet()
        val rivals = TournamentEngine.rivalSeeds(seed = 424242L, excludeIds = ours)

        assertEquals(5, rivals.size)
        assertEquals(5, rivals.map { it.id }.distinct().size)
        assertTrue(rivals.none { it.id in ours })
    }

    @Test
    fun `보상은 우리 대표의 최종 성적에 따라 달라진다`() {
        val champion = TournamentEngine.rewardFor(TournamentSide.OUR, ourRoundIndex = 2)
        val finalist = TournamentEngine.rewardFor(TournamentSide.RIVAL, ourRoundIndex = 2)
        val quarter = TournamentEngine.rewardFor(TournamentSide.RIVAL, ourRoundIndex = 0)
        val absent = TournamentEngine.rewardFor(TournamentSide.RIVAL, ourRoundIndex = -1)

        assertTrue(champion.prestige > finalist.prestige)
        assertTrue(finalist.gold > quarter.gold)
        assertTrue(quarter.gold > absent.gold)
        assertEquals(1500, champion.gold)
    }

    @Test
    fun `전투력은 작전 능력치와 등급을 반영한다`() {
        val strong = HeroRoster.ALL.maxByOrNull { TournamentEngine.powerOf(it) }!!
        val weak = HeroRoster.ALL.minByOrNull { TournamentEngine.powerOf(it) }!!

        assertTrue(TournamentEngine.powerOf(strong) > TournamentEngine.powerOf(weak))
        val recommended = TournamentEngine.recommendedRepresentatives(HeroRoster.ALL)
        assertEquals(3, recommended.size)
        assertEquals(strong.id, recommended.first().id)
    }

    // ── ② 비무대회 — 뷰모델 ────────────────────────────────────────

    @Test
    fun `추천 3명을 앉히고 출전하면 출전비가 빠지고 보상이 들어온다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        vm.autoPickTournamentEntries()
        assertEquals(3, vm.uiState.value.tournament.entries.size)
        assertTrue(vm.uiState.value.tournament.ready)

        val goldBefore = vm.uiState.value.gold
        vm.runTournament()
        val state = vm.uiState.value
        val result = state.tournament.result
        assertNotNull("대회 결과가 없다", result)
        assertEquals(goldBefore - TournamentEngine.ENTRY_FEE + result!!.rewardGold, state.gold)
        assertEquals(state.seasonTurn, state.tournament.lastTurn)
        assertTrue(state.log.any { it.contains("천하제일") })
        assertTrue(state.tournament.message!!.contains("천하제일"))
    }

    @Test
    fun `같은 절기에는 두 번 출전할 수 없다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        vm.autoPickTournamentEntries()
        vm.runTournament()
        val goldAfterFirst = vm.uiState.value.gold

        vm.runTournament()

        assertEquals(goldAfterFirst, vm.uiState.value.gold)
        assertTrue(vm.uiState.value.tournament.message!!.contains("이미 출전"))
    }

    @Test
    fun `대표가 3명이 아니면 출전할 수 없다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        val heroId = vm.uiState.value.heroes.ownedHeroes.first().id
        vm.toggleTournamentEntry(heroId)
        assertEquals(1, vm.uiState.value.tournament.entries.size)
        val goldBefore = vm.uiState.value.gold

        vm.runTournament()

        assertEquals(goldBefore, vm.uiState.value.gold)
        assertNull(vm.uiState.value.tournament.result)
        assertTrue(vm.uiState.value.tournament.message!!.contains("대표 3명"))
    }

    @Test
    fun `대표는 토글되고 3명을 넘으면 가장 오래된 대표가 밀려난다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        val heroes = vm.uiState.value.heroes.ownedHeroes
        assertTrue(heroes.size >= 3)

        vm.toggleTournamentEntry(heroes[0].id)
        vm.toggleTournamentEntry(heroes[1].id)
        vm.toggleTournamentEntry(heroes[2].id)
        assertEquals(listOf(heroes[0].id, heroes[1].id, heroes[2].id), vm.uiState.value.tournament.entries)

        vm.toggleTournamentEntry(heroes[0].id)
        assertEquals(listOf(heroes[1].id, heroes[2].id), vm.uiState.value.tournament.entries)

        vm.toggleTournamentEntry(heroes[0].id)
        assertEquals(listOf(heroes[1].id, heroes[2].id, heroes[0].id), vm.uiState.value.tournament.entries)
    }

    @Test
    fun `절기가 바뀌면 다시 출전할 수 있다`() {
        val vm = SlgGameViewModel()
        vm.chooseLord(vm.uiState.value.lords.first().id)
        vm.autoPickTournamentEntries()
        vm.runTournament()
        val goldAfterFirst = vm.uiState.value.gold

        vm.advanceSeason()
        vm.runTournament()

        assertNotEquals(goldAfterFirst, vm.uiState.value.gold)
        assertEquals(GameStage.PLAY, vm.uiState.value.stage)
        assertFalse(vm.uiState.value.tournament.message.isNullOrBlank())
    }

    @Test
    fun `비무 탭은 영웅 탭 상단에 세 번째로 붙는다`() {
        assertEquals(
            listOf("배치", "영입", "비무"),
            com.game.slg.ui.HeroTab.entries.map { it.label }
        )
        assertEquals(3, com.game.slg.ui.HeroTab.entries.size)
        assertEquals("🏆", com.game.slg.ui.HeroTab.TOURNAMENT.icon)
    }
}
