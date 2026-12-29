package io.github.liuran001.mmliquidglass

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

private val DuoGreen = Color(0xFF07C160)
private val DuoGreenDark = Color(0xFF4CD98A)

private val DuoLightColors = lightColorScheme(
    primary = DuoGreen,
    onPrimary = Color.White,
    primaryVariant = Color(0xFF06AD56),
    onPrimaryVariant = Color(0xFFD8FFE9),
    primaryContainer = Color(0xFF2BCE7C),
    onPrimaryContainer = Color.White,
    disabledPrimary = Color(0xFFBDE8CE),
    disabledOnPrimary = Color(0xFFF2FBF6),
    disabledPrimaryButton = Color(0xFFBDE8CE),
    disabledOnPrimaryButton = Color(0xFFF3FCF6),
    secondary = Color(0xFFEDF5EF),
    secondaryVariant = Color(0xFFEFF5F0),
    tertiaryContainer = Color(0xFFEAF8EF),
    onTertiaryContainer = Color(0xFF078A46),
    tertiaryContainerVariant = Color(0xFFEAF8EF),
    background = Color(0xFFF6F8F6),
    onBackground = Color(0xFF16211A),
    onBackgroundVariant = Color(0xFF6D7B72),
    surface = Color(0xFFF6F8F6),
    onSurface = Color(0xFF16211A),
    surfaceContainer = Color.White,
    onSurfaceContainer = Color(0xFF16211A),
    surfaceVariant = Color.White,
    outline = Color(0xFFDFE7E1),
    dividerLine = Color(0xFFE7ECE8),
    sliderKeyPointForeground = DuoGreen,
)

private val DuoDarkColors = darkColorScheme(
    primary = DuoGreenDark,
    onPrimary = Color(0xFF062212),
    primaryVariant = Color(0xFF3BCB7C),
    onPrimaryVariant = Color(0xFFBFF3D5),
    primaryContainer = Color(0xFF22B862),
    onPrimaryContainer = Color(0xFF062212),
    disabledPrimary = Color(0xFF2A4435),
    disabledOnPrimary = Color(0xFF6F8F7C),
    disabledPrimaryButton = Color(0xFF2A4435),
    disabledOnPrimaryButton = Color(0xFF789A84),
    tertiaryContainer = Color(0xFF172A20),
    onTertiaryContainer = Color(0xFF56E496),
    tertiaryContainerVariant = Color(0xFF172A20),
    background = Color(0xFF151A17),
    onBackground = Color(0xFFEDF5EF),
    onBackgroundVariant = Color(0xFF9AA9A0),
    surface = Color(0xFF151A17),
    onSurface = Color(0xFFEDF5EF),
    surfaceContainer = Color(0xFF1E2621),
    onSurfaceContainer = Color(0xFFEDF5EF),
    surfaceVariant = Color(0xFF1E2621),
    outline = Color(0xFF2F3D34),
    dividerLine = Color(0xFF2C3A31),
    sliderKeyPointForeground = DuoGreenDark,
)

/** Shared, one-shot LSPosed connection state for the MIUIX home page. */
object DuoFrameworkState {
    private val registered = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    @JvmStatic var boundService: XposedService? = null
    var framework by mutableStateOf("正在连接 LSPosed…")
    var scope by mutableStateOf("")
    var connected by mutableStateOf(false)

    fun observe() {
        if (!registered.compareAndSet(false, true)) return
        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                boundService = service
                io.execute {
                    val name = runCatching {
                        service.frameworkName + " " + service.frameworkVersion
                    }.getOrDefault("LSPosed 已连接")
                    val apps = runCatching { service.scope }.getOrDefault(emptyList())
                    val target = if (apps.contains(HostApp.PKG)) "已启用 · 微信" else "尚未勾选微信"
                    main.post {
                        framework = name
                        scope = target
                        connected = apps.contains(HostApp.PKG)
                    }
                }
            }

            override fun onServiceDied(service: XposedService) {
                if (boundService == service) boundService = null
                main.post {
                    framework = "LSPosed 未连接"
                    scope = "请在 LSPosed 中启用本模块"
                    connected = false
                }
            }
        })
        main.postDelayed({
            if (!connected && framework == "正在连接 LSPosed…") {
                framework = "等待 LSPosed 服务"
                scope = "首次启用后请完全退出并重新打开微信"
            }
        }, 3500)
    }
}

class IntroActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LauncherIconController.apply(this)
        DuoFrameworkState.observe()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            val dark = isSystemInDarkTheme()
            LaunchedEffect(dark) {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val controller = remember(dark) {
                ThemeController(
                    colorSchemeMode = ColorSchemeMode.System,
                    lightColors = DuoLightColors,
                    darkColors = DuoDarkColors,
                    isDark = dark,
                )
            }
            MiuixTheme(controller = controller) {
                IntroScreen()
            }
        }
    }
}

@Composable
private fun IntroScreen() {
    val colors = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        topBar = {
            FrostedTopBar {
                TopAppBar(
                    title = "WeChatDuo",
                    subtitle = "微信专属液态玻璃",
                    largeTitle = "概览",
                    color = Color.Transparent,
                    titleColor = colors.onSurface,
                    largeTitleColor = colors.onSurface,
                    subtitleColor = colors.onBackgroundVariant,
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal),
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = inner.calculateTopPadding() + 8.dp,
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { HeroCard() }
            item { SectionTitle("当前状态") }
            item { StatusCard() }
            item { SectionTitle("使用指南") }
            item { GuideCard() }
            item { ActionCard() }
        }
    }
}

@Composable
private fun FrostedTopBar(content: @Composable () -> Unit) {
    val surface = MiuixTheme.colorScheme.surface
    val stops = remember(surface) {
        val count = 12
        Array(count) { i ->
            val pos = i / (count - 1f)
            val t = ((pos - 0.35f) / 0.65f).coerceIn(0f, 1f)
            val alpha = 0.5f * (1f + kotlin.math.cos(Math.PI * t).toFloat())
            pos to surface.copy(alpha = alpha)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(colorStops = stops)),
    ) {
        content()
        // Smooth cosine falloff so scrolled content dissipates without banding.
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun HeroCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(258.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF08C461), Color(0xFF04A650)),
                    start = Offset.Zero,
                    end = Offset(1000f, 760f),
                ),
            ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = .10f), size.minDimension * .42f,
                Offset(size.width * .93f, size.height * .04f))
            drawCircle(Color.White.copy(alpha = .07f), size.minDimension * .27f,
                Offset(size.width * .74f, size.height * .12f))
            drawCircle(Color(0xFFB9F5D2).copy(alpha = .25f), size.minDimension * .48f,
                Offset(size.width * .04f, size.height * .98f), style = Stroke(2.dp.toPx()))
            val barW = size.width * .76f
            val barH = 54.dp.toPx()
            val left = (size.width - barW) / 2f
            val top = size.height - 72.dp.toPx()
            drawRoundRect(Color.White.copy(alpha = .24f), Offset(left, top), Size(barW, barH),
                CornerRadius(barH / 2f))
            drawRoundRect(Color.White.copy(alpha = .78f), Offset(left, top), Size(barW, barH),
                CornerRadius(barH / 2f), style = Stroke(1.2.dp.toPx()))
            val slot = barW / 4f
            val inset = 5.dp.toPx()
            drawRoundRect(Color.White.copy(alpha = .42f), Offset(left + inset, top + inset),
                Size(slot - inset * 2f, barH - inset * 2f), CornerRadius((barH - inset * 2f) / 2f))
            for (i in 0 until 4) {
                val cx = left + slot * (i + .5f)
                drawCircle(
                    if (i == 0) Color.White else Color.White.copy(alpha = .58f),
                    radius = 4.2.dp.toPx(),
                    center = Offset(cx, top + barH * .34f),
                )
                drawRoundRect(
                    if (i == 0) Color.White else Color.White.copy(alpha = .50f),
                    Offset(cx - 7.dp.toPx(), top + barH * .63f),
                    Size(14.dp.toPx(), 3.dp.toPx()),
                    CornerRadius(2.dp.toPx()),
                )
            }
        }
        Column(Modifier.padding(24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = .18f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("v${BuildConfig.VERSION_NAME} · 微信专属", color = Color.White, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("WeChatDuo", color = Color.White, fontSize = 34.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
                }
                Spacer(Modifier.width(12.dp))
                Image(
                    painter = painterResource(R.drawable.wechatduo_logo),
                    contentDescription = "WeChatDuo Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(68.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text("让微信底栏，像玻璃一样呼吸", color = Color.White.copy(alpha = .94f),
                fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Text("跟手滑块 · 微磨砂折射 · 聊天顶栏渐变", color = Color.White.copy(alpha = .78f),
                fontSize = 13.sp)
        }
    }
}

@Composable
private fun StatusCard() {
    val colors = MiuixTheme.colorScheme
    val framework = DuoFrameworkState.framework
    val scope = DuoFrameworkState.scope
    val connected = DuoFrameworkState.connected
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (connected) colors.primary.copy(alpha = .14f)
                        else Color(0xFFF0A23B).copy(alpha = .16f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(if (connected) colors.primary else Color(0xFFF0A23B)),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(framework, color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (scope.isNotEmpty()) scope else "在 LSPosed 中启用并勾选微信",
                    color = colors.onSurfaceVariantSummary,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun GuideCard() {
    val colors = MiuixTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            GuideRow("首页悬浮底栏", "微信 → 我 → 设置 → 界面与显示", "在「支持横屏模式」下方开启。")
            SoftDividerInset()
            GuideRow("聊天悬浮输入栏", "微信 → 我 → 设置 → 聊天", "在「可按住 转文字」下方开启，同时启用顶栏磨砂与渐变过渡。")
            SoftDividerInset()
            GuideRow("主题色", "微信 → 底栏图标和文字颜色", "WeChatDuo 默认使用微信绿，可在微信的底栏图标和文字颜色里换色。")
        }
    }
}

@Composable
private fun GuideRow(title: String, path: String, note: String) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(title, color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(path, color = colors.onSurface, fontSize = 14.sp)
        Spacer(Modifier.height(2.dp))
        Text(note, color = colors.onSurfaceVariantSummary, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun SoftDividerInset() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp)
            .height(1.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

@Composable
private fun ActionCard() {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
        Button(
            onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            cornerRadius = 18.dp,
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text("进入详细设置与适配诊断", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
