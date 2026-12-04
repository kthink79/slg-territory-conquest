package com.game.slg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.game.slg.core.economy.ResourceBalance
import com.game.slg.core.economy.ResourceBoostAction
import com.game.slg.core.economy.ResourceBoosts
import com.game.slg.core.economy.ResourceKind
import com.game.slg.core.map.MapViewport
import com.game.slg.core.model.PromotionStage

/** 메인 화면 고정 높이 — 지도가 남는 공간을 모두 차지한다 */
object HomeLayout {
    const val TOP_BAR = 56

    /** 지도 탭 세그먼트 줄 (지도·작전·명부·전과) */
    const val SEGMENT = 50

    const val STATUS_STRIP = 120

    /** 하단 메인 탭 바 높이 (지도 밖에 놓인다) — 탭이 4칸이라 더 키웠다 */
    const val BOTTOM_NAV = 80

    /** 주어진 화면 높이에서 지도가 차지하는 높이 */
    fun mapHeight(screenHeightDp: Int): Int =
        (screenHeightDp - TOP_BAR - SEGMENT - STATUS_STRIP - BOTTOM_NAV).coerceAtLeast(0)
}

/**
 * 지도 탭 — 지도가 주인공인 1면 구성.
 *
 * ```text
 * ┌──────────────────────────────────┐
 * │ 💰4200 🌾8600 ⚔1200 🗓봄   📊 3 │
 * ├──────────────────────────────────┤
 * │ [🗺 지도] [⚔ 작전] [🗡 명부] [📜 전과] │
 * ├──────────────────────────────────┤
 * │        제한 범위 지도              │
 * ├──────────────────────────────────┤
 * │ ● 탕정면 ⚔1200  Lv.1 관할 ▲        │
 * │ 🛡 지역 연합 · 스폰 보호 7턴 남음     │
 * │ 🚪이재민 🛰정찰조 🏛표결2 →          │
 * └──────────────────────────────────┘
 *    🗺 지도   🏙 영지   🦸 영웅   🤝 연방
 * ```
 */
@Composable
fun SlgMainScreen(
    state: SlgGameState,
    viewport: MapViewport,
    onViewportChange: (MapViewport) -> Unit,
    onSelectTerritory: (String) -> Unit,
    onOpenTab: (MainTab, Int, Int) -> Unit,
    onAdvanceSeason: () -> Unit,
    onOpenInfo: () -> Unit,
    onDismissLevelUp: () -> Unit = {},
    onBoost: (String) -> Unit = {},
    onOpenRegionDetail: () -> Unit = {},
    onAdjacentAction: (com.game.slg.core.region.AdjacentActionKind) -> Unit = {},
    onConquestMode: (com.game.slg.core.empire.TerritoryStatus) -> Unit = {},
    onDismissOfflineReport: () -> Unit = {}
) {
    val alerts = StatusAlertBuilder.build(state)
    var boostSheet by remember { mutableStateOf<ResourceKind?>(null) }
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(SlgColors.Background)) {
            HomeTopBar(
                state = state,
                alertCount = alerts.size,
                onOpenInfo = onOpenInfo,
                onResourceTap = { boostSheet = it },
                onSeasonTap = { onOpenTab(MainTab.DOMAIN, DomainTab.HOME.ordinal, TerritoryTab.SEASON.ordinal) }
            )

            HomeSegmentBar(
                state = state,
                onOpenTab = onOpenTab
            )

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                TerritoryMapPane(
                    modifier = Modifier.fillMaxSize(),
                    state = state,
                    viewport = viewport,
                    onViewportChange = onViewportChange,
                    onSelectTerritory = onSelectTerritory,
                    onOpenRegionDetail = onOpenRegionDetail,
                    onOpenThreats = { onOpenTab(MainTab.MAP, MapTab.LORDS.ordinal, 0) }
                )
                if (state.levelUpMessage != null || state.offlineReport != null) {
                    Column(modifier = Modifier.align(Alignment.TopCenter)) {
                        if (state.offlineReport != null) {
                            OfflineReportBanner(
                                message = state.offlineReport,
                                onDismiss = onDismissOfflineReport
                            )
                        }
                        if (state.levelUpMessage != null) {
                            LevelUpBanner(
                                message = state.levelUpMessage,
                                onDismiss = onDismissLevelUp
                            )
                        }
                    }
                }
            }

            HomeStatusStrip(
                state = state,
                alerts = alerts,
                onOpenTab = onOpenTab,
                onAdvanceSeason = onAdvanceSeason,
                onOpenRegionDetail = onOpenRegionDetail,
                onAdjacentAction = onAdjacentAction,
                onConquestMode = onConquestMode
            )
        }

        boostSheet?.let { kind ->
            ResourceBoostSheet(
                state = state,
                kind = kind,
                onClose = { boostSheet = null },
                onAction = { id ->
                    onBoost(id)
                    // 화면 이동·절기 항목은 시트를 닫고, 즉시 실행은 결과 문구를 보여 준다
                    val action = ResourceBoosts.byId(id)
                    if (action == null || !action.isInstant) boostSheet = null
                }
            )
        }
    }
}

/**
 * 지도 탭의 세그먼트 줄 — 지도 · 작전 · 명부 · 전과.
 * 전쟁과 지역 명부가 지도에서 한 번에 이어진다 (기존 '작전' 하단 탭을 여기로 합쳤다).
 */
@Composable
private fun HomeSegmentBar(
    state: SlgGameState,
    onOpenTab: (MainTab, Int, Int) -> Unit
) {
    val labels = ScreenTabs.labelsOf(MainTab.MAP)
    val icons = ScreenTabs.iconsOf(MainTab.MAP)
    val badges = SubMenuBadges.countsOf(state, MainTab.MAP)
    val accent = Color(MainTab.MAP.accentHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0B0E13))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == MapTab.VIEW.ordinal
            val badge = badges.getOrElse(index) { 0 }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (selected) accent.copy(alpha = 0.20f) else SlgColors.Surface
                    )
                    .border(
                        1.dp,
                        if (selected) accent.copy(alpha = 0.8f) else SlgColors.Line.copy(alpha = 0.6f),
                        RoundedCornerShape(11.dp)
                    )
                    .clickable {
                        if (index == MapTab.VIEW.ordinal) onOpenTab(MainTab.MAP, 0, 0)
                        else onOpenTab(MainTab.MAP, index, 0)
                    }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(icons[index], fontSize = SlgType.LABEL)
                Spacer(Modifier.width(4.dp))
                Text(
                    label,
                    color = if (selected) accent else SlgColors.Text.copy(alpha = 0.85f),
                    fontSize = SlgType.LABEL,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1
                )
                if (badge > 0) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(SlgColors.Danger),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (badge > 9) "9+" else "$badge",
                            color = Color(0xFF10131A),
                            fontSize = SlgType.MICRO,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

/** 상단 1줄 — 재원 3종(골드·식량·병력) + 절기 칩 + 📊 정보 버튼 */
@Composable
private fun HomeTopBar(
    state: SlgGameState,
    alertCount: Int,
    onOpenInfo: () -> Unit,
    onResourceTap: (ResourceKind) -> Unit,
    onSeasonTap: () -> Unit = {}
) {
    val urgent = StatusAlertBuilder.build(state).any { it.severity == AlertSeverity.CRITICAL }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1218))
            .padding(horizontal = 8.dp)
            .height(HomeLayout.TOP_BAR.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(ResourceKind.hudOrder, key = { it.name }) { kind ->
                SlgSummaryChip(
                    icon = kind.icon,
                    value = compact(
                        ResourceBoosts.valueOf(kind, state.gold, state.food, state.population, state.troops)
                    ),
                    color = Color(kind.accentHex),
                    onClick = { onResourceTap(kind) }
                )
            }
            item(key = "season") {
                val season = MainInfoPanel.seasonChip(state)
                SlgSummaryChip(
                    icon = season.icon,
                    value = season.value,
                    color = Color(season.toneHex),
                    onClick = onSeasonTap
                )
            }
        }
        Spacer(Modifier.width(2.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (urgent) SlgColors.Danger.copy(alpha = 0.22f) else SlgColors.Brass.copy(alpha = 0.18f)
                )
                .border(
                    1.dp,
                    if (urgent) SlgColors.Danger.copy(alpha = 0.85f) else SlgColors.Brass.copy(alpha = 0.7f),
                    RoundedCornerShape(50)
                )
                .clickable { onOpenInfo() }
                .padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    MainInfoPanel.BUTTON_LABEL,
                    color = if (urgent) SlgColors.Danger else SlgColors.Text,
                    fontSize = SlgType.LABEL,
                    fontWeight = FontWeight.Bold
                )
                if (alertCount > 0) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "$alertCount",
                        color = if (urgent) SlgColors.Danger else SlgColors.Brass,
                        fontSize = SlgType.LABEL,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

/** 지휘 레벨업 배너 — 지도 위에 한 번 뜨고 닫힌다 */
@Composable
private fun LevelUpBanner(message: String, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xF2E2B755))
                .clickable { onDismiss() }
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                message,
                color = Color(0xFF1A1305),
                fontSize = SlgType.LABEL,
                lineHeight = SlgLine.MICRO,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
                maxLines = 3
            )
            Text("✕", color = Color(0xFF1A1305), fontSize = SlgType.BODY_SMALL, fontWeight = FontWeight.Bold)
        }
    }
}

/** 미접속 AI 대행 리포트 — 지도 위에 한 번 뜨고 닫힌다 */
@Composable
private fun OfflineReportBanner(message: String, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xF2141B26))
                .border(1.dp, SlgColors.Steel.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "AI 대행 리포트",
                    color = SlgColors.Steel,
                    fontSize = SlgType.LABEL,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SlgColors.SurfaceAlt)
                        .clickable { onDismiss() }
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text("✕", color = SlgColors.Muted, fontSize = SlgType.MICRO, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                message,
                color = SlgColors.Text.copy(alpha = 0.92f),
                fontSize = SlgType.MICRO,
                lineHeight = SlgLine.MICRO,
                maxLines = 7
            )
        }
    }
}

/** 선택 영지 1줄 + 지역 연합 상태 + 경보 칩 가로 스크롤 */
@Composable
private fun HomeStatusStrip(
    state: SlgGameState,
    alerts: List<StatusAlert>,
    onOpenTab: (MainTab, Int, Int) -> Unit,
    onAdvanceSeason: () -> Unit,
    onOpenRegionDetail: () -> Unit,
    onAdjacentAction: (com.game.slg.core.region.AdjacentActionKind) -> Unit = {},
    onConquestMode: (com.game.slg.core.empire.TerritoryStatus) -> Unit = {}
) {
    val selected = state.selectedTerritory
    val adjacent = state.selectedAdjacentPanel
    val conquest = state.pendingConquest
    // 인접 지역을 고르면 하단 패널이 전투·외교·전략 메뉴만큼 높아진다
    val stripHeight = when {
        conquest != null -> 214
        adjacent != null -> 198
        else -> HomeLayout.STATUS_STRIP
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(stripHeight.dp)
            .background(Color(0xFF0E1218))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(relationColor(selected?.relationLabel ?: "관찰 구역"))
            )
            Spacer(Modifier.width(5.dp))
            Text(
                selected?.name ?: "영지 선택",
                color = SlgColors.Text,
                fontSize = SlgType.BODY,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "⚔ ${if (selected?.isHome == true) state.troops else selected?.troops ?: 0}",
                color = SlgColors.Steel,
                fontSize = SlgType.LABEL
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SlgColors.Brass.copy(alpha = 0.16f))
                    .clickable { onOpenTab(MainTab.DOMAIN, DomainTab.HOME.ordinal, TerritoryTab.STATS.ordinal) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    "Lv.${state.command.level} ${state.expansionTier.label} ›",
                    color = SlgColors.Brass,
                    fontSize = SlgType.MICRO,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }

        // 지역 연합 · 스폰 보호 — 남은 턴을 항상 보여 준다
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (state.union.active) SlgColors.Success.copy(alpha = 0.14f)
                        else SlgColors.SurfaceAlt
                    )
                    .border(
                        1.dp,
                        if (state.union.active) SlgColors.Success.copy(alpha = 0.5f) else SlgColors.Line,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable { onOpenTab(MainTab.FEDERATION, FederationTab.DIPLOMACY.ordinal, DiplomacyTab.TREATY.ordinal) }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Text(
                    state.union.statusLabel,
                    color = if (state.union.active) SlgColors.Success else SlgColors.Muted,
                    fontSize = SlgType.MICRO,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(SlgColors.Steel.copy(alpha = 0.16f))
                    .border(1.dp, SlgColors.Steel.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                    .clickable { onOpenRegionDetail() }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Text(
                    "🔍 확대",
                    color = SlgColors.Steel,
                    fontSize = SlgType.MICRO,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(SlgColors.Success.copy(alpha = 0.16f))
                    .border(1.dp, SlgColors.Success.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                    .clickable { onAdvanceSeason() }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Text(
                    "🌾 절기",
                    color = SlgColors.Success,
                    fontSize = SlgType.MICRO,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // ── 인접 지역 하단 패널: 전투 · 외교 · 전략 (2026-11-25 요청) ──
        if (adjacent != null) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    adjacent.headline,
                    color = SlgColors.Text,
                    fontSize = SlgType.MICRO,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SlgPill(adjacent.relationLabel, relationColor(adjacent.relationLabel))
                    Spacer(Modifier.width(4.dp))
                    SlgPill(
                        adjacent.headcountLabel,
                        if (adjacent.unified) SlgColors.Danger else SlgColors.Steel
                    )
                    Spacer(Modifier.width(4.dp))
                    SlgPill("⚔ ${adjacent.totalTroops}", SlgColors.Muted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    com.game.slg.core.region.AdjacentActionKind.entries.forEach { kind ->
                        val tone = when (kind) {
                            com.game.slg.core.region.AdjacentActionKind.WAR -> SlgColors.Danger
                            com.game.slg.core.region.AdjacentActionKind.DIPLOMACY -> SlgColors.Success
                            else -> SlgColors.Violet
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(tone.copy(alpha = 0.18f))
                                .border(1.dp, tone.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                                .clickable { onAdjacentAction(kind) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${kind.icon} ${kind.label}",
                                color = tone,
                                fontSize = SlgType.LABEL,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // ── 전멸·항복 편입 선택 (v0.10.0) — 아이콘 3택으로 바로 고른다 ──
        if (conquest != null) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SlgPill(conquest.reasonLabel, SlgColors.Danger, filled = true)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        conquest.headline,
                        color = SlgColors.Text,
                        fontSize = SlgType.LABEL,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(conquest.populationLabel, color = SlgColors.Muted, fontSize = SlgType.MICRO)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    com.game.slg.core.empire.TerritoryStatus.entries.forEach { mode ->
                        SlgIconAction(
                            icon = mode.icon,
                            label = conquest.optionLabel(mode),
                            accent = when (mode) {
                                com.game.slg.core.empire.TerritoryStatus.DIRECT -> SlgColors.Brass
                                com.game.slg.core.empire.TerritoryStatus.VASSAL -> SlgColors.Success
                                else -> SlgColors.Steel
                            },
                            modifier = Modifier.weight(1f),
                            onClick = { onConquestMode(mode) }
                        )
                    }
                }
            }
        }

        if (alerts.isEmpty()) {
            Text(
                "✅ 미결 없음",
                color = SlgColors.Success,
                fontSize = SlgType.MICRO
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items(alerts, key = { it.id }) { alert ->
                    AlertChip(
                        alert = alert,
                        onClick = { onOpenTab(alert.target, alert.targetSub, alert.targetInner) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertChip(alert: StatusAlert, onClick: () -> Unit) {
    val accent = Color(alert.severity.accentHex)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(alert.icon, fontSize = SlgType.LABEL)
        Spacer(Modifier.width(4.dp))
        Text(alert.short, color = SlgColors.Text, fontSize = SlgType.MICRO, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(3.dp))
        Text("›", color = accent, fontSize = SlgType.MICRO, fontWeight = FontWeight.Bold)
    }
}

/**
 * 📊 정보 패널 — 숫자·규칙·진행이 모두 여기로 모인다.
 * 글자를 키운 만큼 2열 칩을 1열 행으로 바꿨다.
 */
@Composable
fun SlgInfoOverlay(
    state: SlgGameState,
    onClose: () -> Unit,
    onOpenTab: (MainTab, Int, Int) -> Unit,
    onReplayIntro: () -> Unit = {},
    onRestart: () -> Unit = {}
) {
    val alerts = StatusAlertBuilder.build(state)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD906080C))
            .clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(18.dp))
                .background(SlgColors.Surface)
                .border(1.dp, SlgColors.Brass.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                .clickable { }
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📊 정보", color = SlgColors.Text, fontSize = SlgType.TITLE, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(6.dp))
                SlgPill(state.seasonName.substringBefore(" ("), SlgColors.Stone)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SlgColors.SurfaceAlt)
                        .clickable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("✕", color = SlgColors.Text, fontSize = SlgType.BODY_SMALL, fontWeight = FontWeight.Bold)
                }
            }

            // 지역 연합 · 스폰 보호 상태
            SlgSectionCard(
                title = "지역 연합",
                badge = if (state.union.active) "${state.union.remainingTurns}턴" else "종료",
                accent = SlgColors.Success
            ) {
                Text(
                    state.union.statusLabel,
                    color = if (state.union.active) SlgColors.Success else SlgColors.Muted,
                    fontSize = SlgType.BODY_SMALL,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (state.union.active) {
                        "같은 지역 리더 ${state.unionPartnerCount}명과 자동 연합 상태입니다. " +
                            "지역 안에서는 교전이 없고, 외부 구역의 침공도 보호막이 막습니다. " +
                            "절기를 진행할 때마다 1턴씩 줄어듭니다."
                    } else {
                        "스폰 보호가 끝났습니다. 같은 지역 리더와 교전하고 외부 침공에 대응할 수 있습니다."
                    },
                    color = SlgColors.Muted,
                    fontSize = SlgType.MICRO,
                    lineHeight = SlgLine.MICRO
                )
            }

            // 세력 지표 — 큰 글씨 1열 행
            SlgSectionCard(title = "세력 지표", badge = "Lv.${state.command.level}", accent = SlgColors.Brass) {
                MainInfoPanel.detailRows(state).forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(SlgColors.SurfaceAlt)
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(entry.icon, fontSize = SlgType.BODY_SMALL)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            entry.label,
                            color = SlgColors.Muted,
                            fontSize = SlgType.LABEL,
                            modifier = Modifier.width(48.dp)
                        )
                        Text(
                            entry.value,
                            color = Color(entry.toneHex),
                            fontSize = SlgType.LABEL,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2
                        )
                    }
                }
            }

            // 지휘 성장 · 해금
            SlgSectionCard(title = "지휘 성장", badge = "Lv.${state.command.level}", accent = SlgColors.Brass) {
                SlgStatBar(ratio = state.command.progressRatio, color = SlgColors.Brass, height = 7)
                Text(
                    "다음 레벨까지 ${state.command.xpRemaining} XP · ${state.expansionTier.label}",
                    color = SlgColors.Muted,
                    fontSize = SlgType.MICRO
                )
                state.command.nextUnlockLabel()?.let { next ->
                    Text("다음 해금 · $next", color = SlgColors.Steel, fontSize = SlgType.MICRO, lineHeight = SlgLine.MICRO)
                }
            }

            // 영웅 요약
            SlgSectionCard(
                title = "영웅",
                badge = "${state.heroes.ownedCount}명",
                accent = SlgColors.Violet
            ) {
                Text(
                    "배치 보너스 · ${state.heroBonus.summary()}",
                    color = SlgColors.Text,
                    fontSize = SlgType.MICRO,
                    lineHeight = SlgLine.MICRO
                )
                SlgChoiceCard(
                    title = "영웅 탭 열기",
                    icon = "🦸",
                    effects = listOf(
                        Effect("🪑", "배치 ${state.heroes.placedCount}", SlgColors.Violet),
                        Effect("🔎", "영입 ${state.heroes.ownedCount}/${com.game.slg.core.hero.HeroRoster.ALL.size}", SlgColors.Brass)
                    ),
                    accent = SlgColors.Violet,
                    onClick = {
                        onClose()
                        onOpenTab(MainTab.HERO, HeroTab.PLACE.ordinal, 0)
                    }
                )
            }

            // 경보 — 누르면 해당 화면으로 이동
            Text("미결 사건 ${alerts.size}건", color = SlgColors.Muted, fontSize = SlgType.MICRO)
            alerts.forEach { alert ->
                val accent = Color(alert.severity.accentHex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.10f))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                        .clickable {
                            onClose()
                            onOpenTab(alert.target, alert.targetSub, alert.targetInner)
                        }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(alert.icon, fontSize = SlgType.BODY_SMALL)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        alert.title,
                        color = SlgColors.Text,
                        fontSize = SlgType.LABEL,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 2
                    )
                    SlgPill(alert.severity.label, accent)
                    Spacer(Modifier.width(4.dp))
                    Text("›", color = accent, fontSize = SlgType.BODY_SMALL, fontWeight = FontWeight.Bold)
                }
            }

            // 규칙 요약 — 화면에서는 접혀 있다
            SlgExpand(
                summary = "전쟁·의회 원칙 요약",
                detail = "① 방호 시설(벙커·통합 방호망)을 먼저 확보하면 사상자가 80% 줄어든다\n" +
                    "② 드론·특수전은 산악·하천, 기갑·화력은 평야에서 강하다\n" +
                    "③ 정보국으로 보급 거점·리더 이간을 준비한다\n" +
                    "④ 리더 65% 이상 반대 시 연합 불복(반란)이 일어난다\n" +
                    "⑤ 우호 거점과 명성으로 연합 대표 → 광역 통합군주로 승격한다",
                accent = SlgColors.Brass
            )

            SlgExpand(
                summary = "지역·리더 규칙",
                detail = "${state.regionFullName} · 인구 ${state.regionPopulation}명\n" +
                    "리더 정원 = 인구 ÷ 1,000 = ${state.lordCapacity}석 (현재 ${state.registeredLords}석 인계)\n" +
                    "다른 리더 ${state.aiLordCount}명이 같은 구역에서 계속 운영됩니다.\n" +
                    "지휘 Lv.1 관할 구역 → Lv.2 인접 읍·면·동 → Lv.3 연접 구역 → Lv.4 시·군 전역 → Lv.6 광역 생활권",
                accent = SlgColors.Steel
            )

            // ── 보관 — 저장·불러오기는 자동이고, 여기서 초기화만 고른다 ──
            SlgSectionCard(title = "📦 보관", badge = "자동 저장", accent = SlgColors.Steel) {
                Text(
                    "진행은 절기를 넘길 때마다 저장됩니다. 앱을 닫았다 다시 열면 마지막 저장에서 이어집니다.",
                    color = SlgColors.Muted,
                    fontSize = SlgType.MICRO,
                    lineHeight = SlgLine.MICRO
                )
                SlgChoiceCard(
                    title = "인트로 다시보기",
                    icon = "🎬",
                    effects = listOf(Effect("📱", "4장면", SlgColors.Violet)),
                    accent = SlgColors.Violet,
                    onClick = {
                        onClose()
                        onReplayIntro()
                    }
                )

                SlgChoiceCard(
                    title = "새 게임 — 지역 다시 선택",
                    icon = "🔄",
                    effects = listOf(Effect("🗺", "저장 삭제", SlgColors.Danger)),
                    accent = SlgColors.Danger,
                    onClick = {
                        onClose()
                        onRestart()
                    }
                )
            }

            SlgLogBox(state.log, maxLines = 3)
        }
    }
}

// ────────────────────────────────────────────────────────────────────────
// 재원 탭 서브 메뉴 — 식량 · 골드 · 인구수 · 병력
// ────────────────────────────────────────────────────────────────────────

/** 1,234 형식 */
private fun comma(value: Int): String = "%,d".format(value)

/** HUD 칩용 짧은 표기 — 10,000 이상은 "4.9만" 처럼 줄여 네 칩이 한 줄에 들어간다 */
private fun compact(value: Int): String {
    if (value < 10_000) return comma(value)
    val man = value / 10_000.0
    val text = "%.1f".format(man)
    return (if (text.endsWith(".0")) text.dropLast(2) else text) + "만"
}

/**
 * 재원을 눌렀을 때 올라오는 바텀시트.
 * 지금 게임에 실제로 있는 시스템(교역·징집·정착 지원·세수·기술·영웅·시설·사건·승격)만 보여 주고,
 * 바로 실행되는 항목은 [onAction]으로 상태를 바꾼다.
 */
@Composable
private fun ResourceBoostSheet(
    state: SlgGameState,
    kind: ResourceKind,
    onClose: () -> Unit,
    onAction: (String) -> Unit
) {
    val accent = Color(kind.accentHex)
    val current = ResourceBoosts.valueOf(kind, state.gold, state.food, state.population, state.troops)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB306080C))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(SlgColors.Surface)
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .clickable { }
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${kind.icon} ${kind.label} 늘리기",
                    color = SlgColors.Text,
                    fontSize = SlgType.TITLE,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.width(6.dp))
                SlgPill("현재 ${comma(current)}", accent)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SlgColors.SurfaceAlt)
                        .clickable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("✕", color = SlgColors.Text, fontSize = SlgType.BODY_SMALL, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                when (kind) {
                    ResourceKind.GOLD -> ResourceBalance.incomeLabel(state.population, state.facilities) +
                        "\n교역·세수는 지금 바로, 기술·영웅·시설은 화면에서 키웁니다."
                    ResourceKind.FOOD -> ResourceBalance.incomeLabel(state.population, state.facilities) +
                        "\n가을 수확과 물류 허브를 붙이면 절기 수급이 더 커집니다."
                    ResourceKind.POPULATION -> "인구는 정착 지원·이재민 수용·승격으로 늘고, 늘어난 인구가 세수와 수확의 기준이 됩니다."
                    ResourceKind.TROOPS -> "병력은 모집(즉시)·징집 표결(의회)·작전 영웅 배치로 늘립니다. 겨울에는 유지비가 듭니다."
                },
                color = SlgColors.Muted,
                fontSize = SlgType.MICRO,
                lineHeight = SlgLine.MICRO
            )

            if (state.resourceMessage != null) {
                ResultBox(state.resourceMessage, accent)
            }

            ResourceBoosts.of(kind).forEach { action ->
                val used = state.boostUses[action.id] ?: 0
                val blocked = if (action.isInstant) {
                    ResourceBoosts.availability(action, state.gold, state.food, used)
                } else {
                    null
                }
                BoostActionRow(
                    action = action,
                    accent = accent,
                    blockedReason = blocked,
                    usageLabel = ResourceBoosts.usageLabel(action, used),
                    onClick = { onAction(action.id) }
                )
            }

            Text(
                "이번 절기 사용 횟수는 절기를 넘기면 초기화됩니다. 이동 항목은 해당 화면에서 처리합니다.",
                color = SlgColors.Muted,
                fontSize = SlgType.MICRO,
                lineHeight = SlgLine.MICRO
            )
        }
    }
}

@Composable
private fun BoostActionRow(
    action: ResourceBoostAction,
    accent: Color,
    blockedReason: String?,
    usageLabel: String?,
    onClick: () -> Unit
) {
    val enabled = blockedReason == null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlgColors.SurfaceAlt)
            .border(
                1.dp,
                if (enabled) accent.copy(alpha = 0.4f) else SlgColors.Line,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(action.icon, fontSize = SlgType.BODY)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                action.title,
                color = SlgColors.Text,
                fontSize = SlgType.BODY_SMALL,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                action.effect,
                color = if (enabled) accent else SlgColors.Muted,
                fontSize = SlgType.MICRO,
                fontWeight = FontWeight.Bold,
                lineHeight = SlgLine.MICRO
            )
            Text(
                blockedReason ?: action.detail,
                color = SlgColors.Muted,
                fontSize = SlgType.MICRO,
                lineHeight = SlgLine.MICRO,
                maxLines = 3
            )
            if (usageLabel != null) {
                Text(usageLabel, color = SlgColors.Steel, fontSize = SlgType.MICRO)
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (enabled) accent.copy(alpha = 0.92f) else SlgColors.Surface)
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                when {
                    !enabled -> "불가"
                    action.isInstant -> "실행"
                    else -> "이동 ›"
                },
                color = if (enabled) Color(0xFF10131A) else SlgColors.Muted,
                fontSize = SlgType.MICRO,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}
