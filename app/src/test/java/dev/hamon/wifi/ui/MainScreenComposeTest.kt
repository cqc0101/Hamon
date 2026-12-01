package dev.hamon.wifi.ui

import android.graphics.Bitmap
import android.view.View
import android.view.PixelCopy
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import dev.hamon.wifi.data.ScanNotice
import dev.hamon.wifi.data.WifiScannerState
import dev.hamon.wifi.data.OuiLoadState
import dev.hamon.wifi.update.UpdateState
import dev.hamon.wifi.update.GitHubRelease
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import androidx.compose.runtime.*
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsSelected
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainScreenComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(destination: MainDestination = MainDestination.ACCESS_POINTS, notice: ScanNotice = ScanNotice.NONE) {
        compose.setContent {
            HamonTheme { MainScreen(PreviewFixtures.scannerState.copy(notice = notice),
                setOf(PreviewFixtures.CONNECTED_BSSID), {}, {}, {}, {}, {}, initialDestination = destination) }
        }
    }

    @Test fun listFiltersSearchAndSortMenuAreInteractive() {
        show()
        compose.onNodeWithTag("ap_count").assertTextEquals("8 AP")
        save("Hamon-AP-list.png")
        compose.onNodeWithTag("filter_GHZ_2_4").performClick()
        compose.onNodeWithTag("visible_count").assertTextEquals("显示 4 / 8")
        compose.onNodeWithTag("filter_ALL").performClick()
        compose.onNodeWithTag("search").performTextInput("Lab")
        compose.onNodeWithTag("visible_count").assertTextEquals("显示 1 / 8")
        compose.onNodeWithTag("sort").performClick()
        compose.onNodeWithTag("sort_CHANNEL").performClick()
        compose.onNodeWithTag("ap_A2:10:20:30:40:06").assertExists()
    }

    @Test fun graphBandSwitchAnd6GhzSpectrumWork() {
        show(MainDestination.SPECTRUM)
        compose.onNodeWithTag("channel_graph").assertExists()
        save("Hamon-spectrum-24.png")
        compose.onNodeWithTag("graph_GHZ_5").performClick()
        compose.onNodeWithTag("channel_graph").assertExists()
        save("Hamon-spectrum-5.png")
        compose.onNodeWithTag("filter_GHZ_6").performClick()
        compose.onNodeWithTag("channel_graph").assertExists()
        save("Hamon-spectrum-6.png")
        compose.onNodeWithTag("visible_count").assertTextEquals("显示 1 / 8")
        compose.onNodeWithTag("nav_list").performClick()
        compose.onNodeWithTag("ap_A2:10:20:30:40:08").assertExists()
    }

    @Test fun analysisAndExportActionsUseTheRightData() {
        var exported = -1
        compose.setContent { HamonTheme { MainScreen(PreviewFixtures.scannerState, emptySet(), {}, {}, {}, {}, {},
            onExport = { exported = it.size }, vendorLookup = { "预览厂商" }) } }
        compose.onNodeWithTag("filter_GHZ_2_4").performClick()
        compose.onNodeWithTag("nav_analysis").performClick()
        compose.onNodeWithText("最佳信道参考").assertExists()
        save("Hamon-channel-analysis.png")
        compose.onNodeWithTag("nav_list").performClick()
        compose.onNodeWithTag("visible_count").assertTextEquals("显示 4 / 8")
        compose.onNodeWithTag("refresh").assertExists()
        compose.onNodeWithContentDescription("导出当前列表").performClick()
        assertEquals(4, exported)
    }

    @Test fun settingsRootAndGitHubUpdateActionsAreWired() {
        var root = false
        var checks = 0
        var downloads = 0
        compose.setContent { HamonTheme { SettingsScreen(false, "标准 WifiManager 模式", OuiLoadState(true, 5310),
            UpdateState(message = "发现 v0.4.0", release = GitHubRelease("v0.4.0", "https://github.com/cqc0101/Hamon/releases/download/v0.4.0/Hamon.apk", "a".repeat(64), 12000)),
            onBack = {}, onRoot = { root = it }, onCheck = { checks++ }, onDownload = { downloads++ }, onInstall = {}) } }
        compose.onNodeWithTag("root_mode").performScrollTo().performClick()
        compose.onNodeWithTag("check_updates").performScrollTo().performClick()
        compose.onNodeWithTag("download_update").performClick()
        assertEquals(true, root)
        assertEquals(1, checks)
        assertEquals(1, downloads)
        save("Hamon-settings.png")
    }

    @Test fun rejectedScanShowsAnActionableBanner() {
        show(notice = ScanNotice.SYSTEM_REJECTED)
        compose.onNodeWithTag("status_banner").assertExists()
        save("Hamon-scan-status.png")
    }

    @Test fun bottomSettingsSwitchesAllPalettesAndPreservesNavigation() {
        var mode by mutableStateOf(ThemeMode.DARK)
        var accent by mutableStateOf(ThemeAccent.ICE)
        compose.setContent {
            HamonTheme(mode.isDark(false), accent) {
                MainScreen(PreviewFixtures.scannerState, emptySet(), {}, {}, {}, {}, {},
                    settingsContent = {
                        SettingsScreen(false, "标准 WifiManager 模式", OuiLoadState(true, 5310), UpdateState(),
                            {}, {}, {}, {}, {}, themeMode = mode, accent = accent,
                            onThemeMode = { mode = it }, onAccent = { accent = it }, embedded = true)
                    })
            }
        }
        compose.onNodeWithTag("nav_settings").performClick().assertIsSelected()
        ThemeAccent.entries.forEach { choice ->
            compose.onNodeWithTag("theme_accent_${choice.name}").performScrollTo().performClick()
            save("Hamon-theme-dark-${choice.name.lowercase()}.png")
        }
        compose.onNodeWithTag("theme_mode_LIGHT").performClick()
        ThemeAccent.entries.forEach { choice ->
            compose.onNodeWithTag("theme_accent_${choice.name}").performScrollTo().performClick()
            save("Hamon-theme-light-${choice.name.lowercase()}.png")
        }
        assertEquals(ThemeMode.LIGHT, mode)
        compose.onNodeWithTag("nav_graph").performClick()
        compose.onNodeWithTag("channel_graph").assertExists()
        compose.onNodeWithTag("nav_settings").performClick()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("nav_graph").assertIsSelected()
    }

    @Test fun bottomNavigationCommitsOnlyTheFinalDragPositionAndHandlesCancellation() {
        show()
        val navigation = compose.onNodeWithTag("prism_navigation")
        navigation.performTouchInput {
            down(Offset(width * .125f, centerY))
            moveTo(Offset(width * .52f, centerY))
        }
        compose.onNodeWithTag("nav_list").assertIsSelected()
        save("Hamon-navigation-drag.png")
        navigation.performTouchInput {
            moveTo(Offset(width * .88f, centerY))
            moveTo(Offset(width * .37f, centerY))
            up()
        }
        compose.onNodeWithTag("nav_graph").assertIsSelected()
        compose.onNodeWithTag("channel_graph").assertExists()
        navigation.performTouchInput {
            down(Offset(width * .38f, centerY))
            moveTo(Offset(width * .88f, centerY))
            cancel()
        }
        compose.onNodeWithTag("nav_graph").assertIsSelected()
        compose.onNodeWithTag("nav_settings").performClick().assertIsSelected()
    }

    @Test fun missingPermissionBannerRoutesToPermissionRequestAndSettings() {
        var requests = 0
        var settings = 0
        compose.setContent {
            HamonTheme { MainScreen(WifiScannerState(), onRequestPermissions = { requests++ },
                onOpenAppSettings = { settings++ }, onOpenLocationSettings = {}, onOpenWifiSettings = {}, onScan = {}) }
        }
        compose.onNodeWithText("授权").performClick()
        compose.onNode(hasText("设置") and hasAnyAncestor(hasTestTag("status_banner"))).performClick()
        assertEquals(1, requests)
        assertEquals(1, settings)
        save("Hamon-permission-status.png")
    }

    private fun save(name: String) {
        val directory = File(requireNotNull(System.getProperty("hamon.preview.dir"))).apply { mkdirs() }
        var result: Int? = null
        lateinit var bitmap: Bitmap
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(compose.activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        }
        compose.runOnIdle {
            assertEquals(PixelCopy.SUCCESS, result)
            File(directory, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
