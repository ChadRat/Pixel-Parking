package com.example

import android.location.Location
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.ParkingViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class TabSwitchCrashTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun getVm(): ParkingViewModel {
        val field = MainActivity::class.java.getDeclaredField("viewModel\$delegate")
        field.isAccessible = true
        return (field.get(composeTestRule.activity) as Lazy<*>).value as ParkingViewModel
    }

    private fun pumpFrames(durationMs: Long = 1200L) {
        val steps = (durationMs / 16L).toInt().coerceAtLeast(1)
        repeat(steps) {
            composeTestRule.mainClock.advanceTimeByFrame()
        }
    }

    @Test
    fun testTappingAndSwipingAllTabsInGreekDarkModeWithSpotsAndLocation() {
        composeTestRule.mainClock.autoAdvance = false
        pumpFrames(300L)

        val vm = getVm()
        composeTestRule.runOnUiThread {
            vm.dismissVehicleSelectionSheet()
            vm.dismissWhatsNewWindow()
            vm.setAppLanguage(AppLanguage.GREEK)
            vm.setThemeMode(AppThemeMode.DARK)
            vm.setOledMode(true)
            // Seed a real location
            val loc = Location("gps").apply {
                latitude = 40.6401
                longitude = 22.9444
                accuracy = 8f
                time = System.currentTimeMillis()
            }
            val locField = ParkingViewModel::class.java.getDeclaredField("_currentLocation")
            locField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (locField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<Location?>).value = loc

            repeat(6) { idx ->
                vm.saveCurrentLocationAsParking(
                    spotName = "Θέση Στάθμευσης ${idx + 1}",
                    floorLevel = "Επίπεδο ${idx % 3}",
                    note = "Σημείωση ${idx + 1}",
                    customLat = 40.6350 + idx * 0.001,
                    customLng = 22.9500 + idx * 0.001,
                    customAddress = "Εγνατία ${100 + idx * 10}",
                    forceSaveAnyway = true
                )
            }
        }
        pumpFrames(900L)

        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()

        // 1. Tap Waypoint
        composeTestRule.onNodeWithTag("nav_waypoint").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.COMPASS_RADAR, vm.selectedTab.value)
        composeTestRule.onNodeWithTag("waypoint_screen").assertIsDisplayed()

        // 2. Tap History (wait well past map close debounce timers)
        composeTestRule.onNodeWithTag("nav_history").performClick()
        pumpFrames(1800L)
        assertEquals(com.example.ui.viewmodel.AppTab.HISTORY, vm.selectedTab.value)
        composeTestRule.onNodeWithTag("history_screen").assertIsDisplayed()

        // 3. Tap Settings
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.SETTINGS, vm.selectedTab.value)

        // 4. Tap Dashboard (jump across 3 pages)
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.DASHBOARD, vm.selectedTab.value)
        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()

        // 5. Jump directly from Dashboard to Settings and back to History
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.SETTINGS, vm.selectedTab.value)
        composeTestRule.onNodeWithTag("nav_history").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.HISTORY, vm.selectedTab.value)
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.DASHBOARD, vm.selectedTab.value)

        // 6. Swipe left through all tabs
        composeTestRule.onNodeWithTag("home_screen").performTouchInput { swipeLeft() }
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.COMPASS_RADAR, vm.selectedTab.value)

        composeTestRule.onNodeWithTag("waypoint_screen").performTouchInput { swipeLeft() }
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.HISTORY, vm.selectedTab.value)

        composeTestRule.onNodeWithTag("history_screen").performTouchInput { swipeLeft() }
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.SETTINGS, vm.selectedTab.value)

        // 7. Rapid cross-tab clicks while animations are mid-flight
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        pumpFrames(48L)
        composeTestRule.onNodeWithTag("nav_history").performClick()
        pumpFrames(48L)
        composeTestRule.onNodeWithTag("nav_waypoint").performClick()
        pumpFrames(48L)
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        pumpFrames(48L)
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        pumpFrames(1500L)
        assertEquals(com.example.ui.viewmodel.AppTab.DASHBOARD, vm.selectedTab.value)
    }

    @Test
    fun testOpeningHistoryMapDoesNotCrash() {
        composeTestRule.mainClock.autoAdvance = false
        pumpFrames(300L)

        val vm = getVm()
        composeTestRule.runOnUiThread {
            vm.dismissVehicleSelectionSheet()
            vm.dismissWhatsNewWindow()
            vm.setAppLanguage(AppLanguage.GREEK)
            vm.setThemeMode(AppThemeMode.DARK)
            vm.setOledMode(true)
            val loc = Location("gps").apply {
                latitude = 40.6401
                longitude = 22.9444
                accuracy = 8f
                time = System.currentTimeMillis()
            }
            val locField = ParkingViewModel::class.java.getDeclaredField("_currentLocation")
            locField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (locField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<Location?>).value = loc

            repeat(4) { idx ->
                vm.saveCurrentLocationAsParking(
                    spotName = "Θέση Στάθμευσης ${idx + 1}",
                    floorLevel = "Επίπεδο ${idx % 3}",
                    note = "Σημείωση ${idx + 1}",
                    customLat = 40.6350 + idx * 0.001,
                    customLng = 22.9500 + idx * 0.001,
                    customAddress = "Εγνατία ${100 + idx * 10}",
                    forceSaveAnyway = true
                )
            }
        }
        pumpFrames(900L)

        // Go to History tab
        composeTestRule.onNodeWithTag("nav_history").performClick()
        pumpFrames(1200L)
        composeTestRule.onNodeWithTag("history_screen").assertIsDisplayed()

        // Tap History Map button
        composeTestRule.onNodeWithTag("history_open_map_button").performClick()
        pumpFrames(2000L)
        composeTestRule.onNodeWithTag("history_heatmap_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_map_bottom_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_map_scale_bar_pill").assertIsDisplayed()

        // Interact with 3-dot menu and My Location button on the opened History Map
        composeTestRule.onNodeWithTag("history_map_more_btn").performClick()
        pumpFrames(800L)
        composeTestRule.onNodeWithTag("history_map_more_btn").performClick()
        pumpFrames(800L)
        composeTestRule.onNodeWithTag("history_map_my_location_btn").performClick()
        pumpFrames(1200L)

        // Expand and collapse bottom sheet
        composeTestRule.onNodeWithTag("history_map_visible_count_text", useUnmergedTree = true).performClick()
        pumpFrames(600L)
        composeTestRule.onNodeWithTag("history_map_visible_count_text", useUnmergedTree = true).performClick()
        pumpFrames(600L)

        // Close History Map
        composeTestRule.onNodeWithTag("history_map_back_btn").performClick()
        pumpFrames(1200L)
        composeTestRule.onNodeWithTag("history_screen").assertIsDisplayed()

        // Re-open History Map a second time to verify clean GraphicsLayer/engine lifecycle recovery
        composeTestRule.onNodeWithTag("history_open_map_button").performClick()
        pumpFrames(1500L)
        composeTestRule.onNodeWithTag("history_heatmap_canvas").assertIsDisplayed()

        composeTestRule.onNodeWithTag("history_map_back_btn").performClick()
        pumpFrames(1200L)
        composeTestRule.onNodeWithTag("history_screen").assertIsDisplayed()
    }

    @Test
    fun testOpeningHistoryMapAcrossMapModesAndRapidReopenDoesNotCrash() {
        composeTestRule.mainClock.autoAdvance = false
        pumpFrames(300L)

        val vm = getVm()
        composeTestRule.runOnUiThread {
            vm.dismissVehicleSelectionSheet()
            vm.dismissWhatsNewWindow()
            vm.setAppLanguage(AppLanguage.GREEK)
            vm.setThemeMode(AppThemeMode.DARK)
            vm.setOledMode(true)
            val loc = Location("gps").apply {
                latitude = 40.6401
                longitude = 22.9444
                accuracy = 8f
                time = System.currentTimeMillis()
            }
            val locField = ParkingViewModel::class.java.getDeclaredField("_currentLocation")
            locField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (locField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<Location?>).value = loc

            repeat(5) { idx ->
                vm.saveCurrentLocationAsParking(
                    spotName = "Θέση ${idx + 1}",
                    floorLevel = "P${idx}",
                    note = "",
                    customLat = 40.6350 + idx * 0.0012,
                    customLng = 22.9480 + idx * 0.0012,
                    customAddress = "Τσιμισκή ${20 + idx * 5}",
                    forceSaveAnyway = true
                )
            }
        }
        pumpFrames(900L)

        composeTestRule.onNodeWithTag("nav_history").performClick()
        pumpFrames(1200L)
        composeTestRule.onNodeWithTag("history_screen").assertIsDisplayed()

        // Rapid open -> interact -> close cycles across Dark OLED, Light, and Dark modes
        repeat(3) { cycle ->
            if (cycle == 1) {
                composeTestRule.runOnUiThread {
                    vm.setThemeMode(AppThemeMode.LIGHT)
                }
            } else if (cycle == 2) {
                composeTestRule.runOnUiThread {
                    vm.setThemeMode(AppThemeMode.DARK)
                    vm.setOledMode(false)
                }
            }
            composeTestRule.onNodeWithTag("history_open_map_button").performClick()
            pumpFrames(900L)
            composeTestRule.onNodeWithTag("history_heatmap_canvas").assertIsDisplayed()
            composeTestRule.onNodeWithTag("history_map_back_btn").assertIsDisplayed()
            composeTestRule.onNodeWithTag("history_map_more_btn").assertIsDisplayed()
            composeTestRule.onNodeWithTag("history_map_my_location_btn").assertIsDisplayed()
            composeTestRule.onNodeWithTag("history_map_back_btn").performClick()
            pumpFrames(500L)
            composeTestRule.onNodeWithTag("history_screen").assertIsDisplayed()
        }
    }

    @Test
    fun testNavigationVoiceGuideLazyInitAndShutdownDoesNotCrash() {
        val voiceGuide = com.example.navigation.NavigationVoiceGuide(
            context = composeTestRule.activity,
            initialGreek = true
        )
        voiceGuide.setLanguage(false)
        voiceGuide.setLanguage(true)
        voiceGuide.isMuted = true
        voiceGuide.isMuted = false
        voiceGuide.reset()
        voiceGuide.shutdown()
    }
}

