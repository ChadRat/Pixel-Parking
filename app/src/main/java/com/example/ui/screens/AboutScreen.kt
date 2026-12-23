package com.example.ui.screens

import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.SquigglyLoadingInline
import com.example.ui.components.WearSealIconBadge
import com.example.ui.components.WearSideloadContent
import com.example.ui.components.getSettingsIconContainerShapeForIndex
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ProvideAdaptiveDimensions
import com.example.ui.viewmodel.ParkingViewModel
import com.example.util.AutoBackupFrequency
import com.example.util.BackupRestoreManager
import com.example.util.HapticHelper
import com.example.util.UpdateCheckResult
import com.example.util.UpdateManager
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private enum class AboutSubPage {
    MAIN,
    LICENSE,
    WEAR_SIDELOAD,
    BACKUP_RESTORE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(
    viewModel: ParkingViewModel,
    onDismiss: () -> Unit
) {
    ProvideAdaptiveDimensions {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val coroutineScope = rememberCoroutineScope()
        var currentSubPage by remember { mutableStateOf(AboutSubPage.MAIN) }
        val isInSubPage = currentSubPage != AboutSubPage.MAIN

        val configuration = LocalConfiguration.current
        val sheetHeight = (configuration.screenHeightDp.dp * 0.94f).coerceAtLeast(360.dp)

        val scheme = MaterialTheme.colorScheme
        val isDark = scheme.background.luminance() < 0.5f
        val sheetContainerColor = if (isDark) Color(0xFF111111) else scheme.surfaceContainerLow
        val dragHandleColor = if (isDark) {
            Color.White.copy(alpha = 0.45f)
        } else {
            scheme.onSurfaceVariant.copy(alpha = 0.4f)
        }

        val showWhatsNew by viewModel.showWhatsNew.collectAsStateWithLifecycle()
        val sheetBlurRadius by animateDpAsState(
            targetValue = if (showWhatsNew) 24.dp else 0.dp,
            animationSpec = tween(durationMillis = 300),
            label = "about_sheet_blur"
        )

        BackHandler(enabled = isInSubPage) {
            currentSubPage = AboutSubPage.MAIN
        }

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            properties = ModalBottomSheetProperties(
                shouldDismissOnBackPress = !isInSubPage
            ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = sheetContainerColor,
            scrimColor = Color.Black.copy(alpha = 0.68f),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 12.dp)
                        .then(if (sheetBlurRadius > 0.dp) Modifier.blur(sheetBlurRadius) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = dragHandleColor,
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                    ) {}
                }
            },
            modifier = Modifier.testTag("about_bottom_sheet")
        ) {
            val view = LocalView.current
            val dialogDispatcherOwner: OnBackPressedDispatcherOwner? = remember(view) {
                view.findViewTreeOnBackPressedDispatcherOwner()
            }

            val backCallback = remember {
                object : OnBackPressedCallback(isInSubPage) {
                    override fun handleOnBackPressed() {
                        currentSubPage = AboutSubPage.MAIN
                    }
                }
            }

            SideEffect {
                backCallback.isEnabled = isInSubPage
            }

            DisposableEffect(dialogDispatcherOwner) {
                val dispatcher = dialogDispatcherOwner?.onBackPressedDispatcher
                dispatcher?.addCallback(backCallback)
                onDispose {
                    backCallback.remove()
                }
            }

            val contentWithDispatcher = @Composable {
                val scrollState = rememberScrollState()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .heightIn(max = sheetHeight)
                        .then(if (sheetBlurRadius > 0.dp) Modifier.blur(sheetBlurRadius) else Modifier)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 6.dp)
                ) {
                    AboutContent(
                        viewModel = viewModel,
                        scrollState = scrollState,
                        showLicenseDetail = currentSubPage == AboutSubPage.LICENSE,
                        onToggleLicenseDetail = { show ->
                            currentSubPage = if (show) AboutSubPage.LICENSE else AboutSubPage.MAIN
                        },
                        showWearSideloadDetail = currentSubPage == AboutSubPage.WEAR_SIDELOAD,
                        onToggleWearSideloadDetail = { show ->
                            currentSubPage = if (show) AboutSubPage.WEAR_SIDELOAD else AboutSubPage.MAIN
                        },
                        showBackupRestoreDetail = currentSubPage == AboutSubPage.BACKUP_RESTORE,
                        onToggleBackupRestoreDetail = { show ->
                            currentSubPage = if (show) AboutSubPage.BACKUP_RESTORE else AboutSubPage.MAIN
                        },
                        onClose = {
                            coroutineScope.launch {
                                sheetState.hide()
                                onDismiss()
                            }
                        }
                    )
                }
            }

            if (dialogDispatcherOwner != null) {
                CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides dialogDispatcherOwner) {
                    BackHandler(enabled = isInSubPage) {
                        currentSubPage = AboutSubPage.MAIN
                    }
                    contentWithDispatcher()
                }
            } else {
                contentWithDispatcher()
            }
        }
    }
}

@Composable
fun AboutScreen(
    viewModel: ParkingViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    AboutSheet(
        viewModel = viewModel,
        onDismiss = onBack
    )
}

@Composable
fun AboutContent(
    viewModel: ParkingViewModel,
    scrollState: ScrollState,
    showLicenseDetail: Boolean,
    onToggleLicenseDetail: (Boolean) -> Unit,
    showWearSideloadDetail: Boolean = false,
    onToggleWearSideloadDetail: (Boolean) -> Unit = {},
    showBackupRestoreDetail: Boolean = false,
    onToggleBackupRestoreDetail: (Boolean) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val appLanguage by viewModel.appLanguage.collectAsState()
    val isGreek = appLanguage == AppLanguage.GREEK

    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    // Shared palette combining the Hero Card from Screenshot 1 and Project Cards + Info Banner from Screenshot 2
    val heroCardBg = if (isDark) {
        lerp(Color(0xFF1E1B16), scheme.primary, 0.36f)
    } else {
        lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.65f)
    }
    val heroAccentColor = if (isDark) {
        lerp(scheme.primary, Color(0xFFF3C382), 0.25f)
    } else {
        scheme.primary
    }
    val heroTitleColor = if (isDark) {
        lerp(heroAccentColor, Color.White, 0.35f)
    } else {
        scheme.onPrimaryContainer
    }
    val heroPillTextColor = if (heroAccentColor.luminance() > 0.4f) {
        Color(0xFF2B1B06)
    } else {
        Color.White
    }

    val itemCardBg = if (isDark) Color(0xFF1A1B1E) else scheme.surfaceContainerHigh
    val iconBoxBg = if (isDark) {
        lerp(Color(0xFF25211A), heroAccentColor, 0.22f)
    } else {
        lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.7f)
    }
    val iconBoxTint = if (isDark) {
        lerp(heroAccentColor, Color.White, 0.2f)
    } else {
        scheme.primary
    }

    // Bottom info card warm pastel olive/yellow-green matching Screenshot 2
    val infoBannerBg = if (isDark) Color(0xFFECEFB4) else Color(0xFFE6EAA2)
    val infoBannerContent = Color(0xFF3F4416)

    val isCheckingUpdates by viewModel.isCheckingForUpdates.collectAsState()
    val updateCheckState by viewModel.updateCheckState.collectAsState()
    val isDevFunSettingsIcons by viewModel.isDevFunSettingsIcons.collectAsState()

    val activeSubPage = when {
        showLicenseDetail -> AboutSubPage.LICENSE
        showWearSideloadDetail -> AboutSubPage.WEAR_SIDELOAD
        showBackupRestoreDetail -> AboutSubPage.BACKUP_RESTORE
        else -> AboutSubPage.MAIN
    }

    BackHandler(enabled = activeSubPage != AboutSubPage.MAIN) {
        if (showLicenseDetail) onToggleLicenseDetail(false)
        if (showWearSideloadDetail) onToggleWearSideloadDetail(false)
        if (showBackupRestoreDetail) onToggleBackupRestoreDetail(false)
    }

    Crossfade(
        targetState = activeSubPage,
        animationSpec = tween(durationMillis = 300),
        label = "AboutViewCrossfade"
    ) { subPage ->
        when (subPage) {
            AboutSubPage.MAIN -> {
            val uriHandler = LocalUriHandler.current
            val versionLabel = BuildConfig.VERSION_NAME

            Column(
                modifier = modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Top Hero Card (App Icon, Title, Version Pill) - STATIONARY
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = heroCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_about_hero")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AboutSealBadge(
                            badgeColor = heroAccentColor,
                            badgeSize = 64.dp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = strings.aboutSection,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = heroTitleColor,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = heroAccentColor,
                            modifier = Modifier
                                .testTag("pill_about_version")
                                .clip(RoundedCornerShape(percent = 50))
                                .clickable {
                                    viewModel.showWhatsNewWindow(force = true)
                                }
                        ) {
                            Text(
                                text = versionLabel,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = heroPillTextColor,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Scrollable Body containing PROJECT Header & Option Cards (THESE MOVE)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // "PROJECT" Section Header (from Screenshot 2)
                    Text(
                        text = if (isGreek) "ΕΡΓΟ" else "PROJECT",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        color = heroAccentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, bottom = 10.dp)
                    )

                // 3. Segmented Project Option Cards (from Screenshot 2)
                val topCardShape = RoundedCornerShape(
                    topStart = 22.dp,
                    topEnd = 22.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                )
                val middleCardShape = RoundedCornerShape(6.dp)
                val bottomCardShape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 22.dp,
                    bottomEnd = 22.dp
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    // Item 1: Check for updates
                    Surface(
                        shape = topCardShape,
                        color = itemCardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(topCardShape)
                            .clickable(enabled = !isCheckingUpdates) {
                                viewModel.checkForUpdates(context)
                            }
                            .testTag("about_item_check_updates")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AboutProjectIconBox(
                                    icon = Icons.Default.SystemUpdate,
                                    containerColor = iconBoxBg,
                                    iconTint = iconBoxTint,
                                    iconShape = getSettingsIconContainerShapeForIndex(
                                        enabled = isDevFunSettingsIcons,
                                        index = 0,
                                        defaultCornerDp = 14
                                    )
                                )

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.checkForUpdates,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = scheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isCheckingUpdates) {
                                            if (isGreek) "Έλεγχος για ενημερώσεις..." else "Checking for updates..."
                                        } else if (isGreek) {
                                            "Δείτε την τρέχουσα έκδοση, την τελευταία κυκλοφορία και το APK"
                                        } else {
                                            "See the installed build, latest release and compatible APK"
                                        },
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                if (isCheckingUpdates) {
                                    SquigglyLoadingInline(
                                        color = heroAccentColor,
                                        width = 28.dp,
                                        height = 14.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Inline expandable update check result
                            AnimatedVisibility(
                                visible = updateCheckState != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                ) {
                                    when (val result = updateCheckState) {
                                        is UpdateCheckResult.UpdateAvailable -> {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = heroCardBg.copy(alpha = 0.75f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Text(
                                                        text = "${strings.updateAvailable} (v${result.latestVersion})",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp,
                                                        color = heroTitleColor
                                                    )
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Button(
                                                            onClick = {
                                                                viewModel.downloadAndInstallUpdate(context, result.downloadUrl)
                                                            },
                                                            colors = ButtonDefaults.buttonColors(
                                                                containerColor = heroAccentColor,
                                                                contentColor = heroPillTextColor
                                                            ),
                                                            modifier = Modifier.weight(1f),
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Text(strings.download, fontWeight = FontWeight.Bold)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                UpdateManager.openInBrowser(context, result.downloadUrl)
                                                            },
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Text(if (isGreek) "Πρόγραμμα περιήγησης" else "Browser")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        is UpdateCheckResult.UpToDate -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 4.dp),
                                                horizontalAlignment = Alignment.Start
                                            ) {
                                                Text(
                                                    text = if (isGreek) {
                                                        "Έχετε την τελευταία έκδοση (v${result.currentVersion})"
                                                    } else {
                                                        "You are running the latest version (v${result.currentVersion})"
                                                    },
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = heroAccentColor
                                                )
                                                if (result.downloadUrl != null && result.latestVersion == result.currentVersion) {
                                                    TextButton(
                                                        onClick = {
                                                            viewModel.downloadAndInstallUpdate(context, result.downloadUrl)
                                                        }
                                                    ) {
                                                        Text(
                                                            text = if (isGreek) {
                                                                "Εκ νέου λήψη APK (v${result.latestVersion})"
                                                            } else {
                                                                "Re-download APK (v${result.latestVersion})"
                                                            },
                                                            fontSize = 12.sp,
                                                            color = heroAccentColor
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        is UpdateCheckResult.Error -> {
                                            Text(
                                                text = if (isGreek) "Αποτυχία ελέγχου: ${result.message}" else "Check failed: ${result.message}",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = scheme.error,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                        null -> {}
                                    }
                                }
                            }
                        }
                    }

                    // Item 2: Source code
                    AboutProjectRowCard(
                        title = if (isGreek) "Πηγαίος κώδικας" else "Source code",
                        subtitle = if (isGreek) {
                            "Διαβάστε, επιθεωρήστε ή συνεισφέρετε στο ${strings.appName} στο GitHub"
                        } else {
                            "Read, inspect or contribute to ${strings.appName} on GitHub"
                        },
                        icon = Icons.Default.Code,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 1,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            try {
                                uriHandler.openUri("https://github.com/ChadRat/Pixel-Parking")
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    if (isGreek) "Αδυναμία ανοίγματος συνδέσμου" else "Could not open link",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        testTag = "about_item_source_code"
                    )

                    // Item 3: License
                    AboutProjectRowCard(
                        title = if (isGreek) "Άδεια χρήσης" else "License",
                        subtitle = "GNU General Public License v3.0",
                        icon = Icons.Default.Gavel,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 2,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            onToggleLicenseDetail(true)
                        },
                        testTag = "about_item_license"
                    )

                    // Item: Check Whats New
                    AboutProjectRowCard(
                        title = strings.checkWhatsNew,
                        subtitle = strings.checkWhatsNewSubtitle,
                        icon = Icons.Default.AutoAwesome,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 3,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            viewModel.showWhatsNewWindow(force = true)
                        },
                        testTag = "about_item_check_whats_new"
                    )

                    // Item 4: Backup & Restore (Settings + Parking History)
                    AboutProjectRowCard(
                        title = if (isGreek) "Αντίγραφο ασφαλείας & Επαναφορά" else "Backup & Restore",
                        subtitle = if (isGreek) {
                            "Εξαγωγή ή εισαγωγή αρχείου με όλες τις ρυθμίσεις και το ιστορικό στάθμευσης"
                        } else {
                            "Export or import a backup file with all settings and parking history"
                        },
                        icon = Icons.Default.SettingsBackupRestore,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 4,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            onToggleBackupRestoreDetail(true)
                        },
                        testTag = "about_item_backup_restore"
                    )

                    // Item 5: Wear OS Companion APK
                    AboutProjectRowCard(
                        title = strings.wearOsApkOptionTitle,
                        subtitle = strings.wearOsApkOptionSubtitle,
                        icon = Icons.Default.Watch,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 5,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            onToggleWearSideloadDetail(true)
                        },
                        testTag = "about_item_wear_os"
                    )

                    // Item 6: Report a bug
                    AboutProjectRowCard(
                        title = if (isGreek) "Αναφορά bug" else "Report a bug",
                        subtitle = if (isGreek) {
                            "Ανοίξτε ένα νέο ζήτημα στο GitHub"
                        } else {
                            "Open a new issue on GitHub"
                        },
                        icon = Icons.Default.BugReport,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 6,
                            defaultCornerDp = 14
                        ),
                        shape = bottomCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            try {
                                uriHandler.openUri("https://github.com/ChadRat/Pixel-Parking/issues")
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    if (isGreek) "Αδυναμία ανοίγματος συνδέσμου" else "Could not open link",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        testTag = "about_item_report_bug"
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
            }
            }
            AboutSubPage.BACKUP_RESTORE -> {
                BackupRestoreSubPageContent(
                    viewModel = viewModel,
                    isGreek = isGreek,
                    isDevFunSettingsIcons = isDevFunSettingsIcons,
                    heroCardBg = heroCardBg,
                    heroAccentColor = heroAccentColor,
                    heroTitleColor = heroTitleColor,
                    heroPillTextColor = heroPillTextColor,
                    itemCardBg = itemCardBg,
                    iconBoxBg = iconBoxBg,
                    iconBoxTint = iconBoxTint,
                    infoBannerBg = infoBannerBg,
                    infoBannerContent = infoBannerContent,
                    onBack = { onToggleBackupRestoreDetail(false) }
                )
            }
            AboutSubPage.WEAR_SIDELOAD -> {
                WearSideloadContent(
                    isDevFunSettingsIcons = isDevFunSettingsIcons,
                    onBack = { onToggleWearSideloadDetail(false) }
                )
            }
            AboutSubPage.LICENSE -> {
                // License Detail View styled identically to the About Window UI
                val clipboardManager = LocalClipboardManager.current
                val uriHandler = LocalUriHandler.current
                val licenseScrollState = rememberScrollState()

                val topCardShape = RoundedCornerShape(
                    topStart = 22.dp,
                    topEnd = 22.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                )
                val bottomCardShape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 22.dp,
                    bottomEnd = 22.dp
                )

                Column(
                    modifier = modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Top Hero Card matching About Window UI - STATIONARY
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = heroCardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_license_hero")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 20.dp)
                        ) {
                            IconButton(
                                onClick = { onToggleLicenseDetail(false) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(40.dp)
                                    .clip(CircleShape)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = iconBoxBg,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = iconBoxTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WearSealIconBadge(
                                    badgeColor = heroAccentColor,
                                    icon = Icons.Default.Gavel,
                                    iconTint = heroPillTextColor,
                                    badgeSize = 68.dp
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = if (isGreek) "Άδεια Χρήσης" else "Open Source License",
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = heroTitleColor,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Surface(
                                    shape = RoundedCornerShape(percent = 50),
                                    color = heroAccentColor
                                ) {
                                    Text(
                                        text = "GNU GPL v3.0",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = heroPillTextColor,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Scrollable Body for License Actions & Full Text (THESE MOVE)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(licenseScrollState)
                            .padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Section Header matching About Window UI
                        Text(
                            text = if (isGreek) "ΕΝΕΡΓΕΙΕΣ ΑΔΕΙΑΣ" else "LICENSE ACTIONS",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        color = heroAccentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, bottom = 10.dp)
                    )

                    // 3. Segmented Action Cards matching About Window UI
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AboutProjectRowCard(
                            title = strings.copyButton,
                            subtitle = if (isGreek) {
                                "Αντιγραφή του πλήρους κειμένου της άδειας GPL-3.0 στο πρόχειρο"
                            } else {
                                "Copy the full GPL-3.0 license text to your clipboard"
                            },
                            icon = Icons.Default.ContentCopy,
                            iconShape = getSettingsIconContainerShapeForIndex(
                                enabled = isDevFunSettingsIcons,
                                index = 0,
                                defaultCornerDp = 14
                            ),
                            shape = topCardShape,
                            cardBg = itemCardBg,
                            iconBoxBg = iconBoxBg,
                            iconTint = iconBoxTint,
                            onClick = {
                                clipboardManager.setText(AnnotatedString(gplv3LicenseText))
                                Toast.makeText(
                                    context,
                                    if (isGreek) "Η άδεια αντιγράφηκε στο πρόχειρο" else "License copied to clipboard",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            testTag = "license_item_copy"
                        )

                        AboutProjectRowCard(
                            title = strings.gnuOrgButton,
                            subtitle = if (isGreek) {
                                "Προβολή της επίσημης άδειας GNU General Public License v3.0 στον περιηγητή"
                            } else {
                                "Open the official GNU General Public License v3.0 at gnu.org"
                            },
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            iconShape = getSettingsIconContainerShapeForIndex(
                                enabled = isDevFunSettingsIcons,
                                index = 1,
                                defaultCornerDp = 14
                            ),
                            shape = bottomCardShape,
                            cardBg = itemCardBg,
                            iconBoxBg = iconBoxBg,
                            iconTint = iconBoxTint,
                            onClick = {
                                try {
                                    uriHandler.openUri("https://www.gnu.org/licenses/gpl-3.0.html")
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        if (isGreek) "Αδυναμία ανοίγματος συνδέσμου" else "Could not open link",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            testTag = "license_item_gnu_org"
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 4. Open-Source GPL-3.0 Olive/Green Info Banner with natural, meaningful Greek & English text
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = infoBannerBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_about_info_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = infoBannerContent,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(22.dp)
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            Text(
                                text = if (isGreek) {
                                    "Το ${strings.appName} είναι ελεύθερο λογισμικό ανοιχτού κώδικα που διανέμεται υπό την άδεια GNU General Public License v3.0 (GPL-3.0). Έχετε το δικαίωμα να χρησιμοποιείτε, να μελετάτε, να μοιράζεστε και να τροποποιείτε τον πηγαίο κώδικα ελεύθερα."
                                } else {
                                    "${strings.appName} is free and open-source software distributed under the GNU General Public License v3.0 (GPL-3.0). You are free to use, study, share, and modify the source code under the terms of this license."
                                },
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = infoBannerContent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 5. Full License Text Section matching About Window Card UI
                    Text(
                        text = if (isGreek) "ΚΕΙΜΕΝΟ ΑΔΕΙΑΣ" else "LICENSE DOCUMENT",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        color = heroAccentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, bottom = 10.dp)
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = itemCardBg),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp)
                        ) {
                            Text(
                                text = "GNU GENERAL PUBLIC LICENSE",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = scheme.onSurface
                            )
                            Text(
                                text = "Version 3, 29 June 2007",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                            )

                            Text(
                                text = gplv3LicenseText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }
}
}

@Composable
private fun AboutProjectRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconShape: Shape,
    shape: Shape,
    cardBg: Color,
    iconBoxBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = shape,
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AboutProjectIconBox(
                icon = icon,
                containerColor = iconBoxBg,
                iconTint = iconTint,
                iconShape = iconShape
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun AboutProjectIconBox(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    iconShape: Shape = RoundedCornerShape(14.dp)
) {
    Surface(
        shape = iconShape,
        color = containerColor,
        modifier = Modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * 12-pointed wavy scalloped seal shape that rotates clockwise for half a turn (180 degrees)
 * slowly and transitions smoothly to spin anticlockwise for half a turn (and vice versa),
 * with the app icon foreground (without its white background) centered inside.
 */
@Composable
private fun AboutSealBadge(
    badgeColor: Color,
    badgeSize: Dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(
        label = "AboutSealRotation"
    )
    val rotationDegrees by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 180f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 5500,
                easing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "AboutSealHalfTurnRotation"
    )

    Box(
        modifier = modifier
            .size(badgeSize)
            .testTag("about_app_icon"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseRadius = size.minDimension * 0.44f

            val sealPath = Path()
            val points = 12
            val steps = 360
            val twoPi = (2.0 * Math.PI).toFloat()
            for (i in 0 until steps) {
                val theta = i * (twoPi / steps) - (Math.PI / 2.0).toFloat()
                val wave = 1f + 0.115f * cos(points * theta) - 0.018f * cos(2 * points * theta)
                val r = baseRadius * wave
                val x = cx + r * cos(theta)
                val y = cy + r * sin(theta)
                if (i == 0) sealPath.moveTo(x, y) else sealPath.lineTo(x, y)
            }
            sealPath.close()

            rotate(
                degrees = rotationDegrees,
                pivot = Offset(cx, cy)
            ) {
                drawPath(
                    path = sealPath,
                    color = badgeColor,
                    style = Fill
                )
            }
        }

        // App icon foreground only (no white background), centered inside the scalloped seal shape
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = "App Icon",
            modifier = Modifier
                .fillMaxSize()
                .scale(1.06f)
        )
    }
}

@Composable
private fun BackupRestoreSubPageContent(
    viewModel: ParkingViewModel,
    isGreek: Boolean,
    isDevFunSettingsIcons: Boolean,
    heroCardBg: Color,
    heroAccentColor: Color,
    heroTitleColor: Color,
    heroPillTextColor: Color,
    itemCardBg: Color,
    iconBoxBg: Color,
    iconBoxTint: Color,
    infoBannerBg: Color,
    infoBannerContent: Color,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()
    val allSpots by viewModel.allSpots.collectAsStateWithLifecycle()
    val allDevices by viewModel.allDevices.collectAsStateWithLifecycle()
    val autoBackupFrequency by viewModel.autoBackupFrequency.collectAsStateWithLifecycle()
    val lastAutoBackupTimestamp by viewModel.lastAutoBackupTimestamp.collectAsStateWithLifecycle()
    val googleDriveStatus by viewModel.googleDriveStatus.collectAsStateWithLifecycle()
    val isGoogleDriveBusy by viewModel.isGoogleDriveBusy.collectAsStateWithLifecycle()
    val photosAttachedCount = remember(allSpots) { allSpots.count { !it.photoUri.isNullOrBlank() } }

    LaunchedEffect(Unit) {
        viewModel.refreshGoogleDriveStatus()
    }

    var mergeHistory by remember { mutableStateOf(false) }
    var statusBannerText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    var pendingDriveAction by remember { mutableStateOf(com.example.util.GoogleDriveAuthAction.CONNECT) }
    var pendingDriveReauthLauncher: ((android.app.PendingIntent) -> Unit)? = null

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val actionToResume = pendingDriveAction
        viewModel.handleGoogleDriveAuthResult(
            context = context,
            resultIntent = activityResult.data,
            pendingAction = actionToResume,
            mergeHistory = mergeHistory,
            onNeedsResolution = { pendingIntent ->
                pendingDriveReauthLauncher?.invoke(pendingIntent)
            },
            onConnected = { status, uploadSummary ->
                if (uploadSummary != null && !uploadSummary.success) {
                    statusIsError = true
                    statusBannerText = uploadSummary.message
                } else {
                    statusIsError = false
                    statusBannerText = if (uploadSummary != null && uploadSummary.success) {
                        if (isGreek) {
                            "Συνδέθηκε το Google Drive (${status.accountEmail.ifBlank { "OK" }}) • Ανέβηκαν ${uploadSummary.spotsCount} θέσεις & ${uploadSummary.photosCount} φωτογραφίες"
                        } else {
                            "Google Drive connected (${status.accountEmail.ifBlank { "OK" }}) • Backed up ${uploadSummary.spotsCount} spots & ${uploadSummary.photosCount} photos"
                        }
                    } else if (status.lastBackupTimestamp > 0L) {
                        if (isGreek) {
                            "Συνδέθηκε το Google Drive (${status.accountEmail.ifBlank { "OK" }}) • Βρέθηκε υπάρχον αντίγραφο cloud (πατήστε Επαναφορά)"
                        } else {
                            "Google Drive connected (${status.accountEmail.ifBlank { "OK" }}) • Existing cloud backup found (tap Restore)"
                        }
                    } else {
                        if (isGreek) {
                            "Συνδέθηκε το Google Drive (καμία πρόσβαση πέρα από εγγραφή)"
                        } else {
                            "Google Drive connected (no access beyond writing)"
                        }
                    }
                }
                Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
            },
            onRestored = { result ->
                statusIsError = !result.success
                statusBannerText = if (result.success) {
                    if (isGreek) {
                        "Επαναφέρθηκαν από Drive: ${result.spotsRestored} θέσεις (${result.photosRestored} φωτογραφίες) & ${result.settingsRestored} ρυθμίσεις"
                    } else {
                        "Restored from Drive: ${result.spotsRestored} spots (${result.photosRestored} full photos) & ${result.settingsRestored} settings"
                    }
                } else {
                    result.message
                }
                Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
            },
            onError = { errMsg ->
                statusIsError = true
                statusBannerText = errMsg
                Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
            }
        )
    }

    pendingDriveReauthLauncher = { pendingIntent ->
        try {
            driveAuthLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            )
        } catch (e: Exception) {
            statusIsError = true
            statusBannerText = e.localizedMessage ?: "Unable to launch Google authorization"
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { targetUri ->
        if (targetUri != null) {
            viewModel.exportBackupToUri(context, targetUri) { summary ->
                statusIsError = !summary.success
                statusBannerText = if (summary.success) {
                    if (isGreek) {
                        "Εξήχθησαν επιτυχώς ${summary.spotsCount} θέσεις (${summary.photosCount} φωτογραφίες) και ${summary.settingsCount} ρυθμίσεις"
                    } else {
                        "Exported ${summary.spotsCount} spots (${summary.photosCount} full photos) and ${summary.settingsCount} settings"
                    }
                } else {
                    summary.message
                }
                Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
            }
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri ->
        if (sourceUri != null) {
            viewModel.importBackupFromUri(
                context = context,
                sourceUri = sourceUri,
                mergeHistory = mergeHistory
            ) { result ->
                statusIsError = !result.success
                statusBannerText = if (result.success) {
                    if (isGreek) {
                        "Επαναφέρθηκαν ${result.spotsRestored} θέσεις (${result.photosRestored} φωτογραφίες) και ${result.settingsRestored} ρυθμίσεις"
                    } else {
                        "Restored ${result.spotsRestored} spots (${result.photosRestored} full photos) and ${result.settingsRestored} settings"
                    }
                } else {
                    result.message
                }
                Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
            }
        }
    }

    val topCardShape = RoundedCornerShape(
        topStart = 22.dp,
        topEnd = 22.dp,
        bottomStart = 6.dp,
        bottomEnd = 6.dp
    )
    val middleCardShape = RoundedCornerShape(6.dp)
    val bottomCardShape = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 6.dp,
        bottomStart = 22.dp,
        bottomEnd = 22.dp
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Stationary Hero Card matching About Window UI
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = heroCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_backup_restore_hero")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .testTag("backup_restore_back_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = iconBoxBg,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = iconBoxTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WearSealIconBadge(
                        badgeColor = heroAccentColor,
                        icon = Icons.Default.SettingsBackupRestore,
                        iconTint = heroPillTextColor,
                        badgeSize = 68.dp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (isGreek) "Αντίγραφο Ασφαλείας & Επαναφορά" else "Backup & Restore",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = heroTitleColor,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = heroAccentColor
                    ) {
                        Text(
                            text = if (isGreek) {
                                "${allSpots.size} Θέσεις • $photosAttachedCount Φωτογραφίες • Όλες οι Ρυθμίσεις"
                            } else {
                                "${allSpots.size} Spots • $photosAttachedCount Photos • All Settings"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = heroPillTextColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. Scrollable Body for Backup & Restore Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(scrollState)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = statusBannerText != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                statusBannerText?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (statusIsError) scheme.errorContainer else heroCardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("backup_restore_status_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (statusIsError) Icons.Default.Info else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (statusIsError) scheme.onErrorContainer else heroAccentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = msg,
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (statusIsError) scheme.onErrorContainer else heroTitleColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Section 0: AUTOMATIC BACKUP SCHEDULE (Compact Floor-Style Segmented Buttons)
            Text(
                text = if (isGreek) "ΑΥΤΟΜΑΤΟ ΑΝΤΙΓΡΑΦΟ ΑΣΦΑΛΕΙΑΣ" else "AUTOMATIC BACKUP",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                color = heroAccentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, bottom = 10.dp)
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = itemCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_auto_backup_schedule")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header Row matching the Floor Selector header in EditSpotDialog
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.EventRepeat,
                                contentDescription = null,
                                tint = iconBoxTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isGreek) "Συχνότητα αντιγράφου" else "Backup schedule",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface
                            )
                        }

                        val activeFrequencyLabel = when (autoBackupFrequency) {
                            AutoBackupFrequency.OFF -> if (isGreek) "Ανενεργό" else "Off"
                            AutoBackupFrequency.DAILY -> if (isGreek) "Κάθε Μέρα" else "Every Day"
                            AutoBackupFrequency.WEEKLY -> if (isGreek) "Κάθε Εβδομάδα" else "Every Week"
                            AutoBackupFrequency.MONTHLY -> if (isGreek) "Κάθε Μήνα" else "Every Month"
                        }

                        Surface(
                            color = heroAccentColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("pill_auto_backup_active_frequency")
                        ) {
                            Text(
                                text = activeFrequencyLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = heroPillTextColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Compact Segmented Line of Buttons styled after the Floor Level buttons in EditSpotDialog:
                    // - Far left button: outer left corners heavily rounded (20.dp pill cap), inner right corners 6.dp
                    // - Inner buttons: all corners 6.dp
                    // - Far right button: inner left corners 6.dp, outer right corners heavily rounded (20.dp pill cap)
                    val scheduleOptions = remember(isGreek) {
                        listOf(
                            Triple(
                                AutoBackupFrequency.OFF,
                                Icons.Default.Close,
                                if (isGreek) "Όχι" else "Off"
                            ),
                            Triple(
                                AutoBackupFrequency.DAILY,
                                Icons.Default.Today,
                                if (isGreek) "Μέρα" else "Day"
                            ),
                            Triple(
                                AutoBackupFrequency.WEEKLY,
                                Icons.Default.DateRange,
                                if (isGreek) "Εβδ." else "Week"
                            ),
                            Triple(
                                AutoBackupFrequency.MONTHLY,
                                Icons.Default.CalendarMonth,
                                if (isGreek) "Μήνας" else "Month"
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        scheduleOptions.forEachIndexed { index, (freq, iconVec, shortLabel) ->
                            val isSelected = autoBackupFrequency == freq
                            val buttonShape = when (index) {
                                0 -> RoundedCornerShape(
                                    topStart = 20.dp,
                                    bottomStart = 20.dp,
                                    topEnd = 6.dp,
                                    bottomEnd = 6.dp
                                )
                                scheduleOptions.lastIndex -> RoundedCornerShape(
                                    topStart = 6.dp,
                                    bottomStart = 6.dp,
                                    topEnd = 20.dp,
                                    bottomEnd = 20.dp
                                )
                                else -> RoundedCornerShape(6.dp)
                            }

                            val bgColor = if (isSelected) {
                                heroAccentColor
                            } else {
                                scheme.surfaceContainerHighest
                            }

                            val contentColor = if (isSelected) {
                                heroPillTextColor
                            } else {
                                scheme.onSurfaceVariant.copy(alpha = 0.78f)
                            }

                            Surface(
                                onClick = {
                                    HapticHelper.performFloorButtonClick(context)
                                    viewModel.setAutoBackupFrequency(freq) { summary ->
                                        if (summary.success) {
                                            statusIsError = false
                                            statusBannerText = if (isGreek) {
                                                "Το αυτόματο αντίγραφο ασφαλείας ενεργοποιήθηκε (${summary.spotsCount} θέσεις)"
                                            } else {
                                                "Automatic backup active (${summary.spotsCount} spots backed up)"
                                            }
                                        }
                                    }
                                },
                                shape = buttonShape,
                                color = bgColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("auto_backup_chip_${freq.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconVec,
                                        contentDescription = shortLabel,
                                        tint = contentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    val scheduleHint = remember(autoBackupFrequency, lastAutoBackupTimestamp, isGreek) {
                        if (autoBackupFrequency == AutoBackupFrequency.OFF) {
                            if (isGreek) {
                                "Επιλέξτε Ημέρα, Εβδομάδα ή Μήνα για αυτόματη αποθήκευση αντιγράφου στις Λήψεις"
                            } else {
                                "Select Day, Week, or Month to automatically save backups to your Downloads folder"
                            }
                        } else if (lastAutoBackupTimestamp > 0L) {
                            val formattedDate = java.text.SimpleDateFormat(
                                "dd MMM yyyy, HH:mm",
                                if (isGreek) java.util.Locale("el", "GR") else java.util.Locale.US
                            ).format(java.util.Date(lastAutoBackupTimestamp))
                            if (isGreek) {
                                "Τελευταίο αυτόματο αντίγραφο: $formattedDate"
                            } else {
                                "Last automatic backup: $formattedDate"
                            }
                        } else {
                            if (isGreek) {
                                "Το αυτόματο αντίγραφο ασφαλείας είναι προγραμματισμένο"
                            } else {
                                "Automatic backup is scheduled and active"
                            }
                        }
                    }

                    Text(
                        text = scheduleHint,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 0.5: GOOGLE DRIVE AUTOMATIC BACKUPS (Exclusively for backups)
            Text(
                text = if (isGreek) "GOOGLE DRIVE (ΜΟΝΟ ΓΙΑ ΑΝΤΙΓΡΑΦΑ)" else "GOOGLE DRIVE BACKUPS",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                color = heroAccentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, bottom = 10.dp)
            )

            if (!googleDriveStatus.isConnected) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = itemCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(enabled = !isGoogleDriveBusy) {
                            HapticHelper.performFloorButtonClick(context)
                            pendingDriveAction = com.example.util.GoogleDriveAuthAction.CONNECT
                            viewModel.startGoogleDriveConnect(
                                context = context,
                                onNeedsResolution = { pendingIntent ->
                                    try {
                                        driveAuthLauncher.launch(
                                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                        )
                                    } catch (e: Exception) {
                                        statusIsError = true
                                        statusBannerText = e.localizedMessage ?: "Unable to launch Google authorization"
                                    }
                                },
                                onConnected = { status, uploadSummary ->
                                    if (uploadSummary != null && !uploadSummary.success) {
                                        statusIsError = true
                                        statusBannerText = uploadSummary.message
                                    } else {
                                        statusIsError = false
                                        statusBannerText = if (uploadSummary != null && uploadSummary.success) {
                                            if (isGreek) {
                                                "Συνδέθηκε το Google Drive (${status.accountEmail.ifBlank { "OK" }}) • Ανέβηκαν ${uploadSummary.spotsCount} θέσεις & ${uploadSummary.photosCount} φωτογραφίες"
                                            } else {
                                                "Google Drive connected (${status.accountEmail.ifBlank { "OK" }}) • Backed up ${uploadSummary.spotsCount} spots & ${uploadSummary.photosCount} photos"
                                            }
                                        } else if (status.lastBackupTimestamp > 0L) {
                                            if (isGreek) {
                                                "Συνδέθηκε το Google Drive (${status.accountEmail.ifBlank { "OK" }}) • Βρέθηκε υπάρχον αντίγραφο cloud (πατήστε Επαναφορά)"
                                            } else {
                                                "Google Drive connected (${status.accountEmail.ifBlank { "OK" }}) • Existing cloud backup found (tap Restore)"
                                            }
                                        } else {
                                            if (isGreek) {
                                                "Συνδέθηκε το Google Drive (καμία πρόσβαση πέρα από εγγραφή)"
                                            } else {
                                                "Google Drive connected (no access beyond writing)"
                                            }
                                        }
                                    }
                                    Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
                                },
                                onError = { errMsg ->
                                    statusIsError = true
                                    statusBannerText = errMsg
                                    Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                        .testTag("backup_item_connect_google_drive")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AboutProjectIconBox(
                            icon = Icons.Default.CloudUpload,
                            containerColor = iconBoxBg,
                            iconTint = iconBoxTint,
                            iconShape = getSettingsIconContainerShapeForIndex(
                                enabled = isDevFunSettingsIcons,
                                index = 5,
                                defaultCornerDp = 14
                            )
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isGreek) "Σύνδεση Google Drive" else "Connect Google Drive",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = scheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isGreek) {
                                    "Η εφαρμογή δεν έχει καμία πρόσβαση στο Google Drive πέρα από την εγγραφή αντιγράφων."
                                } else {
                                    "The app has no access to your Google Drive beyond writing backups."
                                },
                                fontSize = 13.sp,
                                lineHeight = 17.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        if (isGoogleDriveBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = heroAccentColor
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    // Connected account status & auto-backup toggle
                    Surface(
                        shape = topCardShape,
                        color = itemCardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_card_google_drive_connected")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AboutProjectIconBox(
                                    icon = if (googleDriveStatus.needsReauthorization) Icons.Default.CloudOff else Icons.Default.CloudDone,
                                    containerColor = iconBoxBg,
                                    iconTint = if (googleDriveStatus.needsReauthorization) scheme.error else iconBoxTint,
                                    iconShape = getSettingsIconContainerShapeForIndex(
                                        enabled = isDevFunSettingsIcons,
                                        index = 5,
                                        defaultCornerDp = 14
                                    )
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = googleDriveStatus.accountEmail.ifBlank {
                                            if (isGreek) "Συνδεδεμένο Google Drive" else "Google Drive Connected"
                                        },
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isGreek) {
                                            "Καμία πρόσβαση πέρα από την εγγραφή"
                                        } else {
                                            "No access beyond writing"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = heroAccentColor
                                    )
                                }
                                if (isGoogleDriveBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.4.dp,
                                        color = heroAccentColor
                                    )
                                }
                            }

                            val lastDriveInfo = remember(googleDriveStatus, isGreek) {
                                if (googleDriveStatus.lastBackupTimestamp > 0L) {
                                    val fmt = java.text.SimpleDateFormat(
                                        "dd MMM yyyy, HH:mm",
                                        if (isGreek) java.util.Locale("el", "GR") else java.util.Locale.US
                                    ).format(java.util.Date(googleDriveStatus.lastBackupTimestamp))
                                    val sizeLabel = if (googleDriveStatus.lastBackupSizeBytes > 0L) {
                                        val kb = googleDriveStatus.lastBackupSizeBytes / 1024.0
                                        if (kb >= 1024.0) {
                                            String.format(java.util.Locale.US, " • %.1f MB", kb / 1024.0)
                                        } else {
                                            String.format(java.util.Locale.US, " • %.0f KB", kb.coerceAtLeast(1.0))
                                        }
                                    } else ""
                                    if (isGreek) "Τελευταίο αντίγραφο Drive: $fmt$sizeLabel"
                                    else "Last Drive backup: $fmt$sizeLabel"
                                } else {
                                    if (isGreek) "Δεν έχει δημιουργηθεί ακόμη αντίγραφο στο Drive"
                                    else "No Google Drive backup uploaded yet"
                                }
                            }

                            Text(
                                text = lastDriveInfo,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.setGoogleDriveAutoBackupEnabled(!googleDriveStatus.isAutoBackupEnabled)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isGreek) "Αυτόματη μεταφόρτωση στο Drive" else "Auto-upload backups to Drive",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = googleDriveStatus.isAutoBackupEnabled,
                                    onCheckedChange = { viewModel.setGoogleDriveAutoBackupEnabled(it) },
                                    modifier = Modifier.testTag("switch_google_drive_auto_backup")
                                )
                            }
                        }
                    }

                    // Back up to Google Drive now
                    AboutProjectRowCard(
                        title = if (isGreek) "Άμεσο αντίγραφο στο Google Drive" else "Back up to Google Drive now",
                        subtitle = if (isGreek) {
                            "Μεταφόρτωση όλων των ρυθμίσεων, ${allSpots.size} θέσεων και $photosAttachedCount φωτογραφιών"
                        } else {
                            "Upload all settings, ${allSpots.size} spots, and $photosAttachedCount full-resolution photos"
                        },
                        icon = Icons.Default.CloudUpload,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 6,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            if (!isGoogleDriveBusy) {
                                pendingDriveAction = com.example.util.GoogleDriveAuthAction.BACKUP
                                viewModel.backupNowToGoogleDrive(
                                    context = context,
                                    onNeedsResolution = { pendingIntent ->
                                        pendingDriveReauthLauncher?.invoke(pendingIntent)
                                    }
                                ) { summary ->
                                    statusIsError = !summary.success
                                    statusBannerText = if (summary.success) {
                                        if (isGreek) {
                                            "Ανέβηκαν στο Google Drive: ${summary.spotsCount} θέσεις & ${summary.photosCount} φωτογραφίες"
                                        } else {
                                            "Uploaded to Google Drive: ${summary.spotsCount} spots & ${summary.photosCount} full photos"
                                        }
                                    } else {
                                        summary.message
                                    }
                                    Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        testTag = "backup_item_google_drive_now"
                    )

                    // Restore from Google Drive
                    AboutProjectRowCard(
                        title = if (isGreek) "Επαναφορά από το Google Drive" else "Restore from Google Drive",
                        subtitle = if (isGreek) {
                            "Η εφαρμογή δεν έχει καμία πρόσβαση πέρα από τα αντίγραφα που γράφει."
                        } else {
                            "The app has no access beyond the backups it writes."
                        },
                        icon = Icons.Default.CloudDownload,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 7,
                            defaultCornerDp = 14
                        ),
                        shape = middleCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = iconBoxTint,
                        onClick = {
                            if (!isGoogleDriveBusy) {
                                pendingDriveAction = com.example.util.GoogleDriveAuthAction.RESTORE
                                viewModel.restoreFromGoogleDrive(
                                    context = context,
                                    mergeHistory = mergeHistory,
                                    onNeedsResolution = { pendingIntent ->
                                        pendingDriveReauthLauncher?.invoke(pendingIntent)
                                    }
                                ) { result ->
                                    statusIsError = !result.success
                                    statusBannerText = if (result.success) {
                                        if (isGreek) {
                                            "Επαναφέρθηκαν από Drive: ${result.spotsRestored} θέσεις (${result.photosRestored} φωτογραφίες) & ${result.settingsRestored} ρυθμίσεις"
                                        } else {
                                            "Restored from Drive: ${result.spotsRestored} spots (${result.photosRestored} full photos) & ${result.settingsRestored} settings"
                                        }
                                    } else {
                                        result.message
                                    }
                                    Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        testTag = "backup_item_google_drive_restore"
                    )

                    // Disconnect Google Drive
                    AboutProjectRowCard(
                        title = if (isGreek) "Αποσύνδεση Google Drive" else "Disconnect Google Drive",
                        subtitle = if (isGreek) {
                            "Αφαίρεση σύνδεσης Google Drive από τα αυτόματα αντίγραφα ασφαλείας"
                        } else {
                            "Stop syncing backups with this Google account"
                        },
                        icon = Icons.Default.LinkOff,
                        iconShape = getSettingsIconContainerShapeForIndex(
                            enabled = isDevFunSettingsIcons,
                            index = 8,
                            defaultCornerDp = 14
                        ),
                        shape = bottomCardShape,
                        cardBg = itemCardBg,
                        iconBoxBg = iconBoxBg,
                        iconTint = scheme.error,
                        onClick = {
                            if (!isGoogleDriveBusy) {
                                viewModel.disconnectGoogleDrive(context) {
                                    statusIsError = false
                                    statusBannerText = if (isGreek) {
                                        "Το Google Drive αποσυνδέθηκε"
                                    } else {
                                        "Google Drive disconnected"
                                    }
                                    Toast.makeText(context, statusBannerText, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        testTag = "backup_item_google_drive_disconnect"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 1: EXPORT BACKUP
            Text(
                text = if (isGreek) "ΕΞΑΓΩΓΗ ΑΝΤΙΓΡΑΦΟΥ ΑΣΦΑΛΕΙΑΣ" else "EXPORT BACKUP",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                color = heroAccentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, bottom = 10.dp)
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Export to chosen folder via SAF
                AboutProjectRowCard(
                    title = if (isGreek) "Εξαγωγή αρχείου αντιγράφου" else "Export backup file",
                    subtitle = if (isGreek) {
                        "Επιλέξτε φάκελο για αποθήκευση όλων των ρυθμίσεων και του ιστορικού (${allSpots.size} θέσεις)"
                    } else {
                        "Choose where to save a full backup file of all settings and history (${allSpots.size} spots)"
                    },
                    icon = Icons.Default.SaveAlt,
                    iconShape = getSettingsIconContainerShapeForIndex(
                        enabled = isDevFunSettingsIcons,
                        index = 0,
                        defaultCornerDp = 14
                    ),
                    shape = topCardShape,
                    cardBg = itemCardBg,
                    iconBoxBg = iconBoxBg,
                    iconTint = iconBoxTint,
                    onClick = {
                        exportFileLauncher.launch(BackupRestoreManager.generateDefaultBackupFileName())
                    },
                    testTag = "backup_item_export_file"
                )

                // Save directly to Downloads
                AboutProjectRowCard(
                    title = if (isGreek) "Αποθήκευση στις Λήψεις" else "Save to Downloads",
                    subtitle = if (isGreek) {
                        "Άμεση αποθήκευση του αρχείου αντιγράφου στον φάκελο Λήψεις της συσκευής"
                    } else {
                        "Directly save the importable backup file to your phone's Downloads folder"
                    },
                    icon = Icons.Default.Download,
                    iconShape = getSettingsIconContainerShapeForIndex(
                        enabled = isDevFunSettingsIcons,
                        index = 1,
                        defaultCornerDp = 14
                    ),
                    shape = middleCardShape,
                    cardBg = itemCardBg,
                    iconBoxBg = iconBoxBg,
                    iconTint = iconBoxTint,
                    onClick = {
                        viewModel.exportBackupToDownloads(context) { summary ->
                            statusIsError = !summary.success
                            statusBannerText = if (summary.success) {
                                if (isGreek) {
                                    "Αποθηκεύτηκε στις Λήψεις: ${summary.fileName} (${summary.spotsCount} θέσεις, ${summary.photosCount} φωτογραφίες)"
                                } else {
                                    "Saved to Downloads: ${summary.fileName} (${summary.spotsCount} spots, ${summary.photosCount} full photos)"
                                }
                            } else {
                                summary.message
                            }
                            Toast.makeText(context, statusBannerText, Toast.LENGTH_LONG).show()
                        }
                    },
                    testTag = "backup_item_save_downloads"
                )

                // Share backup file
                AboutProjectRowCard(
                    title = if (isGreek) "Κοινοποίηση αρχείου αντιγράφου" else "Share backup file",
                    subtitle = if (isGreek) {
                        "Αποστολή του αρχείου αντιγράφου σε Google Drive, Email ή άλλη συσκευή"
                    } else {
                        "Send the importable backup file to Google Drive, Email, or another device"
                    },
                    icon = Icons.Default.Share,
                    iconShape = getSettingsIconContainerShapeForIndex(
                        enabled = isDevFunSettingsIcons,
                        index = 2,
                        defaultCornerDp = 14
                    ),
                    shape = bottomCardShape,
                    cardBg = itemCardBg,
                    iconBoxBg = iconBoxBg,
                    iconTint = iconBoxTint,
                    onClick = {
                        viewModel.shareBackupFile(context) { summary ->
                            if (!summary.success) {
                                statusIsError = true
                                statusBannerText = summary.message
                                Toast.makeText(context, summary.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    testTag = "backup_item_share"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 2: IMPORT / RESTORE BACKUP
            Text(
                text = if (isGreek) "ΕΙΣΑΓΩΓΗ & ΕΠΑΝΑΦΟΡΑ" else "IMPORT & RESTORE",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                color = heroAccentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, bottom = 10.dp)
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Import Backup File
                AboutProjectRowCard(
                    title = if (isGreek) "Εισαγωγή αρχείου αντιγράφου" else "Import backup file",
                    subtitle = if (isGreek) {
                        "Επιλέξτε ένα εξαγόμενο αρχείο αντιγράφου (.json) για πλήρη επαναφορά"
                    } else {
                        "Select a previously exported backup file (.json) to restore settings and history"
                    },
                    icon = Icons.Default.FileOpen,
                    iconShape = getSettingsIconContainerShapeForIndex(
                        enabled = isDevFunSettingsIcons,
                        index = 3,
                        defaultCornerDp = 14
                    ),
                    shape = topCardShape,
                    cardBg = itemCardBg,
                    iconBoxBg = iconBoxBg,
                    iconTint = iconBoxTint,
                    onClick = {
                        importFileLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    },
                    testTag = "backup_item_import_file"
                )

                // Merge with existing history toggle
                Surface(
                    shape = bottomCardShape,
                    color = itemCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(bottomCardShape)
                        .clickable { mergeHistory = !mergeHistory }
                        .testTag("backup_item_merge_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AboutProjectIconBox(
                            icon = Icons.Default.SettingsBackupRestore,
                            containerColor = iconBoxBg,
                            iconTint = iconBoxTint,
                            iconShape = getSettingsIconContainerShapeForIndex(
                                enabled = isDevFunSettingsIcons,
                                index = 4,
                                defaultCornerDp = 14
                            )
                        )

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isGreek) "Συγχώνευση με υπάρχον ιστορικό" else "Merge with existing history",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = scheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isGreek) {
                                    if (mergeHistory) "Διατήρηση των τρεχουσών θέσεων και προσθήκη όσων λείπουν"
                                    else "Ακριβής επαναφορά του ιστορικού όπως ήταν στο αντίγραφο"
                                } else {
                                    if (mergeHistory) "Keep current parking spots and add imported spots"
                                    else "Restore exact parking history state from the backup file"
                                },
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Switch(
                            checked = mergeHistory,
                            onCheckedChange = { mergeHistory = it }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Info Banner matching About Window style
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = infoBannerBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_backup_info_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = infoBannerContent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(22.dp)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Text(
                        text = if (isGreek) {
                            "Το αρχείο αντιγράφου ασφαλείας αποθηκεύει αξιόπιστα όλες τις ρυθμίσεις της εφαρμογής, τις επιλογές προγραμματιστή, τα επιλεγμένα οχήματα Bluetooth (${allDevices.size}) και ολόκληρο το ιστορικό στάθμευσης (${allSpots.size} θέσεις, σημειώσεις, ορόφους και φωτογραφίες)."
                        } else {
                            "The backup file reliably saves all app settings, developer options, configured Bluetooth vehicles (${allDevices.size}), and your complete parking history (${allSpots.size} spots, notes, floors, and photos)."
                        },
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = infoBannerContent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun WavyDivider(
    modifier: Modifier = Modifier,
    color: Color = Color.Gray.copy(alpha = 0.5f),
    waveLength: Float = 36f,
    amplitude: Float = 9f,
    thickness: Float = 6f
) {
    com.example.ui.components.WavyDivider(
        modifier = modifier,
        color = color,
        waveLength = waveLength,
        amplitude = amplitude,
        thickness = thickness
    )
}
