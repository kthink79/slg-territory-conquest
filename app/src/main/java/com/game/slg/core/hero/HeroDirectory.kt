package com.game.slg.core.hero

/**
 * 영웅 명부 검색·필터 — v0.12.0
 *
 * 사용자 요청(2026-11-29):
 *  *"영웅·리더 명부 검색·필터 … 를 추가해줘."*
 *
 * 303명 로스터에서는 이름을 아는 영웅을 찾는 일이 잦다.
 * 화면(Compose)에서 검색어·역할·등급·정렬을 골라 이 순수 함수에 넘긴다.
 *
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 검증한다.
 */

/** 정렬 기준 */
enum class HeroSortOption(val label: String) {
    GRADE("등급순"),
    POWER("전투력순"),
    STAT_TOTAL("능력치순"),
    AFFINITY("호감도순"),
    NAME("이름순")
}

/** 검색 조건 한 묶음 */
data class HeroQuery(
    val text: String = "",
    val role: HeroRole? = null,
    val grade: HeroGrade? = null,
    val sort: HeroSortOption = HeroSortOption.GRADE,
    /** 보유 영웅만 볼지 — null 이면 전체 */
    val ownedOnly: Boolean? = null
) {
    val isEmpty: Boolean
        get() = text.isBlank() && role == null && grade == null && ownedOnly == null
}

object HeroDirectory {

    /** 검색어 정규화 — 앞뒤 공백 제거 + 소문자 */
    fun normalize(text: String): String = text.trim().lowercase()

    /** 이름·직업·특기·출신지 중 하나라도 검색어를 품으면 참 */
    fun matches(hero: Hero, text: String): Boolean {
        val query = normalize(text)
        if (query.isEmpty()) return true
        val tokens = query.split(' ', '\t').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        val haystack = normalize(
            listOf(hero.name, hero.title, hero.specialty, hero.origin, hero.grade.label, hero.role.label)
                .joinToString(" ")
        ) + " " + normalize(hero.id) + " " + hero.number.toString()
        return tokens.all { haystack.contains(it) }
    }

    /** 조건에 맞춰 걸러 내고 정렬한다 */
    fun search(
        heroes: List<Hero>,
        query: HeroQuery,
        ownedOf: (String) -> Boolean = { true },
        affinityOf: (String) -> Int = { 0 }
    ): List<Hero> {
        val filtered = heroes.filter { hero ->
            matches(hero, query.text) &&
                (query.role == null || hero.role == query.role) &&
                (query.grade == null || hero.grade == query.grade) &&
                (query.ownedOnly == null || ownedOf(hero.id) == query.ownedOnly)
        }
        return when (query.sort) {
            HeroSortOption.GRADE -> filtered.sortedWith(
                compareByDescending<Hero> { it.grade.rank }
                    .thenByDescending { TournamentEngine.powerOf(it) }
                    .thenBy { it.name }
            )
            HeroSortOption.POWER -> filtered.sortedWith(
                compareByDescending<Hero> { TournamentEngine.powerOf(it) }.thenBy { it.name }
            )
            HeroSortOption.STAT_TOTAL -> filtered.sortedWith(
                compareByDescending<Hero> { it.stats.total }.thenBy { it.name }
            )
            HeroSortOption.AFFINITY -> filtered.sortedWith(
                compareByDescending<Hero> { affinityOf(it.id) }.thenBy { it.name }
            )
            HeroSortOption.NAME -> filtered.sortedWith(
                compareBy<Hero> { it.name }.thenBy { it.number }
            )
        }
    }

    /** 필터를 하나씩 지우는 칩 목록 — "검색: 홍 · 내정 · SSR" */
    fun summaryLabel(query: HeroQuery, resultCount: Int): String = buildList {
        if (query.text.isNotBlank()) add("'${query.text.trim()}'")
        query.role?.let { add(it.label) }
        query.grade?.let { add(it.label) }
        if (query.ownedOnly == true) add("보유만")
        add("${resultCount}명")
    }.joinToString(" · ")
}
