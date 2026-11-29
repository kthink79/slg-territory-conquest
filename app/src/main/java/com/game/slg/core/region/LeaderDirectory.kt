package com.game.slg.core.region

/**
 * 리더 명부 검색·필터 — v0.12.0
 *
 * 「작전 › 지역」·「의회 › 리더」처럼 리더가 수십 명 늘어서는 화면에서
 * 이름·거점으로 찾고, 관계(우리 연합·병합·종속·독립)로 걸러 본다.
 *
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 검증한다.
 */

/** 리더 정렬 기준 */
enum class LeaderSortOption(val label: String) {
    POWER("병력순"),
    GOLD("자금순"),
    NAME("이름순"),
    STATUS("관계순")
}

/** 리더 검색 조건 */
data class LeaderQuery(
    val text: String = "",
    /** 우리 연합(플레이어 포함)만 / 예속(병합·종속)만 / 독립만 — null 이면 전체 */
    val status: LeaderStatus? = null,
    val sort: LeaderSortOption = LeaderSortOption.POWER,
    /** 우리 연합 소속만 보기 */
    val oursOnly: Boolean = false,
    /** 예속된 리더 숨기기 */
    val hideBound: Boolean = false
)

object LeaderDirectory {

    fun normalize(text: String): String = text.trim().lowercase()

    /** 이름·거점·성향·관계 라벨 중 하나라도 검색어를 품으면 참 */
    fun matches(leader: RegionLeaderInfo, text: String): Boolean {
        val query = normalize(text)
        if (query.isEmpty()) return true
        val haystack = normalize(
            listOf(
                leader.name,
                leader.stronghold,
                leader.traitLabel,
                leader.status.label,
                leader.masterName ?: "",
                leader.note
            ).joinToString(" ")
        ) + " " + leader.id.lowercase()
        return query.split(' ', '\t').filter { it.isNotBlank() }.all { haystack.contains(it) }
    }

    fun search(leaders: List<RegionLeaderInfo>, query: LeaderQuery): List<RegionLeaderInfo> {
        val filtered = leaders.filter { leader ->
            matches(leader, query.text) &&
                (query.status == null || leader.status == query.status) &&
                (!query.oursOnly || leader.status.isOurs) &&
                (!query.hideBound || !leader.status.isBound)
        }
        return when (query.sort) {
            LeaderSortOption.POWER -> filtered.sortedWith(
                compareByDescending<RegionLeaderInfo> { it.troops }.thenBy { it.name }
            )
            LeaderSortOption.GOLD -> filtered.sortedWith(
                compareByDescending<RegionLeaderInfo> { it.gold }.thenBy { it.name }
            )
            LeaderSortOption.NAME -> filtered.sortedBy { it.name }
            LeaderSortOption.STATUS -> filtered.sortedWith(
                compareBy<RegionLeaderInfo> { statusRank(it.status) }.thenByDescending { it.troops }
            )
        }
    }

    /** 관계 정렬 순서 — 우리 세력이 먼저, 예속이 다음, 독립이 마지막 */
    private fun statusRank(status: LeaderStatus): Int = when (status) {
        LeaderStatus.PLAYER -> 0
        LeaderStatus.DIRECT -> 1
        LeaderStatus.VASSAL -> 2
        LeaderStatus.AUTONOMOUS -> 3
        LeaderStatus.MERGED -> 4
        LeaderStatus.SUBORDINATED -> 5
        LeaderStatus.INDEPENDENT -> 6
    }

    /** "내정 · 병력순 · 12/48명" */
    fun summaryLabel(query: LeaderQuery, resultCount: Int, totalCount: Int): String = buildList {
        if (query.text.isNotBlank()) add("'${query.text.trim()}'")
        query.status?.let { add(it.label) }
        if (query.oursOnly) add("우리 연합")
        if (query.hideBound) add("예속 제외")
        add("${resultCount}/${totalCount}명")
    }.joinToString(" · ")
}
