package com.pixgo.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing

private enum class OnboardingKind {
    USB,
    FTP
}

private data class OnboardingPage(
    val kind: OnboardingKind,
    val eyebrow: String,
    val title: String,
    val body: String,
    val steps: List<OnboardingStep>
)

private data class OnboardingStep(
    val number: String,
    val title: String,
    val body: String
)

private data class OnboardingIllustrationPalette(
    val ink: Color,
    val softInk: Color,
    val primary: Color,
    val primarySoft: Color,
    val secondary: Color,
    val tertiary: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val deviceBody: Color,
    val deviceBodyEnd: Color,
    val deviceEdge: Color,
    val deviceGlow: Color,
    val phoneFrame: Color,
    val phoneFrameEnd: Color,
    val phoneScreen: Color,
    val cameraGrip: Color,
    val cameraLensDark: Color,
    val cableBody: Color,
    val cableGlow: Color,
    val lineAlpha: Float,
    val transferSurface: Color,
    val transferShadow: Color,
    val transferGlow: Color,
    val isDark: Boolean
)

private fun onboardingIllustrationPalette(
    ink: Color,
    softInk: Color,
    primary: Color,
    primarySoft: Color,
    secondary: Color,
    tertiary: Color,
    surface: Color,
    surfaceVariant: Color,
    isDark: Boolean
): OnboardingIllustrationPalette {
    return OnboardingIllustrationPalette(
        ink = ink,
        softInk = softInk,
        primary = primary,
        primarySoft = primarySoft,
        secondary = secondary,
        tertiary = tertiary,
        surface = surface,
        surfaceVariant = surfaceVariant,
        deviceBody = if (isDark) primary.copy(alpha = 0.54f) else surface,
        deviceBodyEnd = if (isDark) secondary.copy(alpha = 0.46f) else surfaceVariant,
        deviceEdge = if (isDark) primarySoft.copy(alpha = 0.78f) else ink.copy(alpha = 0.38f),
        deviceGlow = if (isDark) primary.copy(alpha = 0.22f) else primary.copy(alpha = 0.12f),
        phoneFrame = if (isDark) primary.copy(alpha = 0.62f) else ink.copy(alpha = 0.96f),
        phoneFrameEnd = if (isDark) secondary.copy(alpha = 0.54f) else ink.copy(alpha = 0.82f),
        phoneScreen = if (isDark) surfaceVariant.copy(alpha = 0.94f) else surface,
        cameraGrip = if (isDark) tertiary.copy(alpha = 0.46f) else ink.copy(alpha = 0.26f),
        cameraLensDark = if (isDark) Color(0xFF1D2224) else ink.copy(alpha = 0.90f), // matches onboardingCameraLensDark token
        cableBody = if (isDark) primarySoft.copy(alpha = 0.92f) else surface.copy(alpha = 0.98f),
        cableGlow = if (isDark) primary.copy(alpha = 0.34f) else primary.copy(alpha = 0.18f),
        lineAlpha = if (isDark) 0.92f else 0.72f,
        transferSurface = if (isDark) Color(0xFFF8FBFF) else surface, // matches onboardingTransferSurface token
        transferShadow = ink.copy(alpha = if (isDark) 0.30f else 0.12f),
        transferGlow = primary.copy(alpha = if (isDark) 0.36f else 0.18f),
        isDark = isDark
    )
}

@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pages = listOf(
        OnboardingPage(
            kind = OnboardingKind.USB,
            eyebrow = localizedText("USB 教程", "USB Guide", "USB ガイド"),
            title = localizedText("USB 连接，三步导入", "USB import in three steps", "USB で 3 ステップ取り込み"),
            body = localizedText(
                "连接相机后，在手机中选择文件并导入。",
                "Connect the camera, choose files, and import them on your phone.",
                "カメラを接続し、スマートフォンでファイルを選んで取り込みます。"
            ),
            steps = listOf(
                OnboardingStep(
                    number = "1",
                    title = localizedText("连接相机", "Connect camera", "カメラを接続"),
                    body = localizedText(
                        "使用数据线连接相机，并允许 USB 访问。",
                        "Connect the camera with a data cable, then allow USB access.",
                        "データケーブルでカメラを接続し、USB アクセスを許可します。"
                    )
                ),
                OnboardingStep(
                    number = "2",
                    title = localizedText("选择文件", "Choose files", "ファイルを選択"),
                    body = localizedText(
                        "在文件浏览器中选择要导入的照片、RAW 或视频。",
                        "In the file browser, select photos, RAW files, or videos.",
                        "ファイルブラウザで取り込む写真、RAW、動画を選びます。"
                    )
                ),
                OnboardingStep(
                    number = "3",
                    title = localizedText("开始导入", "Start import", "取り込み開始"),
                    body = localizedText(
                        "文件保存到设置的目录，也可同步到系统相册。",
                        "Files save to the configured folder and can also sync to the system gallery.",
                        "設定した保存先に保存し、システムギャラリーにも同期できます。"
                    )
                )
            )
        ),
        OnboardingPage(
            kind = OnboardingKind.FTP,
            eyebrow = localizedText("FTP 教程", "FTP Guide", "FTP ガイド"),
            title = localizedText("FTP 接收，按参数填写", "FTP receive with app settings", "FTP 受信をアプリ情報で設定"),
            body = localizedText(
                "让相机和手机连接同一网络，再把 PixGo 显示的参数填入相机。",
                "Put both devices on one network, then enter PixGo's details on the camera.",
                "カメラとスマートフォンを同じネットワークにし、PixGo の情報をカメラに入力します。"
            ),
            steps = listOf(
                OnboardingStep(
                    number = "1",
                    title = localizedText("连接同一网络", "Use one network", "同じネットワーク"),
                    body = localizedText(
                        "相机和手机连接同一 Wi-Fi，或使用同一个热点。",
                        "Connect both devices to the same Wi-Fi/hotspot.",
                        "カメラとスマートフォンを同じ Wi-Fi または同じテザリングに接続します。"
                    )
                ),
                OnboardingStep(
                    number = "2",
                    title = localizedText("启动 FTP 接收", "Start FTP receive", "FTP 受信を開始"),
                    body = localizedText(
                        "在 PixGo 启动接收，记下地址、端口、用户名和密码。",
                        "Start FTP receive and note the address, port, username, and password.",
                        "PixGo で受信を開始し、アドレス、ポート、ユーザー名、パスワードを確認します。"
                    )
                ),
                OnboardingStep(
                    number = "3",
                    title = localizedText("填到相机", "Enter on camera", "カメラに入力"),
                    body = localizedText(
                        "把这些参数填入相机 FTP 设置，再发送照片。",
                        "Enter these details in the camera's FTP settings, then send photos.",
                        "これらの情報をカメラの FTP 設定に入力し、写真を送信します。"
                    )
                )
            )
        )
    )
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val completionPage = pages.size
    val pagerState = rememberPagerState(
        pageCount = { completionPage + 1 }
    )
    val indicatorPage = pagerState.currentPage.coerceAtMost(pages.lastIndex)

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage >= completionPage) {
            onDone()
        }
    }

    PixGoScaffold(modifier = modifier) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = adaptiveLayout.pagePadding)
                    .padding(top = PixGoSpacing.large, bottom = PixGoSpacing.large)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag(PixGoTestTags.ONBOARDING_ROOT),
                    beyondViewportPageCount = 0
                ) { pageIndex ->
                    if (pageIndex < completionPage) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    top = if (adaptiveLayout.isShortScreen) {
                                        PixGoSpacing.mediumLarge
                                    } else {
                                        PixGoSpacing.doubleExtraLarge
                                    },
                                    bottom = if (adaptiveLayout.isShortScreen) {
                                        PixGoSpacing.mediumLarge
                                    } else {
                                        PixGoSpacing.extraLarge
                                    }
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            OnboardingPageContent(
                                page = pages[pageIndex],
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(PixGoSpacing.mediumLarge))
                OnboardingPageIndicator(
                    pageCount = pages.size,
                    currentPage = indicatorPage,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            val isJapanese = LocalAppLanguage.current == AppLanguage.JAPANESE
            val skipShape = if (isJapanese) RoundedCornerShape(16.dp) else CircleShape

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = PixGoSpacing.medium, end = adaptiveLayout.pagePadding)
                    .testTag(PixGoTestTags.ONBOARDING_SKIP)
                    .then(if (isJapanese) Modifier.height(40.dp).widthIn(min = 56.dp) else Modifier.size(40.dp))
                    .clip(skipShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                        shape = skipShape
                    )
                    .clickable(onClick = onSkip),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = localizedText("跳过", "Skip", "スキップ"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(
    page: OnboardingPage,
    modifier: Modifier = Modifier
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val compactIllustration = adaptiveLayout.isSmallScreen || adaptiveLayout.isShortScreen
    val availableIllustrationWidth =
        (adaptiveLayout.screenWidthDp.dp - adaptiveLayout.pagePadding * 2)
            .coerceAtMost(PixGoLayout.cardMaxWidth)
    val illustrationTargetAspectRatio = when {
        compactIllustration -> 1.38f
        adaptiveLayout.isTabletTheme -> 1.60f
        else -> 1.45f
    }
    val illustrationMinHeight = when {
        adaptiveLayout.isShortScreen -> 180.dp
        adaptiveLayout.isSmallScreen -> 220.dp
        adaptiveLayout.isTabletTheme -> 320.dp
        else -> 260.dp
    }
    val illustrationMaxHeight = when {
        adaptiveLayout.isShortScreen -> 220.dp
        adaptiveLayout.isSmallScreen -> 248.dp
        adaptiveLayout.isTabletTheme -> 360.dp
        else -> 300.dp
    }
    val illustrationHeight = (availableIllustrationWidth / illustrationTargetAspectRatio)
        .coerceIn(illustrationMinHeight, illustrationMaxHeight)
    val illustrationCorner = RoundedCornerShape(if (compactIllustration) 24.dp else 34.dp)
    val badgePadding = if (compactIllustration) PixGoSpacing.mediumLarge else PixGoSpacing.large

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                .height(illustrationHeight)
                .clip(illustrationCorner)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.54f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
                    shape = illustrationCorner
                )
                .testTag(PixGoTestTags.ONBOARDING_ILLUSTRATION),
            contentAlignment = Alignment.Center
        ) {
            OnboardingIllustration(
                kind = page.kind,
                modifier = Modifier.fillMaxSize()
            )

            Text(
                text = page.eyebrow,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(badgePadding)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(if (compactIllustration) PixGoSpacing.medium else PixGoSpacing.large))
        Text(
            text = page.title,
            modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
            style = if (compactIllustration) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(PixGoSpacing.smallMedium))
        Text(
            text = page.body,
            modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
            style = if (compactIllustration) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(if (compactIllustration) PixGoSpacing.medium else PixGoSpacing.large))
        OnboardingGuideSteps(
            steps = page.steps,
            isCompact = compactIllustration,
            modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth)
        )
    }
}

@Composable
private fun OnboardingGuideSteps(
    steps: List<OnboardingStep>,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (isCompact) PixGoSpacing.small else PixGoSpacing.smallMedium)
    ) {
        steps.forEachIndexed { index, step ->
            OnboardingStepCard(
                step = step,
                emphasized = index == 0,
                compact = isCompact
            )
        }
    }
}

@Composable
private fun OnboardingStepCard(
    step: OnboardingStep,
    emphasized: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(if (compact) 18.dp else 22.dp)
    val containerColor = if (emphasized) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
    }
    val numberColor = if (emphasized) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val numberBackground = if (emphasized) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.64f)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = if (emphasized) 0.18f else 0.12f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) PixGoSpacing.medium else PixGoSpacing.mediumLarge,
                    vertical = if (compact) PixGoSpacing.smallMedium else PixGoSpacing.medium
                ),
            horizontalArrangement = Arrangement.spacedBy(if (compact) PixGoSpacing.smallMedium else PixGoSpacing.medium),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 34.dp else 40.dp)
                    .clip(CircleShape)
                    .background(numberBackground)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = step.number,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = numberColor
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = step.title,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = step.body,
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            Box(
                modifier = Modifier
                    .size(width = if (selected) 26.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
                    )
            )
        }
    }
}

@Composable
private fun OnboardingIllustration(
    kind: OnboardingKind,
    modifier: Modifier = Modifier
) {
    val illustrationRes = when (kind) {
        OnboardingKind.USB -> R.drawable.onboarding_usb_illustration
        OnboardingKind.FTP -> R.drawable.onboarding_ftp_illustration
    }

    Image(
        painter = painterResource(id = illustrationRes),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop
    )
}

private fun pointOnCubic(
    start: Offset,
    control1: Offset,
    control2: Offset,
    end: Offset,
    progress: Float
): Offset {
    val t = progress.coerceIn(0f, 1f)
    val inverse = 1f - t
    val inverseSquared = inverse * inverse
    val tSquared = t * t
    return Offset(
        x = inverseSquared * inverse * start.x +
            3f * inverseSquared * t * control1.x +
            3f * inverse * tSquared * control2.x +
            tSquared * t * end.x,
        y = inverseSquared * inverse * start.y +
            3f * inverseSquared * t * control1.y +
            3f * inverse * tSquared * control2.y +
            tSquared * t * end.y
    )
}

private fun DrawScope.drawConnectionBackdrop(
    primary: Color,
    primarySoft: Color,
    secondary: Color,
    tertiary: Color,
    surfaceVariant: Color,
    isDark: Boolean
) {
    val w = size.width
    val h = size.height
    val meshAlpha = if (isDark) 0.20f else 0.28f

    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                primarySoft.copy(alpha = if (isDark) 0.14f else 0.24f),
                surfaceVariant.copy(alpha = if (isDark) 0.18f else 0.30f),
                secondary.copy(alpha = if (isDark) 0.10f else 0.16f)
            ),
            start = Offset.Zero,
            end = Offset(w, h)
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
    )

    val upperRibbon = Path().apply {
        moveTo(w * 0.04f, h * 0.19f)
        cubicTo(w * 0.26f, h * 0.10f, w * 0.44f, h * 0.22f, w * 0.64f, h * 0.15f)
        cubicTo(w * 0.78f, h * 0.10f, w * 0.88f, h * 0.12f, w * 0.98f, h * 0.08f)
        lineTo(w * 0.98f, h * 0.18f)
        cubicTo(w * 0.76f, h * 0.25f, w * 0.56f, h * 0.24f, w * 0.36f, h * 0.28f)
        cubicTo(w * 0.20f, h * 0.31f, w * 0.10f, h * 0.26f, w * 0.04f, h * 0.31f)
        close()
    }
    drawPath(upperRibbon, primary.copy(alpha = if (isDark) 0.10f else 0.13f))

    val lowerRibbon = Path().apply {
        moveTo(w * 0.00f, h * 0.66f)
        cubicTo(w * 0.18f, h * 0.56f, w * 0.34f, h * 0.66f, w * 0.52f, h * 0.58f)
        cubicTo(w * 0.70f, h * 0.50f, w * 0.84f, h * 0.58f, w * 1.00f, h * 0.50f)
        lineTo(w, h * 0.88f)
        lineTo(0f, h * 0.88f)
        close()
    }
    drawPath(lowerRibbon, tertiary.copy(alpha = if (isDark) 0.08f else 0.12f))

    repeat(5) { index ->
        val x = w * (0.15f + index * 0.17f)
        drawLine(
            color = primary.copy(alpha = meshAlpha * 0.12f),
            start = Offset(x, h * 0.08f),
            end = Offset(x - w * 0.12f, h * 0.78f),
            strokeWidth = w * 0.0028f,
            cap = StrokeCap.Round
        )
    }
    repeat(4) { index ->
        val y = h * (0.24f + index * 0.13f)
        drawLine(
            color = secondary.copy(alpha = meshAlpha * 0.13f),
            start = Offset(w * 0.07f, y),
            end = Offset(w * 0.93f, y - h * 0.06f),
            strokeWidth = w * 0.0025f,
            cap = StrokeCap.Round
        )
    }

    drawRoundRect(
        color = surfaceVariant.copy(alpha = if (isDark) 0.30f else 0.44f),
        topLeft = Offset(w * 0.085f, h * 0.735f),
        size = Size(w * 0.83f, h * 0.140f),
        cornerRadius = CornerRadius(h * 0.070f, h * 0.070f)
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                primary.copy(alpha = if (isDark) 0.20f else 0.24f),
                secondary.copy(alpha = if (isDark) 0.10f else 0.16f),
                Color.Transparent
            ),
            start = Offset(w * 0.11f, h * 0.735f),
            end = Offset(w * 0.85f, h * 0.875f)
        ),
        topLeft = Offset(w * 0.105f, h * 0.755f),
        size = Size(w * 0.79f, h * 0.095f),
        cornerRadius = CornerRadius(h * 0.048f, h * 0.048f)
    )

    drawLine(
        color = primary.copy(alpha = if (isDark) 0.24f else 0.30f),
        start = Offset(w * 0.16f, h * 0.765f),
        end = Offset(w * 0.84f, h * 0.765f),
        strokeWidth = w * 0.004f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tertiary.copy(alpha = if (isDark) 0.18f else 0.24f),
        start = Offset(w * 0.24f, h * 0.822f),
        end = Offset(w * 0.74f, h * 0.822f),
        strokeWidth = w * 0.0035f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawUsbGuide(
    palette: OnboardingIllustrationPalette,
    flowPhase: Float,
    pulsePhase: Float
) {
    val w = size.width
    val h = size.height
    val ink = palette.ink
    val softInk = palette.softInk
    val primary = palette.primary
    val secondary = palette.secondary
    val tertiary = palette.tertiary
    val surface = palette.surface
    val lineAlpha = palette.lineAlpha
    val cameraTopLeft = Offset(w * 0.060f, h * 0.330f)
    val cameraSize = Size(w * 0.425f, h * 0.325f)
    val phoneTopLeft = Offset(w * 0.705f, h * 0.145f)
    val phoneSize = Size(w * 0.215f, h * 0.635f)
    val cameraPort = Offset(
        x = cameraTopLeft.x + cameraSize.width * 0.980f,
        y = cameraTopLeft.y + cameraSize.height * 0.555f
    )
    val phonePort = Offset(
        x = phoneTopLeft.x + phoneSize.width * 0.50f,
        y = phoneTopLeft.y + phoneSize.height * 0.985f
    )
    val cameraPlugTip = Offset(cameraPort.x + w * 0.050f, cameraPort.y)
    val phonePlugTip = Offset(phonePort.x, phonePort.y + h * 0.058f)
    val cableControl1 = Offset(w * 0.560f, h * 0.500f)
    val cableControl2 = Offset(w * 0.655f, h * 0.805f)
    val cablePath = Path().apply {
        moveTo(cameraPlugTip.x, cameraPlugTip.y)
        cubicTo(
            cableControl1.x,
            cableControl1.y,
            cableControl2.x,
            cableControl2.y,
            phonePlugTip.x,
            phonePlugTip.y
        )
    }
    val cableShadow = Stroke(width = w * 0.044f, cap = StrokeCap.Round)
    val cableGlow = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
    val cableBody = Stroke(width = w * 0.020f, cap = StrokeCap.Round)
    val cableHighlight = Stroke(
        width = w * 0.0068f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(
            intervals = floatArrayOf(w * 0.030f, w * 0.036f),
            phase = flowPhase * w * 0.230f
        )
    )

    drawRoundRect(
        color = softInk.copy(alpha = if (palette.isDark) 0.16f else 0.075f),
        topLeft = Offset(w * 0.080f, h * 0.742f),
        size = Size(w * 0.815f, h * 0.115f),
        cornerRadius = CornerRadius(h * 0.058f, h * 0.058f)
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                primary.copy(alpha = if (palette.isDark) 0.24f else 0.18f),
                secondary.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
                Color.Transparent
            ),
            start = Offset(w * 0.120f, h * 0.748f),
            end = Offset(w * 0.850f, h * 0.852f)
        ),
        topLeft = Offset(w * 0.110f, h * 0.765f),
        size = Size(w * 0.760f, h * 0.064f),
        cornerRadius = CornerRadius(h * 0.034f, h * 0.034f)
    )
    drawPath(cablePath, ink.copy(alpha = if (palette.isDark) 0.22f else 0.10f), style = cableShadow)
    drawPath(cablePath, palette.cableGlow, style = cableGlow)
    drawPath(cablePath, palette.cableBody, style = cableBody)
    drawPath(cablePath, primary.copy(alpha = lineAlpha), style = cableHighlight)

    drawUsbSymbolBadge(
        center = Offset(w * 0.590f, h * 0.610f),
        radius = w * 0.050f,
        palette = palette,
        pulsePhase = pulsePhase
    )

    repeat(4) { index ->
        val progress = (flowPhase + index * 0.215f) % 1f
        val packetCenter = pointOnCubic(cameraPlugTip, cableControl1, cableControl2, phonePlugTip, progress)
        val packetAlpha = 0.86f - index * 0.11f
        drawCircle(
            color = primary.copy(alpha = (0.22f - index * 0.035f).coerceAtLeast(0.08f)),
            radius = w * (0.026f - index * 0.002f),
            center = packetCenter
        )
        drawTransferPhoto(
            center = packetCenter,
            cardSize = Size(w * (0.062f - index * 0.004f), h * (0.044f - index * 0.003f)),
            surface = surface,
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
            alpha = packetAlpha
        )
    }

    drawCameraNode(
        topLeft = cameraTopLeft,
        nodeSize = cameraSize,
        palette = palette
    )
    drawPhoneNode(
        topLeft = phoneTopLeft,
        nodeSize = phoneSize,
        palette = palette
    )

    val endpointPulseRadius = w * (0.044f + pulsePhase * 0.030f)
    val endpointPulseAlpha = (1f - pulsePhase) * if (palette.isDark) 0.30f else 0.18f

    drawCircle(primary.copy(alpha = endpointPulseAlpha), radius = endpointPulseRadius, center = cameraPlugTip)
    drawCircle(primary.copy(alpha = endpointPulseAlpha), radius = endpointPulseRadius, center = phonePort)
    drawRoundRect(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.82f else 0.72f),
        topLeft = Offset(cameraPort.x - w * 0.006f, cameraPort.y - h * 0.028f),
        size = Size(w * 0.020f, h * 0.056f),
        cornerRadius = CornerRadius(w * 0.006f, w * 0.006f)
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.96f),
        topLeft = Offset(cameraPort.x + w * 0.008f, cameraPort.y - h * 0.023f),
        size = Size(w * 0.058f, h * 0.046f),
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.78f),
        topLeft = Offset(cameraPort.x + w * 0.020f, cameraPort.y - h * 0.011f),
        size = Size(w * 0.033f, h * 0.022f),
        cornerRadius = CornerRadius(w * 0.006f, w * 0.006f)
    )
    drawLine(
        color = primary.copy(alpha = 0.62f),
        start = Offset(cameraPort.x + w * 0.066f, cameraPort.y),
        end = cameraPlugTip,
        strokeWidth = w * 0.010f,
        cap = StrokeCap.Round
    )
    drawRoundRect(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.86f else 0.78f),
        topLeft = Offset(phonePort.x - w * 0.026f, phonePort.y - h * 0.007f),
        size = Size(w * 0.052f, h * 0.014f),
        cornerRadius = CornerRadius(w * 0.005f, w * 0.005f)
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.96f),
        topLeft = Offset(phonePort.x - w * 0.020f, phonePort.y + h * 0.006f),
        size = Size(w * 0.040f, h * 0.058f),
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.82f),
        topLeft = Offset(phonePort.x - w * 0.012f, phonePort.y + h * 0.016f),
        size = Size(w * 0.024f, h * 0.034f),
        cornerRadius = CornerRadius(w * 0.006f, w * 0.006f)
    )

    drawCircle(secondary.copy(alpha = 0.20f), radius = w * 0.038f, center = Offset(phoneTopLeft.x + phoneSize.width * 0.56f, h * 0.835f))
}

private fun DrawScope.drawUsbSymbolBadge(
    center: Offset,
    radius: Float,
    palette: OnboardingIllustrationPalette,
    pulsePhase: Float
) {
    val primary = palette.primary
    val surface = palette.surface
    val shadowOffset = Offset(center.x + radius * 0.13f, center.y + radius * 0.18f)

    drawCircle(
        color = primary.copy(alpha = (1f - pulsePhase) * if (palette.isDark) 0.22f else 0.13f),
        radius = radius * (1.30f + pulsePhase * 0.30f),
        center = center
    )
    drawCircle(
        color = palette.ink.copy(alpha = if (palette.isDark) 0.22f else 0.10f),
        radius = radius * 1.08f,
        center = shadowOffset
    )
    drawCircle(
        color = surface.copy(alpha = 0.97f),
        radius = radius,
        center = center
    )
    drawCircle(
        color = primary.copy(alpha = if (palette.isDark) 0.24f else 0.12f),
        radius = radius * 0.74f,
        center = center
    )

    val hub = Offset(center.x, center.y + radius * 0.18f)
    val top = Offset(center.x, center.y - radius * 0.42f)
    val left = Offset(center.x - radius * 0.46f, center.y + radius * 0.02f)
    val right = Offset(center.x + radius * 0.46f, center.y + radius * 0.02f)
    val stroke = Stroke(width = radius * 0.105f, cap = StrokeCap.Round)
    val iconColor = primary.copy(alpha = 0.90f)

    drawLine(
        color = iconColor,
        start = hub,
        end = top,
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = iconColor,
        start = hub,
        end = left,
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = iconColor,
        start = hub,
        end = right,
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )

    val arrow = Path().apply {
        moveTo(top.x, top.y - radius * 0.18f)
        lineTo(top.x - radius * 0.145f, top.y + radius * 0.030f)
        lineTo(top.x + radius * 0.145f, top.y + radius * 0.030f)
        close()
    }
    drawPath(arrow, iconColor)
    drawRoundRect(
        color = iconColor,
        topLeft = Offset(left.x - radius * 0.120f, left.y - radius * 0.120f),
        size = Size(radius * 0.240f, radius * 0.240f),
        cornerRadius = CornerRadius(radius * 0.042f, radius * 0.042f)
    )
    drawCircle(
        color = iconColor,
        radius = radius * 0.130f,
        center = right
    )
    drawCircle(
        color = iconColor,
        radius = radius * 0.145f,
        center = hub
    )
}

private fun DrawScope.drawFtpGuide(
    palette: OnboardingIllustrationPalette,
    flowPhase: Float,
    pulsePhase: Float
) {
    val w = size.width
    val h = size.height
    val ink = palette.ink
    val softInk = palette.softInk
    val primary = palette.primary
    val secondary = palette.secondary
    val tertiary = palette.tertiary
    val surface = palette.surface
    val lineAlpha = palette.lineAlpha
    val phoneTopLeft = Offset(w * 0.095f, h * 0.22f)
    val phoneSize = Size(w * 0.205f, h * 0.56f)
    val cameraTopLeft = Offset(w * 0.605f, h * 0.275f)
    val cameraSize = Size(w * 0.34f, h * 0.27f)
    val routerCenter = Offset(w * 0.50f, h * 0.610f)
    val phoneAnchor = Offset(phoneTopLeft.x + phoneSize.width * 0.96f, phoneTopLeft.y + phoneSize.height * 0.35f)
    val cameraAnchor = Offset(cameraTopLeft.x + cameraSize.width * 0.13f, cameraTopLeft.y + cameraSize.height * 0.60f)
    val routerLeft = Offset(routerCenter.x - w * 0.098f, routerCenter.y - h * 0.010f)
    val routerRight = Offset(routerCenter.x + w * 0.098f, routerCenter.y - h * 0.010f)
    val phoneControl1 = Offset(w * 0.340f, h * 0.330f)
    val phoneControl2 = Offset(w * 0.365f, h * 0.565f)
    val cameraControl1 = Offset(w * 0.620f, h * 0.455f)
    val cameraControl2 = Offset(w * 0.620f, h * 0.585f)
    val dashed = Stroke(
        width = w * 0.010f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(
            floatArrayOf(w * 0.032f, w * 0.026f),
            flowPhase * w * 0.12f
        )
    )
    val phonePath = Path().apply {
        moveTo(phoneAnchor.x, phoneAnchor.y)
        cubicTo(phoneControl1.x, phoneControl1.y, phoneControl2.x, phoneControl2.y, routerLeft.x, routerLeft.y)
    }
    val cameraPath = Path().apply {
        moveTo(cameraAnchor.x, cameraAnchor.y)
        cubicTo(cameraControl1.x, cameraControl1.y, cameraControl2.x, cameraControl2.y, routerRight.x, routerRight.y)
    }

    drawPath(phonePath, ink.copy(alpha = if (palette.isDark) 0.18f else 0.08f), style = Stroke(width = w * 0.026f, cap = StrokeCap.Round))
    drawPath(cameraPath, ink.copy(alpha = if (palette.isDark) 0.18f else 0.08f), style = Stroke(width = w * 0.026f, cap = StrokeCap.Round))
    drawPath(phonePath, primary.copy(alpha = if (palette.isDark) 0.22f else 0.12f), style = Stroke(width = w * 0.019f, cap = StrokeCap.Round))
    drawPath(cameraPath, secondary.copy(alpha = if (palette.isDark) 0.22f else 0.12f), style = Stroke(width = w * 0.019f, cap = StrokeCap.Round))
    drawPath(phonePath, primary.copy(alpha = lineAlpha), style = dashed)
    drawPath(cameraPath, secondary.copy(alpha = lineAlpha), style = dashed)

    repeat(3) { index ->
        val progress = (flowPhase + index * 0.30f) % 1f
        val packetCenter = pointOnCubic(phoneAnchor, phoneControl1, phoneControl2, routerLeft, progress)
        drawCircle(
            color = primary.copy(alpha = (0.18f - index * 0.035f).coerceAtLeast(0.08f)),
            radius = w * (0.024f - index * 0.002f),
            center = packetCenter
        )
        drawTransferPhoto(
            center = packetCenter,
            cardSize = Size(w * (0.054f - index * 0.003f), h * (0.038f - index * 0.002f)),
            surface = surface,
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
            alpha = 0.78f - index * 0.14f
        )
        val cameraProgress = (flowPhase + 0.22f + index * 0.30f) % 1f
        val cameraPacketCenter = pointOnCubic(cameraAnchor, cameraControl1, cameraControl2, routerRight, cameraProgress)
        drawCircle(
            color = secondary.copy(alpha = (0.18f - index * 0.035f).coerceAtLeast(0.08f)),
            radius = w * (0.024f - index * 0.002f),
            center = cameraPacketCenter
        )
        drawTransferPhoto(
            center = cameraPacketCenter,
            cardSize = Size(w * (0.054f - index * 0.003f), h * (0.038f - index * 0.002f)),
            surface = surface,
            primary = secondary,
            secondary = primary,
            tertiary = tertiary,
            alpha = 0.76f - index * 0.14f
        )
    }

    drawPhoneNode(
        topLeft = phoneTopLeft,
        nodeSize = phoneSize,
        palette = palette
    )
    drawCameraNode(
        topLeft = cameraTopLeft,
        nodeSize = cameraSize,
        palette = palette
    )

    val hotspotCenter = Offset(phoneTopLeft.x + phoneSize.width * 0.78f, phoneTopLeft.y + phoneSize.height * 0.25f)
    val hotspotPulse = pulsePhase
    listOf(0.060f, 0.100f).forEachIndexed { index, radiusFactor ->
        val radius = radiusFactor + hotspotPulse * 0.014f
        drawArc(
            color = primary.copy(alpha = 0.42f - index * 0.08f - hotspotPulse * 0.12f),
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(hotspotCenter.x - w * radius, hotspotCenter.y - w * radius),
            size = Size(w * radius * 2f, w * radius * 2f),
            style = Stroke(width = w * 0.008f, cap = StrokeCap.Round)
        )
    }

    drawSharedWifiNode(
        center = routerCenter,
        palette = palette,
        pulsePhase = pulsePhase
    )

    val cameraWifiCenter = Offset(cameraTopLeft.x + cameraSize.width * 0.46f, cameraTopLeft.y - h * 0.010f)
    val cameraPulse = (pulsePhase + 0.68f) % 1f
    listOf(0.065f, 0.105f).forEachIndexed { index, radiusFactor ->
        val radius = radiusFactor + cameraPulse * 0.014f
        drawArc(
            color = secondary.copy(alpha = 0.40f - index * 0.08f - cameraPulse * 0.12f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(cameraWifiCenter.x - w * radius, cameraWifiCenter.y - w * radius),
            size = Size(w * radius * 2f, w * radius * 2f),
            style = Stroke(width = w * 0.007f, cap = StrokeCap.Round)
        )
    }

    drawRoundRect(
        color = tertiary.copy(alpha = 0.16f),
        topLeft = Offset(w * 0.340f, h * 0.728f),
        size = Size(w * 0.320f, h * 0.082f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawLine(
        color = softInk.copy(alpha = 0.36f),
        start = Offset(w * 0.392f, h * 0.753f),
        end = Offset(w * 0.608f, h * 0.753f),
        strokeWidth = w * 0.007f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = secondary.copy(alpha = 0.50f),
        start = Offset(w * 0.392f, h * 0.780f),
        end = Offset(w * 0.552f, h * 0.780f),
        strokeWidth = w * 0.007f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = primary.copy(alpha = 0.72f),
        start = Offset(routerCenter.x, routerCenter.y + h * 0.050f),
        end = Offset(routerCenter.x, h * 0.714f),
        strokeWidth = w * 0.010f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSharedWifiNode(
    center: Offset,
    palette: OnboardingIllustrationPalette,
    pulsePhase: Float
) {
    val w = size.width
    val h = size.height
    val ink = palette.ink
    val primary = palette.primary
    val secondary = palette.secondary
    val surface = palette.surface
    val signalBase = Offset(center.x, center.y + h * 0.040f)
    val outerPulse = (pulsePhase + 0.34f) % 1f

    drawCircle(
        color = primary.copy(alpha = (1f - pulsePhase) * if (palette.isDark) 0.24f else 0.13f),
        radius = w * (0.105f + pulsePhase * 0.052f),
        center = center
    )
    drawCircle(primary.copy(alpha = if (palette.isDark) 0.21f else 0.13f), radius = w * 0.118f, center = center)

    listOf(0.115f, 0.155f).forEachIndexed { index, radiusFactor ->
        val radius = w * (radiusFactor + outerPulse * 0.014f)
        drawArc(
            color = primary.copy(alpha = 0.28f - index * 0.06f - outerPulse * 0.08f),
            startAngle = 220f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(signalBase.x - radius, signalBase.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = w * 0.007f, cap = StrokeCap.Round)
        )
    }

    drawCircle(
        color = ink.copy(alpha = if (palette.isDark) 0.20f else 0.10f),
        radius = w * 0.080f,
        center = Offset(center.x + w * 0.010f, center.y + h * 0.012f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                surface.copy(alpha = 0.98f),
                if (palette.isDark) palette.deviceBody.copy(alpha = 0.74f) else surface.copy(alpha = 0.94f),
                secondary.copy(alpha = if (palette.isDark) 0.34f else 0.20f)
            ),
            center = center,
            radius = w * 0.094f
        ),
        radius = w * 0.084f,
        center = center
    )
    drawCircle(
        color = primary.copy(alpha = 0.13f),
        radius = w * 0.064f,
        center = center
    )

    val wifiStroke = Stroke(width = w * 0.011f, cap = StrokeCap.Round)
    listOf(0.036f, 0.062f, 0.088f).forEachIndexed { index, radiusFactor ->
        val radius = w * radiusFactor
        drawArc(
            color = primary.copy(alpha = 0.86f - index * 0.12f),
            startAngle = 220f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(signalBase.x - radius, signalBase.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = wifiStroke
        )
    }
    drawCircle(
        color = primary.copy(alpha = 0.88f),
        radius = w * 0.011f,
        center = signalBase
    )
}

private fun DrawScope.drawPhoneNode(
    topLeft: Offset,
    nodeSize: Size,
    palette: OnboardingIllustrationPalette
) {
    val w = size.width
    val ink = palette.ink
    val surface = palette.phoneScreen
    val primary = palette.primary
    val secondary = palette.secondary
    val outerCorner = CornerRadius(nodeSize.width * 0.18f, nodeSize.width * 0.18f)
    val screenCorner = CornerRadius(nodeSize.width * 0.12f, nodeSize.width * 0.12f)
    val screenTopLeft = Offset(topLeft.x + nodeSize.width * 0.095f, topLeft.y + nodeSize.height * 0.060f)
    val screenSize = Size(nodeSize.width * 0.81f, nodeSize.height * 0.875f)

    drawRoundRect(
        color = palette.deviceGlow,
        topLeft = Offset(topLeft.x - nodeSize.width * 0.10f, topLeft.y + nodeSize.height * 0.02f),
        size = Size(nodeSize.width * 1.18f, nodeSize.height * 0.98f),
        cornerRadius = CornerRadius(nodeSize.width * 0.23f, nodeSize.width * 0.23f)
    )
    drawRoundRect(
        color = ink.copy(alpha = if (palette.isDark) 0.24f else 0.12f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.04f, topLeft.y + nodeSize.height * 0.035f),
        size = nodeSize,
        cornerRadius = outerCorner
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(palette.phoneFrame, palette.phoneFrameEnd),
            start = topLeft,
            end = Offset(topLeft.x + nodeSize.width, topLeft.y + nodeSize.height)
        ),
        topLeft = topLeft,
        size = nodeSize,
        cornerRadius = outerCorner
    )
    drawRoundRect(
        color = surface,
        topLeft = screenTopLeft,
        size = screenSize,
        cornerRadius = screenCorner
    )
    drawRoundRect(
        color = palette.deviceEdge,
        topLeft = topLeft,
        size = nodeSize,
        cornerRadius = outerCorner,
        style = Stroke(width = w * if (palette.isDark) 0.0065f else 0.0045f)
    )
    drawRoundRect(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.62f else 0.30f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.34f, topLeft.y + nodeSize.height * 0.080f),
        size = Size(nodeSize.width * 0.32f, nodeSize.height * 0.012f),
        cornerRadius = CornerRadius(w * 0.005f, w * 0.005f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.13f),
        topLeft = Offset(screenTopLeft.x + screenSize.width * 0.12f, screenTopLeft.y + screenSize.height * 0.105f),
        size = Size(screenSize.width * 0.76f, screenSize.height * 0.210f),
        cornerRadius = CornerRadius(w * 0.020f, w * 0.020f)
    )
    drawPhotoStack(
        topLeft = Offset(screenTopLeft.x + screenSize.width * 0.26f, screenTopLeft.y + screenSize.height * 0.135f),
        cardSize = Size(screenSize.width * 0.28f, screenSize.height * 0.100f),
        surface = surface,
        primary = primary,
        secondary = secondary,
        tertiary = primary
    )
    drawRoundRect(
        color = palette.ink.copy(alpha = if (palette.isDark) 0.24f else 0.16f),
        topLeft = Offset(screenTopLeft.x + screenSize.width * 0.19f, screenTopLeft.y + screenSize.height * 0.370f),
        size = Size(screenSize.width * 0.62f, screenSize.height * 0.026f),
        cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.68f),
        topLeft = Offset(screenTopLeft.x + screenSize.width * 0.19f, screenTopLeft.y + screenSize.height * 0.370f),
        size = Size(screenSize.width * 0.42f, screenSize.height * 0.026f),
        cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
    )

    val tileSize = Size(screenSize.width * 0.245f, screenSize.height * 0.118f)
    val tileTop = screenTopLeft.y + screenSize.height * 0.490f
    repeat(2) { row ->
        repeat(2) { column ->
            val tileTopLeft = Offset(
                x = screenTopLeft.x + screenSize.width * (0.185f + column * 0.335f),
                y = tileTop + row * screenSize.height * 0.158f
            )
            drawMiniPhotoTile(
                topLeft = tileTopLeft,
                tileSize = tileSize,
                surface = surface,
                primary = if ((row + column) % 2 == 0) primary else secondary,
                secondary = if ((row + column) % 2 == 0) secondary else primary,
                tertiary = primary,
                alpha = 0.94f
            )
        }
    }

    drawCircle(
        color = primary.copy(alpha = 0.74f),
        radius = nodeSize.width * 0.026f,
        center = Offset(screenTopLeft.x + screenSize.width * 0.78f, screenTopLeft.y + screenSize.height * 0.820f)
    )
    drawLine(
        color = palette.ink.copy(alpha = if (palette.isDark) 0.26f else 0.18f),
        start = Offset(screenTopLeft.x + screenSize.width * 0.22f, screenTopLeft.y + screenSize.height * 0.820f),
        end = Offset(screenTopLeft.x + screenSize.width * 0.62f, screenTopLeft.y + screenSize.height * 0.820f),
        strokeWidth = nodeSize.width * 0.020f,
        cap = StrokeCap.Round
    )
    drawRoundRect(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.64f else 0.26f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.36f, topLeft.y + nodeSize.height * 0.90f),
        size = Size(nodeSize.width * 0.28f, nodeSize.height * 0.012f),
        cornerRadius = CornerRadius(w * 0.005f, w * 0.005f)
    )
}

private fun DrawScope.drawCameraNode(
    topLeft: Offset,
    nodeSize: Size,
    palette: OnboardingIllustrationPalette
) {
    val w = size.width
    val ink = palette.ink
    val surface = palette.surface
    val surfaceVariant = palette.surfaceVariant
    val secondary = palette.secondary
    val tertiary = palette.tertiary
    val bodyCorner = CornerRadius(nodeSize.width * 0.095f, nodeSize.width * 0.095f)
    val topPlate = Offset(topLeft.x + nodeSize.width * 0.18f, topLeft.y - nodeSize.height * 0.18f)

    drawRoundRect(
        color = palette.deviceGlow,
        topLeft = Offset(topLeft.x - nodeSize.width * 0.04f, topLeft.y - nodeSize.height * 0.06f),
        size = Size(nodeSize.width * 1.08f, nodeSize.height * 1.12f),
        cornerRadius = CornerRadius(nodeSize.width * 0.14f, nodeSize.width * 0.14f)
    )

    drawLine(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.42f else 0.18f),
        start = Offset(topLeft.x + nodeSize.width * 0.05f, topLeft.y + nodeSize.height * 0.16f),
        end = Offset(topLeft.x + nodeSize.width * 0.30f, topLeft.y - nodeSize.height * 0.16f),
        strokeWidth = w * 0.008f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.42f else 0.18f),
        start = Offset(topLeft.x + nodeSize.width * 0.95f, topLeft.y + nodeSize.height * 0.16f),
        end = Offset(topLeft.x + nodeSize.width * 0.70f, topLeft.y - nodeSize.height * 0.16f),
        strokeWidth = w * 0.008f,
        cap = StrokeCap.Round
    )
    drawRoundRect(
        color = ink.copy(alpha = 0.10f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.025f, topLeft.y + nodeSize.height * 0.06f),
        size = nodeSize,
        cornerRadius = bodyCorner
    )
    drawRoundRect(
        color = palette.deviceBodyEnd.copy(alpha = if (palette.isDark) 0.68f else 0.18f),
        topLeft = topPlate,
        size = Size(nodeSize.width * 0.48f, nodeSize.height * 0.22f),
        cornerRadius = CornerRadius(w * 0.018f, w * 0.018f)
    )
    drawRoundRect(
        color = palette.deviceEdge.copy(alpha = if (palette.isDark) 0.66f else 0.34f),
        topLeft = topPlate,
        size = Size(nodeSize.width * 0.48f, nodeSize.height * 0.22f),
        cornerRadius = CornerRadius(w * 0.018f, w * 0.018f),
        style = Stroke(width = w * 0.004f)
    )
    drawCircle(
        color = ink.copy(alpha = 0.26f),
        radius = nodeSize.width * 0.060f,
        center = Offset(topLeft.x + nodeSize.width * 0.22f, topLeft.y - nodeSize.height * 0.08f)
    )
    drawCircle(
        color = secondary.copy(alpha = 0.54f),
        radius = nodeSize.width * 0.036f,
        center = Offset(topLeft.x + nodeSize.width * 0.22f, topLeft.y - nodeSize.height * 0.08f)
    )
    drawRoundRect(
        color = tertiary.copy(alpha = 0.62f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.70f, topLeft.y - nodeSize.height * 0.11f),
        size = Size(nodeSize.width * 0.18f, nodeSize.height * 0.10f),
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(palette.deviceBody, palette.deviceBodyEnd),
            start = topLeft,
            end = Offset(topLeft.x + nodeSize.width, topLeft.y + nodeSize.height)
        ),
        topLeft = topLeft,
        size = nodeSize,
        cornerRadius = bodyCorner
    )
    drawRoundRect(
        color = palette.deviceEdge,
        topLeft = topLeft,
        size = nodeSize,
        cornerRadius = bodyCorner,
        style = Stroke(width = w * if (palette.isDark) 0.0072f else 0.0055f)
    )
    drawRoundRect(
        color = palette.cameraGrip,
        topLeft = Offset(topLeft.x + nodeSize.width * 0.04f, topLeft.y + nodeSize.height * 0.16f),
        size = Size(nodeSize.width * 0.16f, nodeSize.height * 0.68f),
        cornerRadius = CornerRadius(w * 0.018f, w * 0.018f)
    )
    drawRoundRect(
        color = ink.copy(alpha = 0.11f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.070f, topLeft.y + nodeSize.height * 0.240f),
        size = Size(nodeSize.width * 0.100f, nodeSize.height * 0.470f),
        cornerRadius = CornerRadius(w * 0.016f, w * 0.016f)
    )
    drawRoundRect(
        color = palette.cameraGrip.copy(alpha = if (palette.isDark) 0.62f else 0.34f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.78f, topLeft.y + nodeSize.height * 0.09f),
        size = Size(nodeSize.width * 0.17f, nodeSize.height * 0.82f),
        cornerRadius = CornerRadius(w * 0.026f, w * 0.026f)
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.72f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.25f, topLeft.y + nodeSize.height * 0.08f),
        size = Size(nodeSize.width * 0.32f, nodeSize.height * 0.10f),
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        color = secondary.copy(alpha = 0.22f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.270f, topLeft.y + nodeSize.height * 0.105f),
        size = Size(nodeSize.width * 0.180f, nodeSize.height * 0.045f),
        cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
    )
    drawMiniPhotoTile(
        topLeft = Offset(topLeft.x + nodeSize.width * 0.590f, topLeft.y + nodeSize.height * 0.145f),
        tileSize = Size(nodeSize.width * 0.155f, nodeSize.height * 0.150f),
        surface = surface,
        primary = secondary,
        secondary = tertiary,
        tertiary = secondary,
        alpha = 0.92f
    )

    val lensCenter = Offset(topLeft.x + nodeSize.width * 0.50f, topLeft.y + nodeSize.height * 0.55f)
    drawCircle(palette.deviceEdge.copy(alpha = if (palette.isDark) 0.40f else 0.24f), radius = nodeSize.width * 0.270f, center = lensCenter)
    drawCircle(if (palette.isDark) palette.primarySoft.copy(alpha = 0.82f) else surfaceVariant.copy(alpha = 0.90f), radius = nodeSize.width * 0.222f, center = lensCenter)
    drawCircle(secondary.copy(alpha = 0.78f), radius = nodeSize.width * 0.171f, center = lensCenter)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(surface.copy(alpha = 0.96f), secondary.copy(alpha = 0.55f), palette.cameraLensDark),
            center = lensCenter,
            radius = nodeSize.width * 0.135f
        ),
        radius = nodeSize.width * 0.116f,
        center = lensCenter
    )
    drawCircle(surface.copy(alpha = 0.94f), radius = nodeSize.width * 0.052f, center = lensCenter)
    drawCircle(ink.copy(alpha = 0.30f), radius = nodeSize.width * 0.030f, center = lensCenter)
    drawCircle(
        color = surface.copy(alpha = 0.58f),
        radius = nodeSize.width * 0.024f,
        center = Offset(lensCenter.x - nodeSize.width * 0.052f, lensCenter.y - nodeSize.height * 0.080f)
    )
    drawCircle(
        color = tertiary.copy(alpha = 0.94f),
        radius = nodeSize.width * 0.034f,
        center = Offset(topLeft.x + nodeSize.width * 0.84f, topLeft.y + nodeSize.height * 0.27f)
    )
    drawCircle(
        color = ink.copy(alpha = 0.18f),
        radius = nodeSize.width * 0.026f,
        center = Offset(topLeft.x + nodeSize.width * 0.28f, topLeft.y + nodeSize.height * 0.30f)
    )
    drawLine(
        color = surface.copy(alpha = 0.30f),
        start = Offset(topLeft.x + nodeSize.width * 0.08f, topLeft.y + nodeSize.height * 0.28f),
        end = Offset(topLeft.x + nodeSize.width * 0.16f, topLeft.y + nodeSize.height * 0.22f),
        strokeWidth = w * 0.006f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = surface.copy(alpha = 0.22f),
        start = Offset(topLeft.x + nodeSize.width * 0.08f, topLeft.y + nodeSize.height * 0.44f),
        end = Offset(topLeft.x + nodeSize.width * 0.16f, topLeft.y + nodeSize.height * 0.38f),
        strokeWidth = w * 0.006f,
        cap = StrokeCap.Round
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.46f),
        topLeft = Offset(topLeft.x + nodeSize.width * 0.800f, topLeft.y + nodeSize.height * 0.690f),
        size = Size(nodeSize.width * 0.115f, nodeSize.height * 0.035f),
        cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
    )
    drawCircle(
        color = secondary.copy(alpha = 0.82f),
        radius = nodeSize.width * 0.022f,
        center = Offset(topLeft.x + nodeSize.width * 0.835f, topLeft.y + nodeSize.height * 0.805f)
    )
    drawCircle(
        color = surface.copy(alpha = 0.68f),
        radius = nodeSize.width * 0.016f,
        center = Offset(topLeft.x + nodeSize.width * 0.885f, topLeft.y + nodeSize.height * 0.805f)
    )
}

private fun DrawScope.drawPhotoStack(
    topLeft: Offset,
    cardSize: Size,
    surface: Color,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val w = size.width
    val side = minOf(cardSize.width, cardSize.height)
    val photoSize = Size(side, side)
    val photoTopLeft = Offset(
        x = topLeft.x + (cardSize.width - side) / 2f,
        y = topLeft.y + (cardSize.height - side) / 2f
    )
    drawRoundRect(
        color = secondary.copy(alpha = 0.25f),
        topLeft = Offset(photoTopLeft.x + photoSize.width * 0.52f, photoTopLeft.y + photoSize.height * 0.20f),
        size = photoSize,
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.96f),
        topLeft = photoTopLeft,
        size = photoSize,
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.22f),
        topLeft = Offset(photoTopLeft.x + photoSize.width * 0.08f, photoTopLeft.y + photoSize.height * 0.10f),
        size = Size(photoSize.width * 0.84f, photoSize.height * 0.80f),
        cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
    )
    val mountain = Path().apply {
        moveTo(photoTopLeft.x + photoSize.width * 0.12f, photoTopLeft.y + photoSize.height * 0.82f)
        lineTo(photoTopLeft.x + photoSize.width * 0.42f, photoTopLeft.y + photoSize.height * 0.48f)
        lineTo(photoTopLeft.x + photoSize.width * 0.62f, photoTopLeft.y + photoSize.height * 0.70f)
        lineTo(photoTopLeft.x + photoSize.width * 0.78f, photoTopLeft.y + photoSize.height * 0.55f)
        lineTo(photoTopLeft.x + photoSize.width * 0.92f, photoTopLeft.y + photoSize.height * 0.82f)
        close()
    }
    drawPath(mountain, secondary.copy(alpha = 0.54f))
    drawCircle(
        color = tertiary.copy(alpha = 0.72f),
        radius = photoSize.width * 0.11f,
        center = Offset(photoTopLeft.x + photoSize.width * 0.74f, photoTopLeft.y + photoSize.height * 0.30f)
    )
}

private fun DrawScope.drawMiniPhotoTile(
    topLeft: Offset,
    tileSize: Size,
    surface: Color,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    alpha: Float
) {
    val w = size.width
    val side = minOf(tileSize.width, tileSize.height)
    val photoSize = Size(side, side)
    val photoTopLeft = Offset(
        x = topLeft.x + (tileSize.width - side) / 2f,
        y = topLeft.y + (tileSize.height - side) / 2f
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.92f * alpha),
        topLeft = photoTopLeft,
        size = photoSize,
        cornerRadius = CornerRadius(w * 0.010f, w * 0.010f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.20f * alpha),
        topLeft = Offset(photoTopLeft.x + photoSize.width * 0.09f, photoTopLeft.y + photoSize.height * 0.10f),
        size = Size(photoSize.width * 0.82f, photoSize.height * 0.80f),
        cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
    )
    val mountain = Path().apply {
        moveTo(photoTopLeft.x + photoSize.width * 0.11f, photoTopLeft.y + photoSize.height * 0.82f)
        lineTo(photoTopLeft.x + photoSize.width * 0.37f, photoTopLeft.y + photoSize.height * 0.52f)
        lineTo(photoTopLeft.x + photoSize.width * 0.56f, photoTopLeft.y + photoSize.height * 0.70f)
        lineTo(photoTopLeft.x + photoSize.width * 0.75f, photoTopLeft.y + photoSize.height * 0.46f)
        lineTo(photoTopLeft.x + photoSize.width * 0.91f, photoTopLeft.y + photoSize.height * 0.82f)
        close()
    }
    drawPath(mountain, secondary.copy(alpha = 0.50f * alpha))
    drawCircle(
        color = tertiary.copy(alpha = 0.68f * alpha),
        radius = photoSize.width * 0.095f,
        center = Offset(photoTopLeft.x + photoSize.width * 0.72f, photoTopLeft.y + photoSize.height * 0.30f)
    )
}

private fun DrawScope.drawTransferPhoto(
    center: Offset,
    cardSize: Size,
    surface: Color,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    alpha: Float
) {
    val w = size.width
    val side = minOf(cardSize.width, cardSize.height)
    val photoSize = Size(side, side)
    val topLeft = Offset(center.x - side / 2f, center.y - side / 2f)
    drawRoundRect(
        color = primary.copy(alpha = 0.22f * alpha),
        topLeft = Offset(topLeft.x + photoSize.width * 0.12f, topLeft.y + photoSize.height * 0.16f),
        size = photoSize,
        cornerRadius = CornerRadius(w * 0.009f, w * 0.009f)
    )
    drawRoundRect(
        color = surface.copy(alpha = 0.90f * alpha),
        topLeft = topLeft,
        size = photoSize,
        cornerRadius = CornerRadius(w * 0.009f, w * 0.009f)
    )
    drawRoundRect(
        color = primary.copy(alpha = 0.24f * alpha),
        topLeft = Offset(topLeft.x + photoSize.width * 0.10f, topLeft.y + photoSize.height * 0.12f),
        size = Size(photoSize.width * 0.80f, photoSize.height * 0.76f),
        cornerRadius = CornerRadius(w * 0.007f, w * 0.007f)
    )
    val mountain = Path().apply {
        moveTo(topLeft.x + photoSize.width * 0.12f, topLeft.y + photoSize.height * 0.80f)
        lineTo(topLeft.x + photoSize.width * 0.40f, topLeft.y + photoSize.height * 0.48f)
        lineTo(topLeft.x + photoSize.width * 0.57f, topLeft.y + photoSize.height * 0.68f)
        lineTo(topLeft.x + photoSize.width * 0.76f, topLeft.y + photoSize.height * 0.52f)
        lineTo(topLeft.x + photoSize.width * 0.90f, topLeft.y + photoSize.height * 0.80f)
        close()
    }
    drawPath(mountain, secondary.copy(alpha = 0.52f * alpha))
    drawCircle(
        color = tertiary.copy(alpha = 0.68f * alpha),
        radius = photoSize.width * 0.10f,
        center = Offset(topLeft.x + photoSize.width * 0.72f, topLeft.y + photoSize.height * 0.30f)
    )
}
