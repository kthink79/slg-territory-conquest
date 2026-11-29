package com.game.slg.core.region

/**
 * 절기별 랜덤 이벤트 — 《단일 연방의 황혼》 v0.12.0
 *
 * 사용자 요청(2026-11-29):
 *  *"절기가 바뀔 때 '대풍년(식량·세수 보너스)', '혹한기(행군/공격 페널티)', '황금 상단 방문' 등
 *   절기 이벤트가 발생해 알림/로그·전투·내정에 반영되게 해줘."*
 *
 * 규칙
 *  · 절기가 바뀔 때마다 [roll] 이 한 번 돌아 이벤트가 붙거나(확률 [FIRE_CHANCE_PERCENT]) 붙지 않는다.
 *  · 같은 시드·같은 절기면 결과가 항상 같다(시드 고정 — 테스트로 검증한다).
 *  · 이벤트는 [durationTurns] 절기 동안 유지되고, 절기가 바뀔 때마다 [tick] 으로 1씩 줄어든다.
 *  · 효과는 세 가지로 나뉜다.
 *    - 내정: 절기 수입(자금·식량) 보정 % · 민심/명성 증감
 *    - 전투: 아군 행군·공격 보정 %p (음수면 페널티)
 *    - 기술: 이번 절기 연구 비용 할인 %p
 *
 * 안드로이드 의존성이 없어 JVM 단위 테스트로 검증한다.
 */

/** 절기 이벤트 종류 — 이름·아이콘·색은 화면 배지에 그대로 쓴다 */
enum class SeasonEventKind(
    val id: String,
    val title: String,
    val emoji: String,
    val accentHex: Long
) {
    GREAT_HARVEST("great_harvest", "대풍년", "🌾", 0xFF81C784),
    COLD_SNAP("cold_snap", "혹한기", "❄", 0xFF7FA4D6),
    GOLDEN_CARAVAN("golden_caravan", "황금 상단", "🐫", 0xFFE2B755),
    DROUGHT("drought", "가뭄", "🔥", 0xFFE57373),
    FESTIVAL("festival", "풍년제", "🎆", 0xFFB39DDB);

    companion object {
        fun byId(id: String): SeasonEventKind? = entries.firstOrNull { it.id == id }
    }
}

/** 이벤트 1건의 효과 — 내정·전투·기술에 그대로 더해지는 값 */
data class SeasonEventEffects(
    /** 절기 자금 수입 보정 (%) */
    val goldPercent: Int = 0,
    /** 절기 식량 수입 보정 (%) */
    val foodPercent: Int = 0,
    /** 절기마다 민심 변화 */
    val moraleDelta: Int = 0,
    /** 절기마다 명성 변화 */
    val prestigeDelta: Int = 0,
    /** 아군 행군·공격 보정 (%p) — 음수면 페널티 */
    val combatPercent: Int = 0,
    /** 이번 절기 연구 비용 할인 (%p) */
    val researchDiscountPercent: Int = 0
) {
    val isEmpty: Boolean
        get() = goldPercent == 0 && foodPercent == 0 && moraleDelta == 0 &&
            prestigeDelta == 0 && combatPercent == 0 && researchDiscountPercent == 0

    /** 화면 배지용 한 줄 — "식량 +40% · 자금 +15%" */
    fun summary(): String = buildList {
        if (goldPercent != 0) add("자금 ${signedPercent(goldPercent)}")
        if (foodPercent != 0) add("식량 ${signedPercent(foodPercent)}")
        if (combatPercent != 0) add("행군 ${signedPercent(combatPercent)}")
        if (researchDiscountPercent != 0) add("연구 -$researchDiscountPercent%")
        if (moraleDelta != 0) add("민심 ${signed(moraleDelta)}")
        if (prestigeDelta != 0) add("명성 ${signed(prestigeDelta)}")
    }.ifEmpty { listOf("효과 없음") }.joinToString(" · ")

    private fun signedPercent(value: Int): String = if (value >= 0) "+$value%" else "$value%"

    private fun signed(value: Int): String = if (value >= 0) "+$value" else "$value"
}

/** 지금 굴러가고 있는 절기 이벤트 1건 */
data class SeasonEvent(
    val kind: SeasonEventKind,
    /** 이 이벤트가 발생한 절기 순번 */
    val seasonTurn: Int,
    /** 남은 절기 수 — 1이면 이번 절기까지 */
    val remainingTurns: Int = 1,
    /** 이벤트가 붙은 계절 이름 (화면 문구용) */
    val seasonName: String = ""
) {
    val effects: SeasonEventEffects get() = SeasonEventEngine.effectsOf(kind)

    val label: String get() = "${kind.emoji} ${kind.title}"

    /** 지도·절기 카드에 보이는 한 줄 */
    val headline: String
        get() = when (kind) {
            SeasonEventKind.GREAT_HARVEST -> "🌾 대풍년 — 들녘이 넘실거립니다. 식량·세수가 크게 늘어납니다."
            SeasonEventKind.COLD_SNAP -> "❄ 혹한기 — 행군과 공격이 느려집니다. 원정은 미루는 편이 낫습니다."
            SeasonEventKind.GOLDEN_CARAVAN -> "🐫 황금 상단 방문 — 상단이 관할 구역에 들러 자금을 쏟아 붓습니다."
            SeasonEventKind.DROUGHT -> "🔥 가뭄 — 저수지가 마릅니다. 보급이 줄고 민심이 흔들립니다."
            SeasonEventKind.FESTIVAL -> "🎆 풍년제 — 구역 전체가 축제에 젖어 명성과 민심이 오릅니다."
        }

    /** 「?」를 펼치면 보이는 설명 */
    val detail: String
        get() = when (kind) {
            SeasonEventKind.GREAT_HARVEST ->
                "곡창이 가득 차 절기 식량 수입이 ${effects.foodPercent}%, 지방세가 ${effects.goldPercent}% 늘어납니다. " +
                    "민심도 오릅니다. 원정보다 내정을 다지는 절기입니다."
            SeasonEventKind.COLD_SNAP ->
                "한파로 병력 이동이 둔해져 아군 행군·공격이 ${-effects.combatPercent}%p 불리해지고 " +
                    "식량 소모로 보급이 ${effects.foodPercent}% 줄어듭니다. " +
                    "겨울철에는 방어 태세를 갖추고 봄을 기다리는 편이 좋습니다."
            SeasonEventKind.GOLDEN_CARAVAN ->
                "외지 상단이 구역에 들러 절기 자금이 ${effects.goldPercent}% 늘고, " +
                    "값싼 기자재가 풀려 이번 절기 연구 비용이 ${effects.researchDiscountPercent}% 할인됩니다."
            SeasonEventKind.DROUGHT ->
                "가뭄으로 절기 식량 수입이 ${effects.foodPercent}% 줄고 민심이 ${effects.moraleDelta} 내려갑니다. " +
                    "비축 식량을 확인하고 보급 시설을 점검하십시오."
            SeasonEventKind.FESTIVAL ->
                "풍년제가 열려 명성 +${effects.prestigeDelta}, 민심 +${effects.moraleDelta}, " +
                    "축제 세수가 자금 ${effects.goldPercent}% 를 더합니다. 영웅 설득에도 좋은 절기입니다."
        }
}

object SeasonEventEngine {

    /** 절기가 바뀔 때 이벤트가 붙을 확률 (%) */
    const val FIRE_CHANCE_PERCENT: Int = 65

    /** 확률 판정에 쓰는 나머지 나눗셈 값 */
    private const val HUNDRED = 100

    /** 같은 이벤트가 반복되지 않도록 직전 이벤트를 넘겨 고른다 */
    fun effectsOf(kind: SeasonEventKind): SeasonEventEffects = when (kind) {
        SeasonEventKind.GREAT_HARVEST -> SeasonEventEffects(
            goldPercent = 15,
            foodPercent = 40,
            moraleDelta = 3
        )
        SeasonEventKind.COLD_SNAP -> SeasonEventEffects(
            foodPercent = -20,
            moraleDelta = -2,
            combatPercent = -15
        )
        SeasonEventKind.GOLDEN_CARAVAN -> SeasonEventEffects(
            goldPercent = 35,
            moraleDelta = 2,
            researchDiscountPercent = 10
        )
        SeasonEventKind.DROUGHT -> SeasonEventEffects(
            goldPercent = -10,
            foodPercent = -25,
            moraleDelta = -3
        )
        SeasonEventKind.FESTIVAL -> SeasonEventEffects(
            goldPercent = 10,
            prestigeDelta = 4,
            moraleDelta = 6
        )
    }

    /** 이벤트가 유지되는 절기 수 — 혹한기만 두 절기, 나머지는 한 절기 */
    fun durationOf(kind: SeasonEventKind): Int =
        if (kind == SeasonEventKind.COLD_SNAP) 2 else 1

    /**
     * 절기가 바뀔 때 한 번 굴린다.
     *
     * @param seasonTurn 이번에 시작하는 절기 순번 (1부터)
     * @param seed 지역·시드 (같은 값이면 항상 같은 결과)
     * @param seasonName 새 계절 이름
     * @param previous 직전에 굴러간 이벤트 — 같은 종류가 연달아 나오지 않게 한다
     */
    fun roll(
        seasonTurn: Int,
        seed: Long,
        seasonName: String = "",
        previous: SeasonEvent? = null
    ): SeasonEvent? {
        val hash = mix(seed, seasonTurn.toLong())
        val chance = (Math.floorMod(hash, HUNDRED.toLong())).toInt()
        if (chance >= FIRE_CHANCE_PERCENT) return null
        val kinds = SeasonEventKind.entries
        var index = (Math.floorMod(hash / HUNDRED, kinds.size.toLong())).toInt()
        if (previous != null && kinds.size > 1) {
            var guard = 0
            while (kinds[index] == previous.kind && guard < kinds.size) {
                index = (index + 1) % kinds.size
                guard++
            }
        }
        val kind = kinds[index]
        return SeasonEvent(
            kind = kind,
            seasonTurn = seasonTurn,
            remainingTurns = durationOf(kind),
            seasonName = seasonName
        )
    }

    /** 절기가 바뀔 때 남은 절기를 1 줄인다 — 0 이 되면 이벤트가 끝난다 */
    fun tick(event: SeasonEvent?): SeasonEvent? {
        if (event == null) return null
        val remain = event.remainingTurns - 1
        return if (remain <= 0) null else event.copy(remainingTurns = remain)
    }

    /** 절기 수입에 붙는 자금 보너스 (음수면 감소) */
    fun goldBonus(event: SeasonEvent?, income: Int): Int {
        if (event == null || income == 0) return 0
        return income * event.effects.goldPercent / HUNDRED
    }

    /** 절기 수입에 붙는 식량 보너스 (음수면 감소) */
    fun foodBonus(event: SeasonEvent?, income: Int): Int {
        if (event == null || income == 0) return 0
        return income * event.effects.foodPercent / HUNDRED
    }

    /** 아군 행군·공격 보정 (%p) — 전투 계산의 작전 보너스에 더한다 */
    fun combatPercent(event: SeasonEvent?): Int = event?.effects?.combatPercent ?: 0

    /** 이번 절기 연구 비용 할인 (%) */
    fun researchDiscountPercent(event: SeasonEvent?): Int =
        event?.effects?.researchDiscountPercent ?: 0

    /** 절기 카드에 보이는 짧은 배지 — "🌾 대풍년 · 1절기 남음" */
    fun badgeLabel(event: SeasonEvent?): String? {
        if (event == null) return null
        val remain = if (event.remainingTurns > 1) " · ${event.remainingTurns}절기 남음" else ""
        return event.label + remain
    }

    /** 기록·로그 한 줄 */
    fun logLine(event: SeasonEvent): String = "[절기 이벤트] ${event.headline} (${event.effects.summary()})"

    /** 시드 섞기 — 같은 (seed, turn) 이면 항상 같은 값 */
    private fun mix(seed: Long, turn: Long): Long {
        var x = seed xor (turn * -0x61c8864680b583ebL)
        x = (x xor (x ushr 33)) * -0xae502812aa7333L
        x = (x xor (x ushr 29)) * -0x3b314601e57a13adL
        return x xor (x ushr 32)
    }
}
