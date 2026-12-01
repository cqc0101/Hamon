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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.hamon.wifi.data.ScanNotice
import dev.hamon.wifi.data.WifiScannerState
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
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

    @Test fun graphBandSwitchAnd6GhzFallbackWork() {
        show(MainDestination.SPECTRUM)
        compose.onNodeWithTag("channel_graph").assertExists()
        save("Hamon-spectrum-24.png")
        compose.onNodeWithTag("graph_GHZ_5").performClick()
        compose.onNodeWithTag("channel_graph").assertExists()
        save("Hamon-spectrum-5.png")
        compose.onNodeWithTag("filter_GHZ_6").performClick()
        compose.onNodeWithTag("visible_count").assertTextEquals("显示 1 / 8")
        compose.onNodeWithTag("nav_list").performClick()
        compose.onNodeWithTag("ap_A2:10:20:30:40:08").assertExists()
    }

    @Test fun rejectedScanShowsAnActionableBanner() {
        show(notice = ScanNotice.SYSTEM_REJECTED)
        compose.onNodeWithTag("status_banner").assertExists()
        save("Hamon-scan-status.png")
    }

    @Test fun missingPermissionBannerRoutesToPermissionRequestAndSettings() {
        var requests = 0
        var settings = 0
        compose.setContent {
            HamonTheme { MainScreen(WifiScannerState(), onRequestPermissions = { requests++ },
                onOpenAppSettings = { settings++ }, onOpenLocationSettings = {}, onOpenWifiSettings = {}, onScan = {}) }
        }
        compose.onNodeWithText("授权").performClick()
        compose.onNodeWithText("设置").performClick()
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
