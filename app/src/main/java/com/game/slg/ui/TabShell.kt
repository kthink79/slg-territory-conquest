package com.game.slg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 하단 탭 하나의 화면 틀 — «지도로» + 제목 + 세그먼트 + 본문.
 *
 * 세그먼트는 [ScreenTabs]가 정하고(3~4칸, 한 줄), 세그먼트 안에 남은 세부 화면은
 * 안쪽 선택 줄([SlgInlineTabs])로 한 단계 더 들어간다.
 *
 * ```
 * ‹ 🏙 영지·내정                         🛡 연합 7턴
 *   [🏠 내정] [🔬 기술] [🏛 의회] [👑 승격] [🎭 사건]
 *   [내정] [지표] [절기] [시설]        ← 안쪽 줄 (있는 화면만)
 * ```
 */
@Composable
fun SlgTabSurface(
    state: SlgGameState,
    navigation: MainNavigationState,
    viewModel: SlgGameViewModel,
    onAdvanceSeason: () -> Unit
) {
    val tab = navigation.tab
    val sub = navigation.sub
    val inner = navigation.inner
    val accent = Color(tab.accentHex)
    val segments = ScreenTabs.labelsOf(tab)

    Column(modifier = Modifier.fillMaxSize().background(SlgColors.Background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1218))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SlgBackButton(onBack = { viewModel.backToMain() })
            Spacer(Modifier.width(8.dp))
            Text(
                "${tab.emoji} ${tab.title}",
                color = SlgColors.Text,
                fontSize = SlgType.BODY,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            if (segments.isNotEmpty() && segments.getOrElse(sub) { "" }.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                // 지금 어느 칸에 있는지 — 제목 옆에 아이콘 하나로만 표시한다
                Text(
                    ScreenTabs.iconsOf(tab).getOrElse(sub) { "" },
                    color = accent,
                    fontSize = SlgType.BODY_SMALL,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (state.union.active) SlgColors.Success.copy(alpha = 0.16f)
                        else SlgColors.SurfaceAlt
                    )
                    .border(
                        1.dp,
                        if (state.union.active) SlgColors.Success.copy(alpha = 0.55f) else SlgColors.Line,
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    state.union.chipLabel,
                    color = if (state.union.active) SlgColors.Success else SlgColors.Muted,
                    fontSize = SlgType.MICRO,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        if (segments.isNotEmpty()) {
            SlgTabBar(
                tabs = segments,
                selectedIndex = sub,
                accent = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                badges = SubMenuBadges.countsOf(state, tab),
                icons = ScreenTabs.iconsOf(tab),
                onSelect = { index -> viewModel.selectSubTab(index) }
            )
        }

        val innerLabels = ScreenTabs.innerLabelsOf(tab, sub)
        if (innerLabels.isNotEmpty()) {
            SlgInlineTabs(
                labels = innerLabels,
                selectedIndex = inner,
                accent = accent,
                badges = SubMenuBadges.innerCountsOf(state, tab, sub),
                icons = ScreenTabs.innerIconsOf(tab, sub),
                onSelect = { index -> viewModel.selectInnerTab(index) }
            )
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = SlgLayout.MAX_CONTENT_WIDTH.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {
                when (tab) {
                    MainTab.MAP -> MapSurface(state, sub, inner, viewModel)
                    MainTab.DOMAIN -> DomainSurface(state, sub, inner, viewModel, onAdvanceSeason)
                    MainTab.HERO -> HeroScreen(
                        state = state,
                        onScout = { viewModel.scoutHero(it) },
                        onPersuade = { viewModel.persuadeHero(it) },
                        onHire = { viewModel.hireHero(it) },
                        onAssign = { id, role -> viewModel.assignHero(id, role) },
                        onUnassign = { viewModel.unassignHero(it) },
                        tabIndex = sub,
                        onSearch = { viewModel.searchHeroes() },
                        onAcceptVisit = { viewModel.acceptHeroVisit() },
                        onDeclineVisit = { viewModel.declineHeroVisit() },
                        onDismiss = { viewModel.dismissHero(it) },
                        onToggleTournamentEntry = { viewModel.toggleTournamentEntry(it) },
                        onAutoPickTournament = { viewModel.autoPickTournamentEntries() },
                        onRunTournament = { viewModel.runTournament() },
                        onDismissTournamentResult = { viewModel.dismissTournamentResult() }
                    )

                    MainTab.FEDERATION -> FederationSurface(state, sub, inner, viewModel)
                }
            }
        }
    }
}

/** 지도 탭 — 작전 / 명부 / 전과 (지도 화면 자체는 메인 화면이 그린다) */
@Composable
private fun MapSurface(
    state: SlgGameState,
    sub: Int,
    inner: Int,
    viewModel: SlgGameViewModel
) {
    when (MapTab.entries[sub.coerceIn(0, MapTab.entries.lastIndex)]) {
        MapTab.VIEW -> Unit

        MapTab.OPS -> WarScreen(
            state = state,
            onRunOperation = { viewModel.runOperation(it) },
            tabIndex = inner,
            onSelectStrategy = { viewModel.selectBattleStrategy(it) },
            onResearchTech = { viewModel.researchWeaponTech(it) }
        )

        MapTab.LORDS -> RegionLordsScreen(
            state = state,
            onChallenge = { viewModel.challengeRegionLord(it) }
        )

        MapTab.REPORT -> WarScreen(
            state = state,
            onRunOperation = { viewModel.runOperation(it) },
            tabIndex = WarTab.OPS.ordinal,
            reportOnly = true
        )
    }
}

/** 영지 탭 — 내정 / 기술 / 의회 / 승격 / 사건 */
@Composable
private fun DomainSurface(
    state: SlgGameState,
    sub: Int,
    inner: Int,
    viewModel: SlgGameViewModel,
    onAdvanceSeason: () -> Unit
) {
    when (DomainTab.entries[sub.coerceIn(0, DomainTab.entries.lastIndex)]) {
        DomainTab.HOME -> TerritoryScreen(
            state = state,
            onAdvanceSeason = onAdvanceSeason,
            onDismissCeremony = { viewModel.dismissCeremony() },
            tabIndex = inner,
            onSelectTerritory = { viewModel.selectTerritory(it) },
            onOpenRegionDetail = { viewModel.openRegionDetail(it) },
            onBuildFacility = { viewModel.buildFacility(it) },
            onSetSeasonSpeed = { viewModel.setSeasonSpeed(it) },
            onToggleAutoAdvance = { viewModel.setAutoAdvance(it) },
            onToggleAutopilot = { viewModel.setAiAutopilot(it) }
        )

        DomainTab.TECH -> TechTreeScreen(
            state = state,
            onResearch = { viewModel.research(it) },
            tabIndex = inner
        )

        DomainTab.COUNCIL -> CouncilScreen(
            state = state,
            onVoteBill = { viewModel.voteBill(it) },
            onSponsorCoalition = { viewModel.sponsorCoalitionBill(it) },
            onVoteCoalition = { viewModel.voteCoalitionBill(it) },
            onVoteEmergency = { viewModel.voteEmergencyBill() },
            onRequestAid = { viewModel.requestDefenseAid() },
            onAnswerAidCall = { viewModel.answerAidCall() },
            onSponsorWar = { viewModel.sponsorWarAgenda(it) },
            onVoteWar = { viewModel.voteWarAgenda(it) },
            onPrepareCoalitionWar = { viewModel.prepareCoalitionWar(it) },
            onLaunchCoalitionWar = { viewModel.launchCoalitionWar() },
            onCancelCoalitionWar = { viewModel.dismissCoalitionWarPlan() },
            tabIndex = inner
        )

        DomainTab.PROMOTION -> PromotionScreen(
            state = state,
            onPromote = { viewModel.promote() },
            onDismissCeremony = { viewModel.dismissCeremony() },
            tabIndex = inner
        )

        DomainTab.EVENTS -> EventScenarioScreen(
            state = state,
            onChooseEventA = { viewModel.chooseEventA(it) },
            onChooseEventB = { viewModel.chooseEventB(it) },
            onChooseRefugee = { viewModel.chooseRefugeeCrisis(it) },
            tabIndex = inner
        )
    }
}

/** 연방 탭 — 외교 / 영토 / 행정 */
@Composable
private fun FederationSurface(
    state: SlgGameState,
    sub: Int,
    inner: Int,
    viewModel: SlgGameViewModel
) {
    when (FederationTab.entries[sub.coerceIn(0, FederationTab.entries.lastIndex)]) {
        FederationTab.DIPLOMACY -> DiplomacyScreen(
            state = state,
            onProposeTreaty = { viewModel.proposeTreaty(it) },
            onSecureCasusBelli = { viewModel.secureCasusBelli() },
            onEspionage = { viewModel.conductEspionage(it) },
            onOpenNightMeeting = { viewModel.openNightMeeting(it) },
            onResolveNightMeeting = { viewModel.resolveNightMeeting(it) },
            onExploitDoubleAgent = { viewModel.exploitDoubleAgent() },
            tabIndex = inner
        )

        FederationTab.TERRITORY -> EmpireScreen(
            state = state,
            onSelectMethod = { method, factionId -> viewModel.attemptAbsorption(method, factionId) },
            onCreateCommonEnemy = { viewModel.createCommonEnemy(it) },
            onInstigate = { viewModel.instigateFaction(it) },
            onSwitchTerritory = { viewModel.switchManagedTerritory(it) },
            onAssignViceroy = { heroId, code -> viewModel.assignViceroy(heroId, code) },
            onUnassignViceroy = { viewModel.unassignViceroy(it) },
            onDevelopTerritory = { viewModel.developTerritory(it) },
            onRecruitRegular = { viewModel.recruitRegular() },
            onHireMercenary = { viewModel.hireMercenary() },
            onDismissMercenary = { viewModel.dismissMercenary(it) },
            onGatherPrivateTroops = { viewModel.gatherPrivateTroops() },
            onReportMerit = { viewModel.reportMerit() },
            onDeclareIndependence = { viewModel.declareIndependence() },
            onRecruitPending = { viewModel.recruitPendingHero(it) },
            onReleasePending = { viewModel.releasePendingHero(it) },
            onSetTax = { code, level -> viewModel.setTerritoryTax(code, level) },
            onSetLevy = { code, quota -> viewModel.setTerritoryLevy(code, quota) },
            onPatrol = { viewModel.patrolTerritory(it) },
            onInvestFacility = { code, id -> viewModel.investTerritoryFacility(code, id) },
            onSetTribute = { code, rate -> viewModel.setTerritoryTribute(code, rate) },
            onCallSupport = { viewModel.callTerritorySupport(it) },
            tabIndex = inner
        )

        FederationTab.ADMIN -> AdminTierScreen(
            state = state,
            onPromote = { viewModel.promoteAdminTier() },
            onPerform = { menuId ->
                viewModel.performAdminMenu(menuId)
                val menu = com.game.slg.core.region.AdminMenu.byId(menuId)
                val target = menu?.targetTabId?.let { id ->
                    MainTab.entries.firstOrNull { it.name == id }
                }
                if (menu?.kind == com.game.slg.core.region.AdminActionKind.NAVIGATE && target != null) {
                    viewModel.openTab(target, menu.targetSub, menu.targetInner)
                }
            }
        )
    }
}

/** 안쪽 선택 줄 — 기술 계통 · 의회 안건/리더 · 사건 3종 */
@Composable
fun SlgInlineTabs(
    labels: List<String>,
    selectedIndex: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    badges: List<Int> = emptyList(),
    icons: List<String> = emptyList(),
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val badge = badges.getOrElse(index) { 0 }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) accent.copy(alpha = 0.22f) else SlgColors.SurfaceAlt)
                    .border(
                        1.dp,
                        if (selected) accent.copy(alpha = 0.8f) else SlgColors.Line.copy(alpha = 0.6f),
                        RoundedCornerShape(50)
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    val icon = icons.getOrElse(index) { "" }
                    if (icon.isNotBlank()) Text(icon, fontSize = SlgType.LABEL)
                    Text(
                        label,
                        color = if (selected) accent else SlgColors.Muted,
                        fontSize = SlgType.LABEL,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                if (badge > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
                            .size(15.dp)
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
