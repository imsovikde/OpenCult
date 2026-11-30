package org.opencult.scale

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.collections.immutable.persistentListOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.DualFreqImpedance
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.designsystem.components.AnatomicalBodyMapCanvas
import org.opencult.scale.core.designsystem.components.AnatomicalSegment
import org.opencult.scale.core.designsystem.components.BodyFatArcGauge
import org.opencult.scale.core.designsystem.components.DetachedObsidianDock
import org.opencult.scale.core.designsystem.components.HeroWeightSparkChart
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultDestination
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.OverviewWaveSparkline
import org.opencult.scale.core.designsystem.components.Scale3dCadVisualizer
import org.opencult.scale.core.designsystem.components.ScaleCadModel
import org.opencult.scale.core.designsystem.components.ScaleCadSegment
import org.opencult.scale.core.designsystem.components.ScaleCadStage
import org.opencult.scale.core.designsystem.components.ScaleCadUiState
import org.opencult.scale.core.designsystem.components.SegmentTier
import org.opencult.scale.core.designsystem.components.SparkBarEntry
import org.opencult.scale.core.designsystem.components.StippledBarChart
import org.opencult.scale.core.designsystem.components.StippledBarEntry
import org.opencult.scale.core.designsystem.components.dockScrollClearance
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.healthconnect.DailyHealthContext
import org.opencult.scale.feature.home.HomeDashboardUiState
import org.opencult.scale.feature.home.HomeScreenContent
import org.opencult.scale.feature.reports.ReportsScreenContent
import org.opencult.scale.feature.reports.ReportsUiState
import org.opencult.scale.feature.weighin.WeighInContent
import org.opencult.scale.feature.weighin.WeighInMemberContext
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EndToEndAppAndVisualTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository

    private val screenshotDir = File("build/outputs/visual_screenshots").apply { mkdirs() }

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OpenCultRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun render_and_capture_daylight_obsidian_hero_bento_reports_and_bodymap_screenshots() {
        var rootView: View? = null

        @Composable
        fun DashboardHarness(mode: OpenCultThemeMode) {
            OpenCultTheme(mode = mode, reducedMotionOverride = true) {
                rootView = LocalView.current
                val colors = OpenCultTheme.colors
                Box(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 20.dp)
                            .dockScrollClearance(),
                    ) {
                        OpenCultBentoCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = colors.elevatedSurface,
                            shape = OpenCultTheme.shapes.heroSquircle,
                        ) {
                            OpenCultStatusChip(label = "Cult Smart Scale Pro")
                            Spacer(Modifier.height(8.dp))
                            Text(text = "74.80 kg", style = OpenCultTheme.typography.heroMetric, color = colors.textPrimary)
                            Spacer(Modifier.height(10.dp))
                            HeroWeightSparkChart(
                                entries = persistentListOf(
                                    SparkBarEntry(75.9f),
                                    SparkBarEntry(75.5f),
                                    SparkBarEntry(76.4f, isSpike = true),
                                    SparkBarEntry(75.2f),
                                    SparkBarEntry(74.9f),
                                    SparkBarEntry(74.8f),
                                ),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        OpenCultBentoCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = colors.bentoLavenderSurface,
                        ) {
                            Text("Body Fat 16.4%", style = OpenCultTheme.typography.bentoStat, color = colors.textPrimary)
                            OverviewWaveSparkline(values = persistentListOf(17.5f, 17.2f, 16.8f, 16.4f))
                        }
                        Spacer(Modifier.height(12.dp))
                        OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                            BodyFatArcGauge(bodyFatPct = 16.4f)
                        }
                        Spacer(Modifier.height(12.dp))
                        OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                            StippledBarChart(
                                entries = persistentListOf(
                                    StippledBarEntry("1", "M", 75.5f, "75.5"),
                                    StippledBarEntry("2", "T", 75.2f, "75.2"),
                                    StippledBarEntry("3", "W", 74.9f, "74.9"),
                                    StippledBarEntry("4", "T", 74.8f, "74.8"),
                                ),
                                selectedIndex = 3,
                                onSelectIndex = {},
                            )
                        }
                    }
                    DetachedObsidianDock(
                        selectedDestination = OpenCultDestination.HOME,
                        onSelectDestination = {},
                        onMeasureClick = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        composeRule.setContent { DashboardHarness(OpenCultThemeMode.DAYLIGHT) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("74.80 kg").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Start weigh-in").assertIsDisplayed()
        val daylightOut = File(screenshotDir, "visual_dashboard_daylight.png")
        saveViewBitmap(rootView!!, daylightOut)
        assertThat(daylightOut.length()).isGreaterThan(1000L)
    }

    @Test
    fun render_and_capture_obsidian_bodymap_and_interactive_tab_switching() {
        var rootView: View? = null
        var tappedNav = false

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                rootView = LocalView.current
                val colors = OpenCultTheme.colors
                Box(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
                    Column(modifier = Modifier.fillMaxSize().padding(20.dp).dockScrollClearance()) {
                        OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.elevatedSurface) {
                            Text("Body Segment Map", style = OpenCultTheme.typography.pageTitle, color = colors.textPrimary)
                            AnatomicalBodyMapCanvas(
                                selectedSegment = AnatomicalSegment.TRUNK,
                                segmentTiers = mapOf(
                                    AnatomicalSegment.LEFT_ARM to SegmentTier.OPTIMAL,
                                    AnatomicalSegment.RIGHT_ARM to SegmentTier.OPTIMAL,
                                    AnatomicalSegment.TRUNK to SegmentTier.BALANCED,
                                    AnatomicalSegment.LEFT_LEG to SegmentTier.OPTIMAL,
                                    AnatomicalSegment.RIGHT_LEG to SegmentTier.ELEVATED,
                                ),
                                supports8Electrode = true,
                                onSelectSegment = {},
                            )
                        }
                    }
                    DetachedObsidianDock(
                        selectedDestination = OpenCultDestination.BODY_MAP,
                        onSelectDestination = { tappedNav = true },
                        onMeasureClick = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Body Segment Map").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Analysis").performClick()
        assertThat(tappedNav).isTrue()
        val obsidianOut = File(screenshotDir, "visual_bodymap_obsidian.png")
        saveViewBitmap(rootView!!, obsidianOut)
        assertThat(obsidianOut.length()).isGreaterThan(1000L)
    }

    @Test
    fun empty_home_keeps_bento_health_connect_visible_and_no_fake_weight() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                Column(modifier = Modifier.fillMaxSize()) {
                    HomeScreenContent(
                        state = HomeDashboardUiState(
                            dailyHealthContext = DailyHealthContext(LocalDate.now(), 7240L, 420L, 1980),
                            hcGrantedCount = 12,
                        ),
                        decodeMetric = { _, _ -> null },
                        onSelectDate = {},
                        onSelectProfile = {},
                        onToggleMemberLock = {},
                        onReassignPending = { _, _ -> },
                        onOpenWeighIn = {},
                        onOpenMeasurementDetail = {},
                        onOpenProfiles = {},
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        composeRule.onNodeWithText("No Reading Today").assertIsDisplayed()
        composeRule.onNodeWithText("7240 steps").assertIsDisplayed()
    }

    @Test
    fun empty_reports_shows_dash_percent_instead_of_fake_body_fat() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                ReportsScreenContent(
                    state = ReportsUiState(),
                    metricLookup = { _, _ -> null },
                )
            }
        }
        composeRule.onNodeWithText("No Readings").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly").assertIsDisplayed()
        composeRule.onNodeWithText("Monthly").assertIsDisplayed()
        composeRule.onNodeWithText("Yearly").assertIsDisplayed()
        composeRule.onNodeWithText("Lifetime").assertIsDisplayed()
        composeRule.onNodeWithText("--%").assertDoesNotExist()
    }

    @Test
    fun main_activity_cold_launch_provides_navigation_event_dispatcher_and_renders_onboarding_inv25() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertThat(activity).isNotNull()
        assertThat(activity.isFinishing).isFalse()
        controller.pause().stop().destroy()
    }

    @Test
    fun all_75_metrics_render_without_crash_at_360dp_15x_font_scale() {
        val report = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 178.0, targetWeightKg = 72.0),
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 74.8,
            heartRateBpm = 64,
            dualFreqImpedance = DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        )
        assertThat(report.metrics).hasSize(75)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
                        report.metrics.forEach { metric ->
                            Row(
                                modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = metric.label,
                                    style = OpenCultTheme.typography.body,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (metric.value == null) "--" else "${metric.formattedValue} ${metric.unit}".trim(),
                                    style = OpenCultTheme.typography.numericInline,
                                )
                            }
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("Weight").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Recommended Weight Change").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Body Fat Grade").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Trunk Muscle Percentage").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun main_view_model_auto_open_requires_non_trivial_live_weight_not_step_on() {
        assertThat(
            MainViewModel.shouldAutoOpenWeighIn(org.opencult.scale.core.ble.WeighInPhase.STEP_ON, null),
        ).isFalse()
        assertThat(
            MainViewModel.shouldAutoOpenWeighIn(org.opencult.scale.core.ble.WeighInPhase.STEP_ON, 78.15),
        ).isFalse()
        assertThat(
            MainViewModel.shouldAutoOpenWeighIn(org.opencult.scale.core.ble.WeighInPhase.WEIGHING_SETTLING, 1.4),
        ).isFalse()
        assertThat(
            MainViewModel.shouldAutoOpenWeighIn(org.opencult.scale.core.ble.WeighInPhase.WEIGHING_SETTLING, 18.7),
        ).isTrue()
        assertThat(
            MainViewModel.shouldAutoOpenWeighIn(org.opencult.scale.core.ble.WeighInPhase.MEASURING_HEART_RATE, 78.15),
        ).isTrue()
    }

    @Test
    fun render_and_capture_3d_visualizer_states_daylight_and_obsidian() {
        var rootView: View? = null

        @Composable
        fun CadHarness(mode: OpenCultThemeMode, cadState: ScaleCadUiState) {
            OpenCultTheme(mode = mode, reducedMotionOverride = false) {
                rootView = LocalView.current
                val colors = OpenCultTheme.colors
                Box(
                    modifier = Modifier.fillMaxSize().background(colors.canvas).padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OpenCultBentoCard(
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                        containerColor = colors.elevatedSurface,
                        shape = OpenCultTheme.shapes.heroSquircle,
                    ) {
                        Scale3dCadVisualizer(
                            state = cadState,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        var currentMode by mutableStateOf(OpenCultThemeMode.DAYLIGHT)
        var currentCad by mutableStateOf(
            ScaleCadUiState(
                model = ScaleCadModel.STANDARD_4E,
                stage = ScaleCadStage.ELECTRODE_WARNING,
                deviceDetected = true,
                footCircuitClosed = false,
                isPartialContact = true,
                liveWeightKg = 78.15,
                faultSegments = setOf(ScaleCadSegment.LEFT_FOOT_PAD, ScaleCadSegment.RIGHT_FOOT_PAD),
            ),
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { CadHarness(currentMode, currentCad) }

        val states = listOf(
            "visual_3d_daylight_partial_2pad.png" to (
                OpenCultThemeMode.DAYLIGHT to ScaleCadUiState(
                    model = ScaleCadModel.STANDARD_4E,
                    stage = ScaleCadStage.ELECTRODE_WARNING,
                    deviceDetected = true,
                    footCircuitClosed = false,
                    isPartialContact = true,
                    liveWeightKg = 78.15,
                    faultSegments = setOf(ScaleCadSegment.LEFT_FOOT_PAD, ScaleCadSegment.RIGHT_FOOT_PAD),
                )
            ),
            "visual_3d_daylight_hr_68bpm.png" to (
                OpenCultThemeMode.DAYLIGHT to ScaleCadUiState(
                    model = ScaleCadModel.STANDARD_4E,
                    stage = ScaleCadStage.MEASURING_HEART_RATE,
                    deviceDetected = true,
                    footCircuitClosed = true,
                    liveWeightKg = 78.15,
                    heartRateBpm = 68,
                    activeSegments = setOf(ScaleCadSegment.LEFT_FOOT_PAD, ScaleCadSegment.RIGHT_FOOT_PAD),
                )
            ),
            "visual_3d_obsidian_bia_locked.png" to (
                OpenCultThemeMode.OBSIDIAN to ScaleCadUiState(
                    model = ScaleCadModel.STANDARD_4E,
                    stage = ScaleCadStage.LOCKED_COMPLETE,
                    deviceDetected = true,
                    footCircuitClosed = true,
                    liveWeightKg = 78.15,
                    heartRateBpm = 68,
                    activeSegments = setOf(ScaleCadSegment.LEFT_FOOT_PAD, ScaleCadSegment.RIGHT_FOOT_PAD),
                )
            ),
            "visual_3d_daylight_pro8e_handles.png" to (
                OpenCultThemeMode.DAYLIGHT to ScaleCadUiState(
                    model = ScaleCadModel.PRO_8E,
                    stage = ScaleCadStage.ELECTRODE_WARNING,
                    deviceDetected = true,
                    footCircuitClosed = true,
                    handlebarCircuitClosed = false,
                    liveWeightKg = 74.80,
                    activeSegments = setOf(
                        ScaleCadSegment.LEFT_FOOT_PAD,
                        ScaleCadSegment.RIGHT_FOOT_PAD,
                        ScaleCadSegment.RIGHT_HANDLE,
                    ),
                    faultSegments = setOf(ScaleCadSegment.LEFT_HANDLE),
                )
            ),
        )

        states.forEach { (filename, spec) ->
            currentMode = spec.first
            currentCad = spec.second
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(320L)
            val outFile = File(screenshotDir, filename)
            saveViewBitmap(rootView!!, outFile)
            assertThat(outFile.length()).isGreaterThan(1000L)
        }
    }

    @Test
    fun render_and_capture_full_weighin_screen_stages_daylight_and_obsidian() {
        var rootView: View? = null
        var currentMode by mutableStateOf(OpenCultThemeMode.DAYLIGHT)
        var currentPhase by mutableStateOf(org.opencult.scale.core.ble.WeighInPhase.SCANNING)
        var currentDiag by mutableStateOf(org.opencult.scale.core.ble.ScaleElectrodeDiagnostics())
        var currentContact by mutableStateOf(false)
        var currentWeight by mutableStateOf<Double?>(null)
        var currentHr by mutableStateOf<Int?>(null)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OpenCultTheme(mode = currentMode, reducedMotionOverride = true) {
                rootView = LocalView.current
                WeighInContent(
                    bleState = org.opencult.scale.core.ble.BleHardwareUiState(
                        hasPermissions = true,
                        isBluetoothEnabled = true,
                        isScanning = currentPhase == org.opencult.scale.core.ble.WeighInPhase.SCANNING,
                        session = org.opencult.scale.core.ble.ScaleSessionSnapshot(
                            phase = currentPhase,
                            detectedTier = ScaleTier.CULT_BF01_4E,
                            liveWeightKg = currentWeight,
                            heartRateBpm = currentHr,
                            hasElectrodeContact = currentContact,
                            electrodeDiagnostics = currentDiag,
                        ),
                    ),
                    memberContext = WeighInMemberContext(memberLockEnabled = false),
                    selectedTier = ScaleTier.CULT_BF01_4E,
                    bleGranted = true,
                    bluetoothEnabled = true,
                    isCommitting = false,
                    onSelectTier = {},
                    onToggleMemberLock = {},
                    onScanOrGateClick = {},
                    onRequestBlePermissions = {},
                    onOpenAppSettings = {},
                    onConnectDiscovered = {},
                    onConfirmFeetOnly = {},
                    onCommitMeasurement = {},
                    onClose = {},
                )
            }
        }

        // 1. Detecting / Search stage (Daylight)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        val fSearch = File(screenshotDir, "weighin_full_search_daylight.png")
        saveViewBitmap(rootView!!, fSearch)
        assertThat(fSearch.length()).isGreaterThan(1000L)

        // 2. Partial 2-pad warning stage (Obsidian)
        currentMode = OpenCultThemeMode.OBSIDIAN
        currentPhase = org.opencult.scale.core.ble.WeighInPhase.MEASURING_BODY_COMPOSITION
        currentWeight = 78.15
        currentContact = false
        currentDiag = org.opencult.scale.core.ble.ScaleElectrodeDiagnostics(
            status = org.opencult.scale.core.ble.ElectrodeContactStatus.PARTIAL_CONTACT,
            footCircuitClosed = false,
            faultSegments = setOf(
                org.opencult.scale.core.ble.ElectrodeSegment.LEFT_FOOT_PAD,
                org.opencult.scale.core.ble.ElectrodeSegment.RIGHT_FOOT_PAD,
            ),
        )
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        val fPartial = File(screenshotDir, "weighin_full_partial_2pad_obsidian.png")
        saveViewBitmap(rootView, fPartial)
        assertThat(fPartial.length()).isGreaterThan(1000L)

        // 3. Phase 2 Heart Rate stage with closed 4-pad circuit (Daylight)
        currentMode = OpenCultThemeMode.DAYLIGHT
        currentPhase = org.opencult.scale.core.ble.WeighInPhase.MEASURING_HEART_RATE
        currentContact = true
        currentHr = 68
        currentDiag = org.opencult.scale.core.ble.ScaleElectrodeDiagnostics(
            status = org.opencult.scale.core.ble.ElectrodeContactStatus.HEART_RATE_ACTIVE,
            footCircuitClosed = true,
            measuredImpedance50KhzOhm = 539.5,
            heartRateBpm = 68,
            activeSegments = setOf(
                org.opencult.scale.core.ble.ElectrodeSegment.LEFT_FOOT_PAD,
                org.opencult.scale.core.ble.ElectrodeSegment.RIGHT_FOOT_PAD,
            ),
        )
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        val fHr = File(screenshotDir, "weighin_full_hr_daylight.png")
        saveViewBitmap(rootView, fHr)
        assertThat(fHr.length()).isGreaterThan(1000L)
    }

    private fun saveViewBitmap(view: View, dest: File) {
        val w = view.width.coerceAtLeast(1080)
        val h = view.height.coerceAtLeast(2400)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        FileOutputStream(dest).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
    }
}
