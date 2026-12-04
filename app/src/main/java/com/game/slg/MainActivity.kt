package com.game.slg

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.game.slg.core.map.MapViewport
import com.game.slg.core.map.TerritoryMapLayout
import com.game.slg.ui.AdjacentActionSheetOverlay
import com.game.slg.ui.AndroidCampaignStore
import com.game.slg.ui.GameStage
import com.game.slg.ui.LordSelectScreen
import com.game.slg.ui.MainNavigationState
import com.game.slg.ui.MainTab
import com.game.slg.ui.RegionSelectScreen
import com.game.slg.ui.SlgBottomNav
import com.game.slg.ui.SlgColors
import com.game.slg.ui.SlgGameState
import com.game.slg.ui.SlgGameViewModel
import com.game.slg.ui.SlgNotifier
import com.game.slg.ui.RegionDetailMapOverlay
import com.game.slg.ui.SlgInfoOverlay
import com.game.slg.ui.SlgIntroScreen
import com.game.slg.ui.SlgMainScreen
import com.game.slg.ui.SlgTabSurface
import com.game.slg.ui.SubMenuBadges
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat

/**
 * 「단일 연방의 황혼」 — 2020년대 대한민국 자치구 영지전.
 *
 * 화면 흐름
 *  · 인트로(4장면) → 시작 지역 선택 → AI 리더 인계 → 메인
 *  · 하단 탭 5개: 지도 / 영지 / 영웅 / 작전 / 외교
 *  · 그 안의 상단 탭이 세부 화면을 나누고, 글씨를 키운 만큼 한 화면 항목을 줄인다.
 */
class MainActivity : ComponentActivity() {
    private lateinit var gameViewModel: SlgGameViewModel
    lateinit var notifier: SlgNotifier
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameViewModel = SlgGameViewModel(store = AndroidCampaignStore(applicationContext))
        notifier = SlgNotifier(applicationContext)
        notifier.ensureChannels()
        // 알림에서 앱을 열었으면 그 화면으로 바로 이동한다
        openTabFromIntent(intent)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = SlgColors.Brass,
                    background = SlgColors.Background,
                    surface = SlgColors.Surface,
                    onSurface = SlgColors.Text,
                    onBackground = SlgColors.Text
                )
            ) {
                SlgApp(gameViewModel, notifier)
            }
        }
    }

    /** 알림 탭으로 다시 들어왔을 때 — 인텐트가 가리키는 탭을 연다 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTabFromIntent(intent)
    }

    private fun openTabFromIntent(intent: Intent?) {
        val tabName = intent?.getStringExtra(SlgNotifier.EXTRA_TARGET_TAB) ?: return
        val tab = MainTab.entries.firstOrNull { it.name == tabName } ?: return
        val sub = intent.getIntExtra(SlgNotifier.EXTRA_TARGET_SUB, 0)
        val inner = intent.getIntExtra(SlgNotifier.EXTRA_TARGET_INNER, 0)
        // 지도 탭의 첫 칸이 메인 화면이다 — 다른 칸(작전·명부·전과)이면 연다
        if (tab != MainTab.MAP || sub != 0) gameViewModel.openTab(tab, sub, inner)
    }
}

@Composable
fun SlgApp(viewModel: SlgGameViewModel, notifier: SlgNotifier? = null) {
    val state by viewModel.uiState.collectAsState()
    val navigation by viewModel.navigation.collectAsState()
    var mapViewport by remember { mutableStateOf(MapViewport()) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var introIndex by rememberSaveable { mutableIntStateOf(0) }

    // 인트로로 돌아올 때(다시보기)는 항상 첫 장면부터
    LaunchedEffect(state.stage) {
        if (state.stage == GameStage.INTRO) introIndex = 0
    }

    // 통치 지역이 넓어져 작전 범위가 늘면 지도의 경계·배율을 그에 맞춰 보정한다 (v0.11.0)
    LaunchedEffect(state.effectiveUnlockedHop, state.stage) {
        if (state.stage != GameStage.PLAY) return@LaunchedEffect
        val previewHop = TerritoryMapLayout.previewHopOf(state.effectiveUnlockedHop)
        val extent = TerritoryMapLayout.worldHalfExtentFor(previewHop)
        val fitted = mapViewport.withWorldExtent(extent).fitPreview(previewHop)
        if (fitted != mapViewport) mapViewport = fitted
    }

    // 📊 정보 모달이 열려 있으면 뒤로가기는 모달만 닫는다
    BackHandler(enabled = infoOpen) { infoOpen = false }
    // 인접 지역 행동 시트가 열려 있으면 뒤로가기는 시트만 닫는다
    BackHandler(enabled = !infoOpen && state.adjacentSheet != null) {
        viewModel.closeAdjacentAction()
    }
    // 지역 세부맵이 열려 있으면 뒤로가기는 세부맵만 닫는다
    BackHandler(enabled = !infoOpen && state.adjacentSheet == null && state.regionDetailCode != null) {
        viewModel.closeRegionDetail()
    }
    // 상세 탭에서 뒤로가기 → 안쪽 화면 → 세그먼트 첫 칸 → 지도
    BackHandler(enabled = !infoOpen && state.stage == GameStage.PLAY && !navigation.isHome) {
        if (navigation.inner > 0) viewModel.selectInnerTab(0) else viewModel.backToMain()
    }
    // 리더 선택에서 뒤로가기 → 지역 선택
    BackHandler(enabled = !infoOpen && state.stage == GameStage.LORD_SELECT) {
        viewModel.backToRegionSelect()
    }
    // 지역 선택에서 뒤로가기 → 인트로
    BackHandler(enabled = !infoOpen && state.stage == GameStage.REGION_SELECT) {
        viewModel.replayIntro()
    }

    // 시스템 바 안전 인셋 — 하단 내버게이션 바에 버튼이 가리지 않는다
    Scaffold(
        containerColor = SlgColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            when (state.stage) {
                GameStage.INTRO -> SlgIntroScreen(
                    sceneIndex = introIndex,
                    onNext = { introIndex = (introIndex + 1).coerceAtMost(3) },
                    onSkip = {
                        introIndex = 0
                        viewModel.finishIntro()
                    }
                )

                GameStage.REGION_SELECT -> RegionSelectScreen(
                    onChoose = { code ->
                        viewModel.chooseStartRegion(code)
                        mapViewport = MapViewport()
                    },
                    onBack = { viewModel.replayIntro() }
                )

                GameStage.LORD_SELECT -> LordSelectScreen(
                    state = state,
                    onPick = { id ->
                        viewModel.chooseLord(id)
                        mapViewport = MapViewport()
                    },
                    onBack = { viewModel.backToRegionSelect() },
                    onChooseStartMode = { viewModel.chooseStartMode(it) },
                    onPickHero = { viewModel.pickHeroForStart(it) },
                    onRequestEmployment = { lordId ->
                        viewModel.requestEmployment(lordId)
                        if (viewModel.uiState.value.stage == GameStage.PLAY) {
                            mapViewport = MapViewport()
                        }
                    }
                )

                GameStage.PLAY -> PlaySurface(
                    state = state,
                    navigation = navigation,
                    viewModel = viewModel,
                    mapViewport = mapViewport,
                    onViewportChange = { mapViewport = it },
                    infoOpen = infoOpen,
                    onInfoOpenChange = { infoOpen = it }
                )
            }
        }
    }

    // 지속 시간 흐름 — 15초마다 시계를 점검해 절기를 자동으로 진행한다.
    // 앱을 닫아 둔 동안 흐른 시간은 다음 점검에서 한꺼번에 따라잡고 AI 대행 리포트를 남긴다.
    //
    // v0.12.0(2026-11-29): 화면이 멈춘(ON_STOP) 뒤에도 도는 루프를 막기 위해
    // repeatOnLifecycle(STARTED) 로 감쌌다. 앱을 배경으로 보내면 루프가 취소되고,
    // 다시 앞으로 나오면 그 사이 흐른 시간을 tickRealTime 이 미접속 경과로 따라잡는다.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(state.stage, state.playerLordId, lifecycleOwner) {
        if (state.stage != GameStage.PLAY) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.tickRealTime()
                delay(15_000L)
            }
        }
    }

    // v0.12.0 — POST_NOTIFICATIONS 권한을 존중하는 로컬 알림.
    //  · 플레이 화면에 들어왔을 때 아직 권한이 없으면 한 번만 묻는다.
    //  · 권한이 없으면 알림은 조용히 건너뛰고 게임은 그대로 진행된다.
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(state.stage) {
        if (state.stage != GameStage.PLAY || notifier == null) return@LaunchedEffect
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(state.localNotification) {
        val pending = state.localNotification ?: return@LaunchedEffect
        notifier?.post(pending)
        viewModel.consumeNotification()
    }
}

@Composable
private fun PlaySurface(
    state: SlgGameState,
    navigation: MainNavigationState,
    viewModel: SlgGameViewModel,
    mapViewport: MapViewport,
    onViewportChange: (MapViewport) -> Unit,
    infoOpen: Boolean,
    onInfoOpenChange: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            if (navigation.isHome) {
                SlgMainScreen(
                    state = state,
                    viewport = mapViewport,
                    onViewportChange = onViewportChange,
                    onSelectTerritory = { viewModel.selectTerritory(it) },
                    onOpenTab = { tab, sub, inner -> viewModel.openTab(tab, sub, inner) },
                    onAdvanceSeason = { viewModel.advanceSeason() },
                    onOpenInfo = { onInfoOpenChange(true) },
                    onDismissLevelUp = { viewModel.dismissLevelUp() },
                    onBoost = { viewModel.boostResource(it) },
                    onOpenRegionDetail = { viewModel.openRegionDetail() },
                    onAdjacentAction = { viewModel.openAdjacentAction(it) },
                    onConquestMode = { viewModel.resolveConquest(it) },
                    onDismissOfflineReport = { viewModel.dismissOfflineReport() }
                )
            } else {
                SlgTabSurface(
                    state = state,
                    navigation = navigation,
                    viewModel = viewModel,
                    onAdvanceSeason = { viewModel.advanceSeason() }
                )
            }
        }

        // 하단 탭 — 어느 화면에서든 한 번에 다른 탭으로 이동
        SlgBottomNav(
            selected = navigation.tab,
            badgeOf = { tab -> SubMenuBadges.tabBadge(state, tab) },
            onSelect = { tab ->
                if (tab == MainTab.MAP) viewModel.backToMain() else viewModel.openTab(tab, 0)
            }
        )
    }

    // 인접 지역 전투·외교·전략 시트 — 지도 하단 패널에서 열린다
    if (state.adjacentSheet != null) {
        AdjacentActionSheetOverlay(
            state = state,
            onClose = { viewModel.closeAdjacentAction() },
            onChallenge = { viewModel.challengeAdjacentLeader(it) },
            onDiplomacy = { viewModel.proposeAdjacentDiplomacy(it) },
            onStrategy = { viewModel.runAdjacentStrategy(it) },
            onSponsor = { viewModel.sponsorCoalitionBill(it) },
            onConquestMode = { viewModel.resolveConquest(it) }
        )
    }

    // 지역 세부맵 — 지도·탭 어느 화면에서든 위에 뜬다
    state.regionDetailBoard?.let { board ->
        RegionDetailMapOverlay(
            board = board,
            unionActive = state.union.active,
            onClose = { viewModel.closeRegionDetail() },
            onChallenge = { id ->
                viewModel.closeRegionDetail()
                viewModel.challengeRegionLord(id)
            }
        )
    }

    if (infoOpen) {
        SlgInfoOverlay(
            state = state,
            onClose = { onInfoOpenChange(false) },
            onOpenTab = { tab, sub, inner -> viewModel.openTab(tab, sub, inner) },
            onReplayIntro = { viewModel.replayIntro() },
            onRestart = { viewModel.restartCampaign() }
        )
    }
}
