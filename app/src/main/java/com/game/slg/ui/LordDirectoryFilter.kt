package com.game.slg.ui

/**
 * 리더 명부 검색·필터 (화면용) — v0.12.0
 *
 * 「작전 › 지역」의 같은 지역 리더 명부처럼 [LordView] 목록을 걸러 낸다.
 * [RegionLeaderInfo] 를 쓰는 세부맵·의회 명부에는 `core.region.LeaderDirectory` 를 쓴다.
 *
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 검증한다.
 */

/** 리더 정렬 기준 */
enum class LordSort(val label: String) {
    POWER("병력순"),
    NAME("이름순"),
    PRESTIGE("명성순")
}

/** 리더 검색 조건 */
data class LordQuery(
    val text: String = "",
    /** 우리 연합(편입 포함)만 */
    val oursOnly: Boolean = false,
    /** 예속(병합·종속)된 리더 숨기기 */
    val hideBound: Boolean = false,
    val sort: LordSort = LordSort.POWER
)

object LordDirectoryFilter {

    fun matches(lord: LordView, text: String): Boolean {
        val query = text.trim().lowercase()
        if (query.isEmpty()) return true
        val haystack = listOf(
            lord.name,
            lord.stronghold,
            lord.traitLabel,
            lord.arms,
            lord.activity
        ).joinToString(" ").lowercase() + " " + lord.id.lowercase()
        return query.split(' ', '\t').filter { it.isNotBlank() }.all { haystack.contains(it) }
    }

    fun search(lords: List<LordView>, query: LordQuery): List<LordView> {
        val filtered = lords.filter { lord ->
            matches(lord, query.text) &&
                (!query.oursOnly || lord.incorporated || lord.isPlayer) &&
                (!query.hideBound || !lord.isBound)
        }
        return when (query.sort) {
            LordSort.POWER -> filtered.sortedWith(
                compareByDescending<LordView> { it.troops }.thenBy { it.name }
            )
            LordSort.NAME -> filtered.sortedBy { it.name }
            LordSort.PRESTIGE -> filtered.sortedWith(
                compareByDescending<LordView> { it.prestige }.thenBy { it.name }
            )
        }
    }

    /** "병력순 · 12/47명" */
    fun summaryLabel(query: LordQuery, resultCount: Int, totalCount: Int): String = buildList {
        if (query.text.isNotBlank()) add("'${query.text.trim()}'")
        if (query.oursOnly) add("우리 연합")
        if (query.hideBound) add("예속 제외")
        add(query.sort.label)
        add("${resultCount}/${totalCount}명")
    }.joinToString(" · ")
}
