package com.example

import com.example.review.InAppReviewAndShareManager

import androidx.activity.result.contract.ActivityResultContracts
import com.example.update.InAppUpdateController
import com.example.update.InAppUpdateHost

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.PlantDoctorService
import com.example.ai.configureAppCheck
import com.example.analytics.AppEventTracker
import com.example.data.AiQuotaManager
import com.example.data.BotanicalSpecies
import com.example.data.PlantRepository
import com.example.data.local.LeafCoachDatabase
import com.example.ui.components.EngagementPromptDialog
import com.example.ui.components.LeafCoachSplashOverlay
import com.example.ui.screens.CareQueueScreen
import com.example.ui.screens.GardenScreen
import com.example.ui.screens.PlantDetailScreen
import com.example.ui.screens.PlantDoctorScreen
import com.example.ui.screens.PlantFormBottomSheet
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.LeafCoachTheme
import com.example.ui.theme.StatusThriving
import com.example.util.NotificationHelper
import com.example.viewmodel.GardenViewModel
import com.example.viewmodel.PlantDoctorViewModel
import com.example.viewmodel.TriageAiUiState
import com.example.worker.MorningCheckInScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val ROUTE_TODAY = "today"
private const val ROUTE_DOCTOR = "doctor"
private const val ROUTE_GARDEN = "garden"
private const val ROUTE_TOOLS = "tools"
private const val ROUTE_PLANT_DETAIL = "plant/{plantId}"

private data class TopDestination(
    val route: String,
    val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_DESTINATIONS = listOf(
    TopDestination(ROUTE_TODAY, R.string.nav_today, Icons.Filled.WaterDrop, Icons.Outlined.WaterDrop),
    TopDestination(ROUTE_DOCTOR, R.string.nav_doctor, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    TopDestination(ROUTE_GARDEN, R.string.nav_garden, Icons.Filled.Eco, Icons.Outlined.Eco),
    TopDestination(ROUTE_TOOLS, R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build)
)

class MainActivity : ComponentActivity() {
    private lateinit var inAppReviewAndShareManager: InAppReviewAndShareManager

    private lateinit var inAppUpdateController: InAppUpdateController

    private val inAppUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.handleActivityResult(result.resultCode)
    }


    private lateinit var gardenViewModel: GardenViewModel
    private lateinit var doctorViewModel: PlantDoctorViewModel

    private val _lastNfcTagId = MutableStateFlow<String?>(null)
    private val _pendingNotificationPlantId = MutableStateFlow<Long?>(null)
    private var nfcAdapter: NfcAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        inAppReviewAndShareManager = InAppReviewAndShareManager(this).also {
            it.recordAppLaunch()
        }
        inAppUpdateController = InAppUpdateController(this).also {
            it.attach(inAppUpdateLauncher)
        }
        inAppUpdateController.checkForUpdates(manual = false, autoLaunchFlow = true)
        // STEP 1 (REQUIRED): Configure App Check with launch intent BEFORE UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val db = LeafCoachDatabase.getInstance(applicationContext)
        val repository = PlantRepository(db.dao())
        val doctorService = PlantDoctorService()
        val quotaManager = AiQuotaManager(applicationContext)
        val eventTracker = AppEventTracker(applicationContext, db.dao())
        eventTracker.startSessionIfNeeded()

        gardenViewModel = ViewModelProvider(
            this,
            GardenViewModel.Factory(applicationContext, db, repository, doctorService, quotaManager, eventTracker)
        )[GardenViewModel::class.java]

        doctorViewModel = ViewModelProvider(
            this,
            PlantDoctorViewModel.Factory(applicationContext, doctorService, repository, quotaManager, eventTracker)
        )[PlantDoctorViewModel::class.java]

        MorningCheckInScheduler.syncSchedule(applicationContext)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        extractNfcTagFromIntent(intent)
        extractNotificationDeepLink(intent)

        setContent {
            InAppUpdateHost(controller = inAppUpdateController) {

            LeafCoachTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                val isDark = isSystemInDarkTheme()
                val view = LocalView.current
                LaunchedEffect(isDark, showSplash) {
                    val useLightSystemBars = !isDark && !showSplash
                    enableEdgeToEdge(
                        statusBarStyle = if (useLightSystemBars) {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        },
                        navigationBarStyle = if (useLightSystemBars) {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        }
                    )
                    val controller = WindowInsetsControllerCompat(window, view)
                    controller.isAppearanceLightStatusBars = useLightSystemBars
                    controller.isAppearanceLightNavigationBars = useLightSystemBars
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LeafCoachAppShell(
                            gardenViewModel = gardenViewModel,
                            doctorViewModel = doctorViewModel,
                            lastNfcTagIdFlow = _lastNfcTagId.asStateFlow(),
                            pendingNotificationPlantIdFlow = _pendingNotificationPlantId.asStateFlow(),
                            onConsumeNotificationPlantId = { _pendingNotificationPlantId.value = null },
                            isSplashVisible = showSplash
                        )
                        LeafCoachSplashOverlay(
                            visible = showSplash,
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.resumeStalledUpdateIfNeeded()
        val adapter = nfcAdapter ?: return
        if (adapter.isEnabled) {
            val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_MUTABLE
            )
            runCatching { adapter.enableForegroundDispatch(this, pendingIntent, null, null) }
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableForegroundDispatch(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNfcTagFromIntent(intent)
        extractNotificationDeepLink(intent)
    }

    private fun extractNotificationDeepLink(intent: Intent?) {
        val plantId = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_PLANT_ID, -1L) ?: -1L
        if (plantId > 0L) {
            _pendingNotificationPlantId.value = plantId
        }
    }

    private fun extractNfcTagFromIntent(intent: Intent?) {
        val rawId = intent?.getByteArrayExtra(NfcAdapter.EXTRA_ID) ?: return
        if (rawId.isEmpty()) return
        val hexId = rawId.joinToString(":") { byte -> "%02X".format(byte) }
        _lastNfcTagId.value = hexId
        if (::gardenViewModel.isInitialized) {
            gardenViewModel.handleScannedNfcTag(hexId)
        }
    }

    override fun onStart() {
        super.onStart()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStart()
    }

    override fun onStop() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onDestroy()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeafCoachAppShell(
    gardenViewModel: GardenViewModel,
    doctorViewModel: PlantDoctorViewModel,
    lastNfcTagIdFlow: kotlinx.coroutines.flow.StateFlow<String?>,
    pendingNotificationPlantIdFlow: kotlinx.coroutines.flow.StateFlow<Long?>,
    onConsumeNotificationPlantId: () -> Unit,
    isSplashVisible: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val gardenState by gardenViewModel.gardenState.collectAsStateWithLifecycle()
    val allDiagnoses by gardenViewModel.allDiagnoses.collectAsStateWithLifecycle()
    val pendingDrafts by gardenViewModel.pendingDrafts.collectAsStateWithLifecycle()
    val quotaSnapshot by gardenViewModel.quotaSnapshot.collectAsStateWithLifecycle()
    val snapToAddState by gardenViewModel.snapToAddState.collectAsStateWithLifecycle()
    val recoveryState by gardenViewModel.recoveryState.collectAsStateWithLifecycle()
    val voiceCoachState by gardenViewModel.voiceCoachState.collectAsStateWithLifecycle()
    val lastNfcTagId by lastNfcTagIdFlow.collectAsStateWithLifecycle()
    val activeAutoPrompt by gardenViewModel.activeAutoPrompt.collectAsStateWithLifecycle()
    val promptDecision by gardenViewModel.promptDecisionSnapshot.collectAsStateWithLifecycle()
    val promptUserState by gardenViewModel.promptUserStateSnapshot.collectAsStateWithLifecycle()
    val recentAppEvents by gardenViewModel.recentAppEvents.collectAsStateWithLifecycle()
    val updateStatusMessage by gardenViewModel.updateStatusMessage.collectAsStateWithLifecycle()
    val roomMicroclimates by gardenViewModel.roomMicroclimates.collectAsStateWithLifecycle()
    val reminderSettings by gardenViewModel.reminderSettings.collectAsStateWithLifecycle()
    val lastBackupAtMillis by gardenViewModel.lastBackupAtMillis.collectAsStateWithLifecycle()
    val isBackupBusy by gardenViewModel.isBackupBusy.collectAsStateWithLifecycle()
    val doctorTriageState by doctorViewModel.triageState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showAddPlantSheet by remember { mutableStateOf(false) }
    var addPlantPrefill by remember { mutableStateOf<BotanicalSpecies?>(null) }

    LaunchedEffect(Unit) {
        gardenViewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        gardenViewModel.milestoneReached.collect { milestone ->
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.snackbar_milestone, milestone),
                actionLabel = context.getString(R.string.action_support),
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                gardenViewModel.openDonationDialog("milestone_$milestone")
            }
        }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute == ROUTE_DOCTOR || currentRoute == ROUTE_TOOLS) {
            gardenViewModel.refreshQuota()
        }
        if (currentRoute == ROUTE_TOOLS) {
            gardenViewModel.refreshDecisionPreview()
        }
    }

    LaunchedEffect(Unit) {
        gardenViewModel.nfcMatchedPlantId.collect { plantId ->
            navController.navigate("plant/$plantId") {
                launchSingleTop = true
            }
        }
    }

    val pendingNotifPlantId by pendingNotificationPlantIdFlow.collectAsStateWithLifecycle()
    LaunchedEffect(pendingNotifPlantId) {
        val plantId = pendingNotifPlantId
        if (plantId != null && plantId > 0L) {
            onConsumeNotificationPlantId()
            navController.navigate("plant/$plantId") {
                launchSingleTop = true
            }
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isTopLevelRoute = currentRoute in TOP_DESTINATIONS.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (isTopLevelRoute) {
                    TopAppBar(
                        title = {
                            val titleText = when (currentRoute) {
                                ROUTE_DOCTOR -> stringResource(R.string.doctor_title)
                                ROUTE_GARDEN -> stringResource(R.string.title_my_garden)
                                ROUTE_TOOLS -> stringResource(R.string.tools_title)
                                else -> stringResource(R.string.app_name)
                            }
                            val subtitleText = when (currentRoute) {
                                ROUTE_DOCTOR -> if (quotaSnapshot.isUsingByok) {
                                    stringResource(R.string.subtitle_byok_active)
                                } else {
                                    stringResource(
                                        R.string.subtitle_scans_today,
                                        quotaSnapshot.visionRemaining,
                                        quotaSnapshot.totalVisionAllowance
                                    )
                                }
                                ROUTE_GARDEN -> stringResource(R.string.subtitle_plants_count, gardenState.allPlants.size)
                                ROUTE_TOOLS -> stringResource(R.string.subtitle_tools)
                                else -> when {
                                    gardenState.allPlants.isEmpty() -> stringResource(R.string.subtitle_offline_care)
                                    gardenState.dueTodayOrOverdue.isEmpty() -> stringResource(R.string.subtitle_all_hydrated)
                                    else -> stringResource(R.string.subtitle_checks_due, gardenState.dueTodayOrOverdue.size)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_leafcoach_emblem_1796290687905),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                                AnimatedContent(
                                    targetState = titleText to subtitleText,
                                    transitionSpec = {
                                        fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith
                                            fadeOut(tween(130))
                                    },
                                    label = "topbar_title_transition"
                                ) { (title, subtitle) ->
                                    Column {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            if (promptUserState.isActiveSupporter) {
                                Surface(
                                    onClick = { gardenViewModel.openDonationDialog("header_badge") },
                                    color = StatusThriving.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .heightIn(min = 48.dp)
                                        .testTag("header_supporter_badge")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Verified,
                                            contentDescription = stringResource(R.string.cd_supporter_badge),
                                            tint = StatusThriving,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.badge_supporter),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = StatusThriving
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = { gardenViewModel.openDonationDialog("header_bar") },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("header_support_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Favorite,
                                        contentDescription = stringResource(R.string.cd_support_app),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            },
            bottomBar = {
                if (!useNavRail && isTopLevelRoute) {
                    Column {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            TOP_DESTINATIONS.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val badgeCount = when (dest.route) {
                                    ROUTE_TODAY -> gardenState.dueTodayOrOverdue.size
                                    ROUTE_DOCTOR -> pendingDrafts.size
                                    else -> 0
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        val destLabel = stringResource(dest.labelResId)
                                        BadgedBox(
                                            badge = {
                                                if (badgeCount > 0) {
                                                    Badge(
                                                        containerColor = if (dest.route == ROUTE_TODAY) {
                                                            MaterialTheme.colorScheme.secondary
                                                        } else {
                                                            MaterialTheme.colorScheme.primary
                                                        }
                                                    ) {
                                                        Text(if (badgeCount > 9) "9+" else "$badgeCount")
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = destLabel
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(dest.labelResId)) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && isTopLevelRoute) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = when (dest.route) {
                                ROUTE_TODAY -> gardenState.dueTodayOrOverdue.size
                                ROUTE_DOCTOR -> pendingDrafts.size
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    val destLabel = stringResource(dest.labelResId)
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(
                                                    containerColor = if (dest.route == ROUTE_TODAY) {
                                                        MaterialTheme.colorScheme.secondary
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    }
                                                ) {
                                                    Text(if (badgeCount > 9) "9+" else "$badgeCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = destLabel
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelResId)) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_TODAY,
                    enterTransition = {
                        fadeIn(tween(230, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(230, easing = FastOutSlowInEasing))
                    },
                    exitTransition = { fadeOut(tween(150)) },
                    popEnterTransition = {
                        fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = FastOutSlowInEasing))
                    },
                    popExitTransition = { fadeOut(tween(150)) },
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable(ROUTE_TODAY) {
                        CareQueueScreen(
                            state = gardenState,
                            voiceCoachState = voiceCoachState,
                            showDonationBanner = promptDecision.showHomeDonateBanner,
                            onOpenDonation = { gardenViewModel.openDonationDialog("home_banner") },
                            onDismissDonationBanner = { gardenViewModel.dismissDonationBanner("home_banner") },
                            onVoiceTranscript = { transcript, onSpeak ->
                                gardenViewModel.handleVoiceTranscript(transcript, onSpeak)
                            },
                            onDismissVoiceReply = { gardenViewModel.dismissVoiceReply() },
                            onWatered = { gardenViewModel.onWatered(it) },
                            onStillDamp = { gardenViewModel.onStillDamp(it) },
                            onDryEarly = { gardenViewModel.onDryEarly(it) },
                            onOpenPlantDetail = { plantId -> navController.navigate("plant/$plantId") },
                            onOpenAddPlant = { prefill ->
                                addPlantPrefill = prefill
                                showAddPlantSheet = true
                            },
                            onOpenPlantDoctor = { navigateTopLevel(ROUTE_DOCTOR) }
                        )
                    }

                    composable(ROUTE_DOCTOR) {
                        PlantDoctorScreen(
                            plants = gardenState.allPlants,
                            pastDiagnoses = allDiagnoses,
                            pendingDrafts = pendingDrafts,
                            doctorViewModel = doctorViewModel,
                            promptUserState = promptUserState,
                            onOpenDonation = { gardenViewModel.openDonationDialog("post_triage") },
                            onDismissDonationBanner = { gardenViewModel.dismissDonationBanner("post_triage") },
                            onDeleteDiagnosis = { gardenViewModel.deleteDiagnosis(it) },
                            onDeleteDraft = { gardenViewModel.deletePendingDraft(it) },
                            onClaimGraceCredits = { gardenViewModel.claimDailyGraceCredits() },
                            onEnableEcoLite = { gardenViewModel.setEcoLiteMode(true) },
                            onOpenQuotaSettings = { navigateTopLevel(ROUTE_TOOLS) },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    composable(ROUTE_GARDEN) {
                        GardenScreen(
                            plants = gardenState.allPlants,
                            roomMicroclimates = roomMicroclimates,
                            onToggleRoomRadiator = { room, enabled ->
                                gardenViewModel.toggleRoomRadiator(room, enabled)
                            },
                            onToggleRoomHumidifier = { room, enabled ->
                                gardenViewModel.toggleRoomHumidifier(room, enabled)
                            },
                            onOpenPlantDetail = { plantId -> navController.navigate("plant/$plantId") },
                            onOpenAddPlant = { prefill ->
                                addPlantPrefill = prefill
                                showAddPlantSheet = true
                            }
                        )
                    }

                    composable(ROUTE_TOOLS) {
                        ToolsScreen(
                            plants = gardenState.allPlants,
                            duePlants = gardenState.dueTodayOrOverdue,
                            roomMicroclimates = roomMicroclimates,
                            reminderSettings = reminderSettings,
                            lastBackupAtMillis = lastBackupAtMillis,
                            isBackupBusy = isBackupBusy,
                            lastScannedNfcTagId = lastNfcTagId,
                            quotaSnapshot = quotaSnapshot,
                            quotaResetCountdown = gardenViewModel.formattedQuotaResetCountdown(),
                            promptUserState = promptUserState,
                            promptDecision = promptDecision,
                            recentAppEvents = recentAppEvents,
                            updateStatusMessage = updateStatusMessage,
                            onToggleEcoLite = { gardenViewModel.setEcoLiteMode(it) },
                            onClaimGraceCredits = { gardenViewModel.claimDailyGraceCredits() },
                            onSaveByokKey = { gardenViewModel.saveByokKey(it) },
                            onToggleByok = { gardenViewModel.setByokEnabled(it) },
                            onClearByokKey = { gardenViewModel.clearByokKey() },
                            onSaveLightToPlant = { plant, lux, zone ->
                                gardenViewModel.saveLightReading(plant, lux, zone)
                            },
                            onSaveRoomLightToMicroclimate = { room, lux, zone ->
                                gardenViewModel.saveRoomLightReading(room, lux, zone)
                            },
                            onBindNfcTag = { plant, tagId ->
                                gardenViewModel.bindNfcTagToPlant(plant, tagId)
                            },
                            onUpdateMorningReminder = { enabled, hour, minute, quiet, perPlant ->
                                gardenViewModel.updateMorningReminder(enabled, hour, minute, quiet, perPlant)
                            },
                            onExportBackup = { uri -> gardenViewModel.exportGardenBackup(uri) },
                            onImportBackup = { uri, replace -> gardenViewModel.importGardenBackup(uri, replace) },
                            onShowSnackbar = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                            onShareApp = { gardenViewModel.onManualShareClicked(context) },
                            onRateApp = { gardenViewModel.onManualRateClicked(context) },
                            onCheckAppUpdates = { gardenViewModel.onManualCheckUpdatesClicked(context) },
                            onClearAppEventLog = { gardenViewModel.clearEventLog() },
                            onOpenDonationDialog = { gardenViewModel.openDonationDialog("tools_support") },
                            onOpenKofiDirect = { gardenViewModel.openKofiDonation(context) }
                        )
                    }

                    composable(
                        route = ROUTE_PLANT_DETAIL,
                        arguments = listOf(navArgument("plantId") { type = NavType.LongType }),
                        enterTransition = { slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(220)) },
                        exitTransition = { slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(180)) },
                        popEnterTransition = { fadeIn(tween(200)) },
                        popExitTransition = { slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)) }
                    ) { entry ->
                        val plantId = entry.arguments?.getLong("plantId") ?: -1L
                        val plant by remember(plantId) {
                            gardenViewModel.observePlant(plantId)
                        }.collectAsStateWithLifecycle(initialValue = null)
                        val logs by remember(plantId) {
                            gardenViewModel.observeCareLogs(plantId)
                        }.collectAsStateWithLifecycle(initialValue = emptyList())
                        val plantDiagnoses by remember(plantId) {
                            gardenViewModel.observeDiagnoses(plantId)
                        }.collectAsStateWithLifecycle(initialValue = emptyList())

                        LaunchedEffect(plantId) {
                            gardenViewModel.clearRecoveryState()
                        }

                        val matchedMicroclimate = remember(plant?.roomLocation, roomMicroclimates) {
                            val room = plant?.roomLocation?.trim()?.ifBlank { "Living Room" } ?: return@remember null
                            roomMicroclimates.firstOrNull { it.roomName.trim().equals(room, ignoreCase = true) }
                        }

                        PlantDetailScreen(
                            plant = plant,
                            roomMicroclimate = matchedMicroclimate,
                            careLogs = logs,
                            diagnoses = plantDiagnoses,
                            recoveryState = recoveryState,
                            onRunAiRecoveryCompare = { p, beforeDiag, afterUri ->
                                gardenViewModel.runAiRecoveryComparison(context, p, beforeDiag, afterUri)
                            },
                            onOfflineRecoveryCheck = { p, verdict, health ->
                                gardenViewModel.logOfflineRecoverySelfCheck(p, verdict, health)
                            },
                            onClearRecoveryState = { gardenViewModel.clearRecoveryState() },
                            onBack = { navController.popBackStack() },
                            onWatered = { gardenViewModel.onWatered(it) },
                            onStillDamp = { gardenViewModel.onStillDamp(it) },
                            onDryEarly = { gardenViewModel.onDryEarly(it) },
                            onLogFertilized = { gardenViewModel.logFertilized(it) },
                            onLogRepotted = { gardenViewModel.logRepotted(it) },
                            onDiagnosePlant = { p ->
                                doctorViewModel.selectLinkedPlant(p)
                                navigateTopLevel(ROUTE_DOCTOR)
                            },
                            onEditPlant = { existing, name, species, room, potMat, diameter, drainage, soil, baseDays, photoUri, notes ->
                                gardenViewModel.updatePlant(
                                    existing = existing,
                                    name = name,
                                    species = species,
                                    roomLocation = room,
                                    potMaterial = potMat,
                                    potDiameterInches = diameter,
                                    hasDrainage = drainage,
                                    soilMix = soil,
                                    baseWaterDays = baseDays,
                                    photoUri = photoUri,
                                    notes = notes
                                )
                            },
                            onDeletePlant = { p ->
                                gardenViewModel.deletePlant(p.id, p.name)
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddPlantSheet) {
        PlantFormBottomSheet(
            prefillSpecies = addPlantPrefill,
            roomMicroclimates = roomMicroclimates,
            snapToAddState = snapToAddState,
            onSnapToAddPhoto = { uri -> gardenViewModel.runSnapToAdd(context, uri) },
            onClearSnapToAdd = { gardenViewModel.clearSnapToAddState() },
            onDismiss = {
                gardenViewModel.clearSnapToAddState()
                showAddPlantSheet = false
            },
            onSaveNew = { name, species, room, potMat, diameter, drainage, soil, baseDays, sinceWater, photoUri, notes ->
                gardenViewModel.addPlant(
                    name = name,
                    species = species,
                    roomLocation = room,
                    potMaterial = potMat,
                    potDiameterInches = diameter,
                    hasDrainage = drainage,
                    soilMix = soil,
                    baseWaterDays = baseDays,
                    daysSinceLastWatered = sinceWater,
                    photoUri = photoUri,
                    notes = notes
                )
                showAddPlantSheet = false
            }
        )
    }

    val isAppBusy = isSplashVisible ||
        showAddPlantSheet ||
        doctorTriageState is TriageAiUiState.Analyzing
    val promptToShow = activeAutoPrompt
    if (promptToShow != null && !isAppBusy) {
        EngagementPromptDialog(
            prompt = promptToShow,
            isActiveSupporter = promptUserState.isActiveSupporter,
            onOpenPayPal = { url -> gardenViewModel.openPayPalDonation(context, url) },
            onCopyDonationLink = { label, url -> gardenViewModel.copyDonationLink(context, label, url) },
            onShareDonationLink = { url -> gardenViewModel.shareDonationLink(context, url) },
            onOpenKofi = { url -> gardenViewModel.openKofiDonation(context, url) },
            onActivateSupporter = { channel -> gardenViewModel.activateSupporterBadge(channel) },
            onAction = { type, action ->
                gardenViewModel.handlePromptAction(context, type, action)
            }
        )
    }
}
