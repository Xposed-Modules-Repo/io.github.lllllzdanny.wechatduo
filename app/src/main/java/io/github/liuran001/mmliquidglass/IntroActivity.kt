package io.github.liuran001.mmliquidglass

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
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

/** Two-way settings store synced to WeChat via LSPosed RemotePreferences. */
object DuoSettingsStore {
    private const val LOCAL_PREFS = "appearance_local"
    private var loaded = false
    var floatingTabs by mutableStateOf(true)
    var floatingChat by mutableStateOf(true)
    var glassDiffusion by mutableStateOf(50)
    var popupDiffusion by mutableStateOf(50)
    var barOffsetDp by mutableStateOf(16)
    var tabColor by mutableStateOf(TabTint.ORIGINAL)
    var autoCheckUpdate by mutableStateOf(true)
    var updateSource by mutableStateOf(ReleaseCheck.SOURCE_GITHUB)
    var checkingUpdate by mutableStateOf(false)
    var availableTag by mutableStateOf<String?>(null)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE)
        floatingTabs = p.getBoolean(GlassConfig.FLOATING_TABS, true)
        floatingChat = p.getBoolean(GlassConfig.FLOATING_CHAT, true)
        glassDiffusion = p.getInt(GlassConfig.GLASS_DIFFUSION, 50).coerceIn(0, 100)
        popupDiffusion = p.getInt(GlassConfig.POPUP_DIFFUSION, 50).coerceIn(0, 100)
        barOffsetDp = p.getInt(GlassConfig.BAR_OFFSET_DP, 16).coerceIn(0, 48)
        tabColor = p.getInt(GlassConfig.TAB_COLOR, TabTint.ORIGINAL)
        autoCheckUpdate = ReleaseCheck.isAutoCheckEnabled(context)
        updateSource = ReleaseCheck.getUpdateSource(context)
        availableTag = ReleaseCheck.available(context)
    }

    fun updateAutoCheck(context: Context, enabled: Boolean) {
        autoCheckUpdate = enabled
        ReleaseCheck.setAutoCheckEnabled(context, enabled)
    }

    fun changeUpdateSource(context: Context, source: Int) {
        updateSource = source
        ReleaseCheck.setUpdateSource(context, source)
    }

    fun checkUpdate(activity: ComponentActivity, dark: Boolean, manual: Boolean) {
        checkingUpdate = true
        ReleaseCheck.check(activity, manual, !manual) { tag, url, notes, error, wasManual ->
            checkingUpdate = false
            availableTag = tag
            if (!activity.isFinishing && !activity.isDestroyed) {
                ReleaseCheck.showDialog(activity, dark, tag, url, notes, error, wasManual)
            }
        }
    }

    fun updateFloatingTabs(context: Context, value: Boolean) {
        floatingTabs = value
        persist(context)
    }

    fun updateFloatingChat(context: Context, value: Boolean) {
        floatingChat = value
        persist(context)
    }

    fun updateGlassDiffusion(context: Context, value: Int) {
        val stepped = (kotlin.math.round(value / 5f).toInt() * 5).coerceIn(0, 100)
        glassDiffusion = stepped
        persist(context)
    }

    fun updatePopupDiffusion(context: Context, value: Int) {
        val stepped = (kotlin.math.round(value / 5f).toInt() * 5).coerceIn(0, 100)
        popupDiffusion = stepped
        persist(context)
    }

    fun updateBarOffsetDp(context: Context, value: Int) {
        barOffsetDp = value.coerceIn(0, 48)
        persist(context)
    }

    fun updateTabColor(context: Context, color: Int) {
        tabColor = color
        persist(context)
    }

    private fun persist(context: Context) {
        val rev = System.currentTimeMillis()
        context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(GlassConfig.FLOATING_TABS, floatingTabs)
            .putBoolean(GlassConfig.FLOATING_CHAT, floatingChat)
            .putInt(GlassConfig.GLASS_DIFFUSION, glassDiffusion)
            .putInt(GlassConfig.POPUP_DIFFUSION, popupDiffusion)
            .putInt(GlassConfig.BAR_OFFSET_DP, barOffsetDp)
            .putInt(GlassConfig.TAB_COLOR, tabColor)
            .putLong(GlassConfig.REMOTE_REV, rev)
            .apply()
        val service = DuoFrameworkState.boundService ?: return
        runCatching {
            service.getRemotePreferences(GlassConfig.MODULE_PREFS).edit()
                .putBoolean(GlassConfig.FLOATING_TABS, floatingTabs)
                .putBoolean(GlassConfig.FLOATING_CHAT, floatingChat)
                .putInt(GlassConfig.GLASS_DIFFUSION, glassDiffusion)
                .putInt(GlassConfig.POPUP_DIFFUSION, popupDiffusion)
                .putInt(GlassConfig.BAR_OFFSET_DP, barOffsetDp)
                .putInt(GlassConfig.TAB_COLOR, tabColor)
                .putLong(GlassConfig.REMOTE_REV, rev)
                .apply()
        }
    }
}

class IntroActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LauncherIconController.apply(this)
        DuoSettingsStore.load(this)
        DuoFrameworkState.observe()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            val dark = isSystemInDarkTheme()
            LaunchedEffect(Unit) {
                if (DuoSettingsStore.autoCheckUpdate) {
                    DuoSettingsStore.checkUpdate(this@IntroActivity, dark, manual = false)
                }
            }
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
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                    ),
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
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal),
                )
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
            item { SectionTitle("液态玻璃设置") }
            item { SettingsCard() }
            item { SectionTitle("应用更新") }
            item { UpdateCard() }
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
            Text("液态玻璃微信 · 提前享受 DUO 体验", color = Color.White.copy(alpha = .78f),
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
private fun SettingsCard() {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(HostSettings.TABS, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text("开启首页底部悬浮液态玻璃导航栏", color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = DuoSettingsStore.floatingTabs,
                    onCheckedChange = { DuoSettingsStore.updateFloatingTabs(context, it) },
                )
            }
            SoftDividerInset()
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(HostSettings.CHAT, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text("开启聊天页悬浮输入框、顶部按钮与渐变磨砂", color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = DuoSettingsStore.floatingChat,
                    onCheckedChange = { DuoSettingsStore.updateFloatingChat(context, it) },
                )
            }
            SoftDividerInset()
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(HostSettings.DIFFUSION, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondary)
                            .clickable { DuoSettingsStore.updateGlassDiffusion(context, 50) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("${DuoSettingsStore.glassDiffusion}% · 默认50%", color = colors.primary, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Slider(
                    value = DuoSettingsStore.glassDiffusion / 100f,
                    onValueChange = { DuoSettingsStore.updateGlassDiffusion(context, kotlin.math.round(it * 100f).toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text("调节液态玻璃雾面扩散强度（0%–100%），作用于首页底栏、聊天页悬浮按钮与输入框。",
                    color = colors.onSurfaceVariantSummary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            SoftDividerInset()
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(HostSettings.POPUP_DIFFUSION, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondary)
                            .clickable { DuoSettingsStore.updatePopupDiffusion(context, 50) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("${DuoSettingsStore.popupDiffusion}% · 默认50%", color = colors.primary, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Slider(
                    value = DuoSettingsStore.popupDiffusion / 100f,
                    onValueChange = { DuoSettingsStore.updatePopupDiffusion(context, kotlin.math.round(it * 100f).toInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text("单独调节右上角「+」菜单、聊天长按菜单等弹窗的液态玻璃扩散强度（0%–100%）。",
                    color = colors.onSurfaceVariantSummary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            SoftDividerInset()
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        HostSettings.BAR_HEIGHT,
                        color = if (DuoSettingsStore.floatingTabs) colors.onSurface else colors.onSurface.copy(alpha = .4f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondary)
                            .clickable(enabled = DuoSettingsStore.floatingTabs) {
                                DuoSettingsStore.updateBarOffsetDp(context, 16)
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("${DuoSettingsStore.barOffsetDp} dp · 默认16dp", color = colors.primary, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Slider(
                    value = DuoSettingsStore.barOffsetDp / 48f,
                    onValueChange = { DuoSettingsStore.updateBarOffsetDp(context, kotlin.math.round(it * 48f).toInt()) },
                    enabled = DuoSettingsStore.floatingTabs,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text("调节首页悬浮底栏距离屏幕底部的高度（0–48 dp）。",
                    color = colors.onSurfaceVariantSummary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            SoftDividerInset()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = DuoSettingsStore.floatingTabs) {
                        openAppColorPicker(context, dark)
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        HostSettings.COLOR,
                        color = if (DuoSettingsStore.floatingTabs) colors.onSurface else colors.onSurface.copy(alpha = .4f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        TabTint.label(DuoSettingsStore.tabColor),
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                    )
                }
                if (DuoSettingsStore.tabColor != TabTint.ORIGINAL) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(DuoSettingsStore.tabColor))
                            .border(1.dp, colors.outline, CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("›", color = colors.onSurfaceVariantSummary, fontSize = 18.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "在微信「设置 → 界面与显示 / 聊天」或此处均可设置，修改后实时同步。",
                color = colors.onSurfaceVariantSummary,
                fontSize = 12.sp,
            )
        }
    }
}

private fun openAppColorPicker(context: Context, dark: Boolean) {
    val palette = intArrayOf(
        0xff000000.toInt(), 0xff566579.toInt(), 0xffffffff.toInt(), 0xff07c160.toInt(), 0xff009688.toInt(),
        0xff1677ff.toInt(), 0xff7653cf.toInt(), 0xffe34784.toInt(), 0xffe44d37.toInt(), 0xffef9622.toInt(),
    )
    val dialog = GlassDialog(context, dark, HostSettings.COLOR)
    val panel = dialog.panel
    var selected = if (DuoSettingsStore.tabColor == TabTint.ORIGINAL) TabTint.BLACK else DuoSettingsStore.tabColor
    val density = context.resources.displayMetrics.density
    fun dp(n: Int) = kotlin.math.round(n * density).toInt()

    val swatchFrames = ArrayList<android.widget.FrameLayout>()
    var rowLayout: android.widget.LinearLayout? = null
    for (i in palette.indices) {
        if (i % 5 == 0) {
            rowLayout = android.widget.LinearLayout(context).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            panel.addView(rowLayout, -1, -2)
        }
        val color = palette[i]
        val frame = android.widget.FrameLayout(context)
        val circle = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setSize(dp(32), dp(32))
            setColor(color)
            setStroke(dp(1), 0x38808080)
        }
        val dot = android.view.View(context).apply { background = circle }
        frame.addView(dot, android.widget.FrameLayout.LayoutParams(dp(32), dp(32), android.view.Gravity.CENTER))
        swatchFrames.add(frame)
        rowLayout?.addView(frame, android.widget.LinearLayout.LayoutParams(0, dp(48), 1f))
    }

    fun refreshSelection() {
        for (i in palette.indices) {
            val isSel = palette[i] == selected
            if (isSel) {
                val ring = dialog.round(android.graphics.Color.TRANSPARENT, 22).apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setSize(dp(41), dp(41))
                    setStroke(dp(2), dialog.accent)
                }
                swatchFrames[i].foregroundGravity = android.view.Gravity.CENTER
                swatchFrames[i].foreground = ring
            } else {
                swatchFrames[i].foreground = null
            }
        }
    }
    for (i in palette.indices) {
        swatchFrames[i].setOnClickListener {
            selected = palette[i]
            refreshSelection()
        }
    }
    refreshSelection()

    dialog.button("跟随应用", false) { DuoSettingsStore.updateTabColor(context, TabTint.ORIGINAL) }
    dialog.button("取消", false, null)
    dialog.button("确定", true) { DuoSettingsStore.updateTabColor(context, selected) }
    dialog.show()
}

@Composable
private fun UpdateCard() {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val checking = DuoSettingsStore.checkingUpdate
    val tag = DuoSettingsStore.availableTag
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("自动检查更新", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text("每次打开模块时自动检查 ${ReleaseCheck.sourceLabel(DuoSettingsStore.updateSource)} 新版本", color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = DuoSettingsStore.autoCheckUpdate,
                    onCheckedChange = { DuoSettingsStore.updateAutoCheck(context, it) },
                )
            }
            SoftDividerInset()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { openUpdateSourcePicker(context, dark) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("更新源", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (DuoSettingsStore.updateSource == ReleaseCheck.SOURCE_CDN)
                            "CDN 加速源（gh-proxy.com）· 国内高速下载"
                        else
                            "GitHub · 官方直连（默认）",
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                    )
                }
                Text(ReleaseCheck.sourceLabel(DuoSettingsStore.updateSource), color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(6.dp))
                Text("›", color = colors.onSurfaceVariantSummary, fontSize = 18.sp)
            }
            SoftDividerInset()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !checking && activity != null) {
                        if (activity != null) DuoSettingsStore.checkUpdate(activity, dark, manual = true)
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("检查更新", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        when {
                            checking -> "正在连接 ${ReleaseCheck.sourceLabel(DuoSettingsStore.updateSource)} 检查最新版本…"
                            tag != null -> "发现新版本 $tag · 点击查看并下载"
                            else -> "当前版本 v${BuildConfig.VERSION_NAME}"
                        },
                        color = if (tag != null) colors.primary else colors.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                    )
                }
                if (tag != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primary.copy(alpha = .14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text("NEW", color = colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text("›", color = colors.onSurfaceVariantSummary, fontSize = 18.sp)
            }
        }
    }
}

private fun openUpdateSourcePicker(context: Context, dark: Boolean) {
    val dialog = GlassDialog(context, dark, "选择更新源")
    val panel = dialog.panel
    val current = DuoSettingsStore.updateSource

    fun addOption(title: String, desc: String, source: Int) {
        val selected = current == source
        val row = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            background = dialog.round(if (selected) dialog.inset else android.graphics.Color.TRANSPARENT, 16)
            setPadding(dialog.dp(16), dialog.dp(12), dialog.dp(16), dialog.dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                DuoSettingsStore.changeUpdateSource(context, source)
                dialog.dismiss()
            }
        }
        val t = dialog.label(if (selected) "$title  ✓" else title, 15, if (selected) dialog.accent else dialog.ink).apply {
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        }
        val d = dialog.label(desc, 12, dialog.muted)
        row.addView(t)
        row.addView(d, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dialog.dp(3) })
        panel.addView(row, android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dialog.dp(8) })
    }

    addOption("GitHub（默认）", "直接从 GitHub Releases 检查并下载安装包", ReleaseCheck.SOURCE_GITHUB)
    addOption("CDN 加速源", "通过 gh-proxy.com 代理加速检查与 APK 下载", ReleaseCheck.SOURCE_CDN)
    dialog.button("取消", false, null)
    dialog.show()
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
