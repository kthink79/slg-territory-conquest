package com.game.slg.core.map

/**
 * 지도 인접 위협 요약 — v0.12.0
 *
 * 사용자 요청(2026-11-29):
 *  *"지도 인접 위협 요약 카드를 추가해줘."*
 *
 * 지도에서 바로 옆(hop 1)에 있는데 아직 우리 연합이 아닌 거점이
 * 우리 본진 병력에 비해 얼마나 큰 위협인지 한 카드로 요약한다.
 *
 * · 위협도 = 그 거점 병력 × 관계 가중치 (경계 100% · 중립 80% · 잠김 60% · 우리 0%)
 * · 우리 병력 대비 위협 총합 비율로 단계를 나눈다 — 안정 / 주의 / 압박 / 위협
 *
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 검증한다.
 */

/** 위협 단계 */
enum class ThreatLevel(val label: String, val icon: String, val accentHex: Long) {
    CALM("안정", "🛡", 0xFF81C784),
    WATCH("주의", "👁", 0xFFE2B755),
    PRESSING("압박", "⚔", 0xFFE57373),
    CRITICAL("위협", "🚨", 0xFFD9534F)
}

/** 지도에서 모아 온 인접 거점 1곳 */
data class ThreatCandidate(
    val code: String,
    val name: String,
    val troops: Int,
    /** 지도 관계 라벨 — "경계" · "중립" · "관찰 구역" 등 */
    val relationLabel: String,
    val hop: Int = 1,
    val locked: Boolean = false,
    /** 우리 연합(직할·속국·자치령)으로 들어왔는지 */
    val ours: Boolean = false,
    /** 이번 절기 의회 전쟁 명분이 있는지 */
    val casusBelli: Boolean = false
)

/** 요약 카드에 올라가는 한 줄 */
data class ThreatEntry(
    val code: String,
    val name: String,
    val troops: Int,
    val relationLabel: String,
    val pressure: Int,
    val note: String
) {
    /** 카드 한 줄 — "탑정리 · ⚔ 1,200 · 경계" */
    val label: String get() = "$name · ⚔ ${"%,d".format(troops)} · $relationLabel"
}

/** 인접 위협 요약 전체 */
data class ThreatSummary(
    val entries: List<ThreatEntry>,
    val totalTroops: Int,
    val homeTroops: Int,
    val ratioPercent: Int,
    val level: ThreatLevel
) {
    val isEmpty: Boolean get() = entries.isEmpty()

    /** "⚔ 인접 위협 · 압박 142%" */
    val headline: String
        get() = if (isEmpty) "🛡 인접 위협 없음"
        else "${level.icon} 인접 위협 · ${level.label} $ratioPercent%"

    /** "3곳 · 4,300명 · 우리 3,000명" */
    val detail: String
        get() = if (isEmpty) "바로 옆 거점이 모두 우리 연합입니다."
        else "${entries.size}곳 · ${"%,d".format(totalTroops)}명 · 우리 ${"%,d".format(homeTroops)}명"

    /** 요약 카드 색 */
    val accentHex: Long get() = level.accentHex
}

object ThreatSummaryEngine {

    /** 카드에 올리는 최대 거점 수 */
    const val DEFAULT_LIMIT: Int = 3

    /** 관계 라벨별 위협 가중치 (%) */
    fun weightOf(relationLabel: String, locked: Boolean): Int = when {
        locked -> 60
        relationLabel.contains("경계") || relationLabel.contains("적대") -> 100
        relationLabel.contains("중립") -> 80
        relationLabel.contains("관찰") -> 70
        else -> 75
    }

    /** 위협 단계 경계 — 우리 병력 대비 % */
    fun levelOf(ratioPercent: Int, count: Int): ThreatLevel = when {
        count == 0 -> ThreatLevel.CALM
        ratioPercent >= 180 -> ThreatLevel.CRITICAL
        ratioPercent >= 100 -> ThreatLevel.PRESSING
        ratioPercent >= 50 -> ThreatLevel.WATCH
        else -> ThreatLevel.CALM
    }

    /**
     * 인접 거점들을 위협 순으로 줄여 요약한다.
     *
     * @param homeTroops 우리 본진 병력 (정규 + 용병)
     * @param candidates 지도에서 hop 1 거점 중 우리 연합이 아닌 곳
     */
    fun build(
        homeTroops: Int,
        candidates: List<ThreatCandidate>,
        limit: Int = DEFAULT_LIMIT
    ): ThreatSummary {
        val threats = candidates
            .filter { !it.ours && it.troops > 0 }
            .map { candidate ->
                val pressure = candidate.troops * weightOf(candidate.relationLabel, candidate.locked) / 100
                ThreatEntry(
                    code = candidate.code,
                    name = candidate.name,
                    troops = candidate.troops,
                    relationLabel = candidate.relationLabel,
                    pressure = pressure,
                    note = buildList {
                        if (candidate.locked) add("미개방")
                        if (candidate.casusBelli) add("전쟁 명분")
                        if (candidate.hop > 1) add("${candidate.hop}칸 밖")
                    }.joinToString(" · ").ifBlank { "바로 옆" }
                )
            }
            .sortedWith(
                compareByDescending<ThreatEntry> { it.pressure }
                    .thenByDescending { it.troops }
                    .thenBy { it.name }
            )
        val total = threats.sumOf { it.pressure }
        val home = homeTroops.coerceAtLeast(0)
        val ratio = if (home <= 0) {
            if (total > 0) 999 else 0
        } else {
            (total * 100) / home
        }
        return ThreatSummary(
            entries = threats.take(limit.coerceAtLeast(0)),
            totalTroops = threats.sumOf { it.troops },
            homeTroops = home,
            ratioPercent = ratio.coerceAtMost(999),
            level = levelOf(ratio, threats.size)
        )
    }

    /**
     * 홈 하단 경보 칩에 쓰는 짧은 문구 — 안정 단계면 굳이 띄우지 않는다.
     * 위협이 하나도 없으면 null.
     */
    fun alertLabel(summary: ThreatSummary): String? = when {
        summary.isEmpty -> null
        summary.level == ThreatLevel.CALM -> null
        else -> "${summary.level.icon} 위협 ${summary.entries.size}곳"
    }

    /** 지도 위 카드가 눌렸을 때 열 화면 — 작전 › 지역 */
    const val TARGET_TAB: String = "WAR"
    const val TARGET_SUB: Int = 2
}
