package com.game.slg.core.hero

/**
 * 천하제일 영웅 비무대회 — 《단일 연방의 황혼》 v0.12.0
 *
 * 사용자 요청(2026-11-29):
 *  *"보유 영웅 중 대표 3명을 출전시켜 타 세력 영웅과 1:1 토너먼트를 치르는 이벤트 화면/로직을 추가해줘."*
 *
 * 규칙
 *  · 우리 대표 3명 + 타 세력 영웅 5명 = 8강 단일 토너먼트(8강 → 4강 → 결승, 총 7경기).
 *  · 타 세력 영웅은 303명 로스터에서 우리가 보유하지 않은 영웅 중 시드로 결정적으로 뽑는다.
 *  · 대진은 시드로 섞되, 우리 대표가 한쪽에 몰리지 않게 8칸에 고르게 배치한다.
 *  · 1:1 승부는 [powerOf] 전투력 + 시드 난수(±10)로 정해진다 — 같은 시드·같은 대표면 결과가 같다.
 *  · 보상은 우리 대표의 최종 성적(결승 진출·4강·8강)에 따라 명성·자금·호감도로 나뉜다.
 *
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 검증한다.
 */

/** 토너먼트 진영 */
enum class TournamentSide(val label: String) {
    OUR("우리 연방", ),
    RIVAL("타 세력")
}

/** 출전자 1명 */
data class TournamentFighter(
    val heroId: String,
    val name: String,
    val title: String,
    val side: TournamentSide,
    val gradeLabel: String,
    val power: Int,
    /** 타 세력 영웅의 소속 표기 — "하북 상단 연합" 처럼 화면에 보인다 */
    val factionName: String = ""
)

/** 1:1 경기 1건 */
data class TournamentDuel(
    val roundIndex: Int,
    val roundLabel: String,
    val leftName: String,
    val rightName: String,
    val leftSide: TournamentSide,
    val rightSide: TournamentSide,
    val leftPower: Int,
    val rightPower: Int,
    val winnerName: String,
    val winnerSide: TournamentSide
) {
    val ourWin: Boolean get() = winnerSide == TournamentSide.OUR

    /** "89 : 74" — 점수판 한 줄 */
    val scoreLabel: String get() = "$leftPower : $rightPower"

    /** "우리 승" / "적 승" */
    val verdictLabel: String get() = if (ourWin) "우리 승" else "타 세력 승"
}

/** 한 라운드 — 보통 4경기(8강) → 2경기(4강) → 1경기(결승) */
data class TournamentRound(
    val index: Int,
    val label: String,
    val duels: List<TournamentDuel>
) {
    val ourWins: Int get() = duels.count { it.ourWin }
}

/** 대회 결과 전체 */
data class TournamentResult(
    val fighters: List<TournamentFighter>,
    val rounds: List<TournamentRound>,
    val champion: TournamentFighter,
    /** 우리 대표 중 가장 멀리 간 사람 */
    val ourBest: TournamentFighter?,
    /** "결승 진출" · "4강" · "8강" · "출전 없음" */
    val ourBestRoundLabel: String,
    val rewardGold: Int,
    val rewardPrestige: Int,
    val rewardAffinity: Int
) {
    val championIsOurs: Boolean get() = champion.side == TournamentSide.OUR

    val headline: String
        get() = when {
            championIsOurs -> "🏆 천하제일 영웅 — ${champion.name}! 우리 연방이 패권을 차지했습니다."
            ourBest == null -> "🏆 천하제일 영웅 — ${champion.name} (타 세력). 다음 대회에서 설욕하십시오."
            else -> "🏆 천하제일 영웅 — ${champion.name} (타 세력). 우리 대표 ${ourBest.name}은(는) ${ourBestRoundLabel}에서 멈췄습니다."
        }

    /** 결과 카드에 보이는 보상 한 줄 */
    val rewardLabel: String
        get() = "💰 +${"%,d".format(rewardGold)}G · ⭐ 명성 +$rewardPrestige · ❤ 호감도 +$rewardAffinity"
}

object TournamentEngine {

    /** 출전비 (G) */
    const val ENTRY_FEE: Int = 400

    /** 우리 대표 수 */
    const val REPRESENTATIVES: Int = 3

    /** 대진 크기 — 8강 */
    const val BRACKET_SIZE: Int = 8

    /** 타 세력 출전자 수 */
    const val RIVALS: Int = BRACKET_SIZE - REPRESENTATIVES

    /** 결승·4강·8강 라벨 */
    private val ROUND_LABELS = listOf("8강", "4강", "결승")

    /** 타 세력 영웅 소속 이름 — 화면에 보이는 세력 표기 */
    private val RIVAL_FACTIONS = listOf(
        "하북 상단 연합",
        "남해 무림맹",
        "서역 표국",
        "중원 절도사",
        "동해 수군",
        "관서 기병단",
        "강남 상회"
    )

    /**
     * 영웅 1명의 비무 전투력 — 작전 능력치를 가장 크게 보고,
     * 등급과 전체 능력치·외교(기세)를 더한다.
     */
    fun powerOf(hero: Hero): Int =
        hero.stats.ops * 2 + hero.stats.total / 2 + hero.grade.rank * 12 + hero.stats.diplomacy / 4

    /** 보유 영웅 중 전투력 상위 n명 — 대표 추천 */
    fun recommendedRepresentatives(heroes: List<Hero>, count: Int = REPRESENTATIVES): List<Hero> =
        heroes.sortedWith(
            compareByDescending<Hero> { powerOf(it) }.thenBy { it.name }
        ).take(count)

    /**
     * 타 세력 출전자 뽑기 — 우리가 보유하지 않은 영웅 중에서 시드로 결정적으로 고른다.
     * 같은 시드·같은 제외 목록이면 항상 같은 5명이 나온다.
     */
    fun rivalSeeds(seed: Long, excludeIds: Set<String>, count: Int = RIVALS): List<Hero> {
        val pool = HeroRoster.ALL.filterNot { it.id in excludeIds }
        if (pool.isEmpty()) return emptyList()
        val picked = LinkedHashSet<Hero>()
        var cursor = Math.floorMod(seed, pool.size.toLong()).toInt()
        var step = 1 + Math.floorMod(seed / 7L, (pool.size - 1).coerceAtLeast(1).toLong()).toInt()
        var guard = 0
        while (picked.size < count && guard < pool.size * 4) {
            picked += pool[cursor % pool.size]
            cursor = (cursor + step) % pool.size
            guard++
        }
        // 서로 다른 인덱스가 겹쳐 덜 채워졌다면 앞에서부터 채운다
        var i = 0
        while (picked.size < count && i < pool.size) {
            picked += pool[i]
            i++
        }
        return picked.toList()
    }

    /**
     * 대회를 연다.
     *
     * @param ourHeroes 우리 대표 (최대 [REPRESENTATIVES]명 — 넘치면 전투력 상위만 쓴다)
     * @param seed 지역·절기에서 만든 시드
     * @param excludeIds 타 세력 후보에서 뺄 영웅 id (보유 영웅)
     */
    fun run(
        ourHeroes: List<Hero>,
        seed: Long,
        excludeIds: Set<String> = ourHeroes.map { it.id }.toSet()
    ): TournamentResult {
        val ours = ourHeroes
            .sortedWith(compareByDescending<Hero> { powerOf(it) }.thenBy { it.name })
            .take(REPRESENTATIVES)
            .map { hero ->
                TournamentFighter(
                    heroId = hero.id,
                    name = hero.name,
                    title = hero.title,
                    side = TournamentSide.OUR,
                    gradeLabel = hero.grade.label,
                    power = powerOf(hero)
                )
            }
        val rivals = rivalSeeds(seed, excludeIds + ours.map { it.heroId }.toSet())
            .mapIndexed { index, hero ->
                TournamentFighter(
                    heroId = hero.id,
                    name = hero.name,
                    title = hero.title,
                    side = TournamentSide.RIVAL,
                    gradeLabel = hero.grade.label,
                    power = powerOf(hero),
                    factionName = RIVAL_FACTIONS[Math.floorMod(seed + index, RIVAL_FACTIONS.size.toLong()).toInt()]
                )
            }
        // 8강 대진 — 우리 대표를 0·3·6번 칸에 고르게 앉히고 나머지 칸에 타 세력 영웅을 채운다
        val bracket = MutableList<TournamentFighter?>(BRACKET_SIZE) { null }
        val ourSlots = listOf(0, 3, 6)
        ours.forEachIndexed { index, fighter ->
            if (index < ourSlots.size) bracket[ourSlots[index]] = fighter
        }
        var rivalCursor = 0
        for (slot in bracket.indices) {
            if (bracket[slot] == null && rivalCursor < rivals.size) {
                bracket[slot] = rivals[rivalCursor]
                rivalCursor++
            }
        }
        // 타 세력이 모자라면 남은 칸은 우리 대표로 채운다(최소 2명은 있어야 대회가 성립)
        for (slot in bracket.indices) {
            if (bracket[slot] == null && ours.isNotEmpty()) {
                bracket[slot] = ours[slot % ours.size]
            }
        }
        val entrants = bracket.filterNotNull()
        val rounds = mutableListOf<TournamentRound>()
        var current: List<TournamentFighter> = entrants
        var roundIndex = 0
        while (current.size > 1) {
            val label = ROUND_LABELS.getOrElse(roundIndex) { "${current.size}강" }
            val duels = mutableListOf<TournamentDuel>()
            val winners = mutableListOf<TournamentFighter>()
            current.chunked(2).forEachIndexed { pairIndex, pair ->
                if (pair.size < 2) {
                    winners += pair[0]
                    return@forEachIndexed
                }
                val left = pair[0]
                val right = pair[1]
                val leftScore = left.power + variance(seed, roundIndex, pairIndex, left.heroId, left.side)
                val rightScore = right.power + variance(seed, roundIndex, pairIndex, right.heroId, right.side)
                val winner = if (leftScore >= rightScore) left else right
                duels += TournamentDuel(
                    roundIndex = roundIndex,
                    roundLabel = label,
                    leftName = left.name,
                    rightName = right.name,
                    leftSide = left.side,
                    rightSide = right.side,
                    leftPower = leftScore,
                    rightPower = rightScore,
                    winnerName = winner.name,
                    winnerSide = winner.side
                )
                winners += winner
            }
            rounds += TournamentRound(index = roundIndex, label = label, duels = duels)
            current = winners
            roundIndex++
        }
        val champion = current.firstOrNull() ?: entrants.first()
        val best = bestOfOurs(entrants, rounds)
        val reward = rewardFor(champion.side, best?.second ?: -1)
        return TournamentResult(
            fighters = entrants,
            rounds = rounds,
            champion = champion,
            ourBest = best?.first,
            ourBestRoundLabel = best?.let { ROUND_LABELS.getOrElse(it.second) { "8강" } } ?: "출전 없음",
            rewardGold = reward.gold,
            rewardPrestige = reward.prestige,
            rewardAffinity = reward.affinity
        )
    }

    /** 우리 대표가 도달한 최고 라운드 — (출전자, 도달 라운드 인덱스) */
    private fun bestOfOurs(
        entrants: List<TournamentFighter>,
        rounds: List<TournamentRound>
    ): Pair<TournamentFighter, Int>? {
        var best: Pair<TournamentFighter, Int>? = null
        entrants.filter { it.side == TournamentSide.OUR }.forEach { fighter ->
            var reached = 0
            rounds.forEach { round ->
                val duel = round.duels.firstOrNull {
                    (it.leftName == fighter.name && it.leftSide == fighter.side) ||
                        (it.rightName == fighter.name && it.rightSide == fighter.side)
                } ?: return@forEach
                val won = duel.winnerName == fighter.name && duel.winnerSide == fighter.side
                if (won) reached = round.index + 1 else reached = round.index
                if (!won) return@forEach
            }
            if (best == null || reached > best!!.second) best = fighter to reached
        }
        return best
    }

    /** 보상 — 결승(2) 우승 · 4강(1) · 8강(0) */
    fun rewardFor(championSide: TournamentSide, ourRoundIndex: Int): TournamentReward = when {
        championSide == TournamentSide.OUR -> TournamentReward(gold = 1500, prestige = 14, affinity = 12)
        ourRoundIndex >= 2 -> TournamentReward(gold = 900, prestige = 8, affinity = 6)
        ourRoundIndex == 1 -> TournamentReward(gold = 500, prestige = 4, affinity = 3)
        ourRoundIndex == 0 -> TournamentReward(gold = 250, prestige = 2, affinity = 1)
        else -> TournamentReward(gold = 150, prestige = 1, affinity = 0)
    }

    /** 시드 난수 — 경기마다 -6 ~ +6 점 */
    private fun variance(seed: Long, round: Int, pair: Int, heroId: String, side: TournamentSide): Int {
        var x = seed xor (round * 131L) xor (pair * 17L) xor heroId.hashCode().toLong()
        if (side == TournamentSide.OUR) x += 0x9E3779B9L
        x = (x xor (x ushr 27)) * -0x3b314601e57a13adL
        x = x xor (x ushr 31)
        return (Math.floorMod(x, 13L)).toInt() - 6
    }
}

/** 대회 보상 묶음 */
data class TournamentReward(
    val gold: Int,
    val prestige: Int,
    val affinity: Int
)
