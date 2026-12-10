package com.yerel.forum

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.yerel.forum.data.NoticeWorker
import com.yerel.forum.ui.screens.NoticesScreen
import com.yerel.forum.ui.screens.SubscriptionsScreen
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.screens.CrashScreen
import com.yerel.forum.ui.screens.ForumScreen
import com.yerel.forum.ui.screens.IndexScreen
import com.yerel.forum.ui.screens.LoginScreen
import com.yerel.forum.ui.screens.ProfileScreen
import com.yerel.forum.ui.screens.SearchScreen
import com.yerel.forum.ui.screens.EditPostScreen
import com.yerel.forum.ui.screens.MembersScreen
import com.yerel.forum.ui.screens.PmComposeScreen
import com.yerel.forum.ui.screens.PmListScreen
import com.yerel.forum.ui.screens.PmReadScreen
import com.yerel.forum.ui.screens.UserCPScreen
import com.yerel.forum.ui.screens.NewThreadScreen
import com.yerel.forum.ui.screens.SettingsScreen
import com.yerel.forum.ui.screens.ThreadScreen
import com.yerel.forum.ui.theme.ForumTheme

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
class MainActivity : ComponentActivity() {
    /** Telefon bildirimine dokunulunca açılacak konu / özel mesaj (tid, pmid) */
    private val pendingOpen = mutableStateOf<Pair<Int, Int>?>(null)
    private val demoRequested = mutableStateOf(false)

    private fun readIntent(i: Intent?) {
        val tid = i?.getIntExtra(NoticeWorker.EXTRA_TID, 0) ?: 0
        val pmid = i?.getIntExtra(NoticeWorker.EXTRA_PMID, 0) ?: 0
        if (tid > 0 || pmid > 0) pendingOpen.value = tid to pmid
        // Otomatik testler için: gerçek foruma yazmasın diye demo moduna geç (adb ... --ez demo true)
        if (i?.getBooleanExtra("demo", false) == true) demoRequested.value = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readIntent(intent)
        // Üst şerit her iki temada da koyu → durum çubuğu simgeleri açık renk
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val crashFile = ForumApp.crashFile(application)
        val lastCrash = runCatching { crashFile.takeIf { it.exists() }?.readText() }.getOrNull()

        setContent {
            var crash by remember { mutableStateOf(lastCrash) }
            if (crash != null) {
                ForumTheme {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        CrashScreen(crash!!) { crashFile.delete(); crash = null }
                    }
                }
                return@setContent
            }
            val vm: ForumViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            ForumTheme(
                accent = settings?.accent ?: com.yerel.forum.data.Accent.COBALT,
                dark = settings?.dark ?: true,
                bubble = settings?.bubble ?: true,
                site = settings?.sitePalette ?: true,
            ) {
                val darkUi = settings?.dark ?: true
                val view = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.SideEffect {
                    androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !darkUi; isAppearanceLightNavigationBars = !darkUi
                    }
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (settings == null) return@Surface // ayarlar okunuyor (birkaç ms)
                    com.yerel.forum.ui.screens.DateStyle.relative = settings?.relativeDates == true
                    // resim yükleyici ve bağlantı yönlendirici için forumun adresi + oturum
                    com.yerel.forum.data.SiteSession.update(settings!!.baseUrl, settings!!.session?.first)

                    // Android'in tahmini geri hareketi: kenardan kaydırırken sayfa küçülür, köşeleri yuvarlanır
                    var backProg by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                    var backFromLeft by remember { mutableStateOf(true) }
                    androidx.activity.compose.PredictiveBackHandler(enabled = vm.canGoBack) { events ->
                        try {
                            events.collect { e -> backProg = e.progress; backFromLeft = e.swipeEdge == androidx.activity.BackEventCompat.EDGE_LEFT }
                            vm.back()
                        } finally { backProg = 0f }
                    }

                    if (demoRequested.value) LaunchedEffect(Unit) { vm.useDemo(); demoRequested.value = false }

                    // Bildirime dokunulduysa ilgili yere git
                    val open = pendingOpen.value
                    LaunchedEffect(open) {
                        if (open != null) { vm.openFromSystem(open.first, open.second); pendingOpen.value = null }
                    }

                    // Giriş yapılmış gerçek sunucuda: arka plan bildirim kontrolü + Android 13 izni
                    val ctx = LocalContext.current
                    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                    val s = settings!!
                    LaunchedEffect(s.session, s.pushEnabled, s.baseUrl) {
                        if (s.session != null && s.isConfigured && s.pushEnabled) {
                            NoticeWorker.ensureChannel(ctx)
                            NoticeWorker.schedule(ctx)
                            if (Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            NoticeWorker.cancel(ctx)
                        }
                    }

                    // Kısa bilgi mesajları (silindi, kilitlendi…)
                    val snack = remember { SnackbarHostState() }
                    LaunchedEffect(vm.notice) {
                        vm.notice?.let { snack.showSnackbar(it); vm.clearNotice() }
                    }

                    // Alt gezinme çubuğu (forumfena.com mobil teması gibi); klavye açıkken ve yazma ekranlarında gizli
                    val ime = WindowInsets.isImeVisible
                    val sc = vm.screen
                    val showNav = !ime && sc !is Screen.NewThread && sc !is Screen.PmCompose && sc !is Screen.EditPost && sc !is Screen.Login
                    val bubble = s.bubble
                    val backdrop = com.yerel.forum.ui.rememberBackdrop()
                    val chrome = remember { com.yerel.forum.ui.screens.Chrome() }
                    LaunchedEffect(vm.screen) { chrome.reset() }
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val scrollLink = remember(density) { chrome.connection(with(density) { com.yerel.forum.ui.screens.LargeTitleHeight.toPx() }) }
                    val topOverlay = if (bubble) com.yerel.forum.ui.screens.topOverlayHeight() else 0.dp
                    val scrimBlur by androidx.compose.animation.core.animateDpAsState(if (bubble && chrome.scrims > 0) 18.dp else 0.dp, label = "bulanık")
                    // Balon stilinde alt çubuk içeriğin ÜSTÜNDE yüzer; içerik altından kayar ve camda bulanık görünür
                    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val overlay = if (bubble && showNav) 92.dp + navInset else 0.dp
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.yerel.forum.ui.LocalBackdrop provides (if (bubble) backdrop else null),
                        com.yerel.forum.ui.screens.LocalNavOverlay provides overlay,
                        com.yerel.forum.ui.screens.LocalTopOverlay provides topOverlay,
                        com.yerel.forum.ui.screens.LocalChrome provides (if (bubble) chrome else null),
                        com.yerel.forum.ui.LocalHaptics provides s.haptics,
                        // forumun kendi bağlantıları uygulamada açılsın, diğerleri tarayıcıda
                        androidx.compose.ui.platform.LocalUriHandler provides com.yerel.forum.ui.ForumLinkHandler(vm,
                            androidx.compose.ui.platform.LocalUriHandler.current),
                    ) {
                    vm.imageViewer?.let { com.yerel.forum.ui.screens.Lightbox(it) { vm.closeImage() } }
                    Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth().then(
                        if (showNav) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
                        .then(if (bubble) Modifier.nestedScroll(scrollLink) else Modifier)
                        .then(if (scrimBlur > 0.dp) Modifier.blur(scrimBlur) else Modifier)
                        .then(if (bubble) com.yerel.forum.ui.backdropSourceModifier(backdrop) else Modifier)) {
                    if (bubble) com.yerel.forum.ui.GlassBackdrop(s.background, s.backgroundVer)
                    AnimatedContent(
                        targetState = vm.screen,
                        transitionSpec = {
                            // Material "fade through": eski sayfa önce hızla söner, yeni sayfa ardından hafifçe
                            // büyüyerek belirir; iki sayfa üst üste binmez, sert sıçrama olmaz
                            val outT = androidx.compose.animation.core.tween<Float>(110, easing = androidx.compose.animation.core.FastOutLinearInEasing)
                            val inT = androidx.compose.animation.core.tween<Float>(300, delayMillis = 90, easing = androidx.compose.animation.core.LinearOutSlowInEasing)
                            when {
                                !bubble -> (slideInHorizontally { it / 6 } + fadeIn()) togetherWith fadeOut()
                                vm.navBack -> (fadeIn(inT) + androidx.compose.animation.scaleIn(inT, initialScale = 1.025f)) togetherWith
                                    (fadeOut(outT) + androidx.compose.animation.scaleOut(outT, targetScale = 0.98f))
                                else -> (fadeIn(inT) + androidx.compose.animation.scaleIn(inT, initialScale = 0.965f)) togetherWith fadeOut(outT)
                            }.using(androidx.compose.animation.SizeTransform(clip = false))
                        },
                        label = "ekran",
                        modifier = Modifier.graphicsLayer {
                            val p = backProg
                            if (p > 0f) {
                                scaleX = 1f - 0.1f * p; scaleY = 1f - 0.1f * p
                                translationX = (if (backFromLeft) 1f else -1f) * 24.dp.toPx() * p
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp * p); clip = true
                            }
                        },
                    ) { screen ->
                        when (screen) {
                            Screen.Index -> IndexScreen(vm)
                            is Screen.Forum -> ForumScreen(vm, screen.fid)
                            is Screen.Thread -> ThreadScreen(vm, screen.tid)
                            is Screen.NewThread -> NewThreadScreen(vm, screen.fid)
                            is Screen.Login -> LoginScreen(vm, screen.register)
                            is Screen.Profile -> ProfileScreen(vm, screen.uid)
                            Screen.Search -> SearchScreen(vm)
                            is Screen.EditPost -> EditPostScreen(vm)
                            Screen.Members -> MembersScreen(vm)
                            is Screen.PmList -> PmListScreen(vm, screen.folder)
                            is Screen.PmRead -> PmReadScreen(vm, screen.pmid)
                            is Screen.PmCompose -> PmComposeScreen(vm, screen.to, screen.subject, screen.body, screen.draftId, screen.receipt)
                            Screen.ModCP -> com.yerel.forum.ui.screens.ModCPScreen(vm)
                            Screen.Admin -> com.yerel.forum.ui.screens.AdminScreen(vm)
                            Screen.Portal -> com.yerel.forum.ui.screens.PortalScreen(vm)
                            is Screen.Calendar -> com.yerel.forum.ui.screens.CalendarScreen(vm)
                            is Screen.Event -> com.yerel.forum.ui.screens.EventScreen(vm, screen.eid)
                            Screen.Team -> com.yerel.forum.ui.screens.TeamScreen(vm)
                            Screen.Leaderboard -> com.yerel.forum.ui.screens.LeaderboardScreen(vm)
                            Screen.Online -> com.yerel.forum.ui.screens.OnlineScreen(vm)
                            is Screen.Announcement -> com.yerel.forum.ui.screens.AnnouncementScreen(vm, screen.aid)
                            Screen.UserCP -> UserCPScreen(vm)
                            Screen.Notices -> NoticesScreen(vm)
                            Screen.Subscriptions -> SubscriptionsScreen(vm)
                            Screen.Bookmarks -> com.yerel.forum.ui.screens.BookmarksScreen(vm)
                            is Screen.Rules -> com.yerel.forum.ui.screens.RulesScreen(vm, screen.focus)
                            is Screen.UserContent -> com.yerel.forum.ui.screens.UserContentScreen(vm, screen.uid, screen.kind, screen.name)
                            Screen.LostPassword -> com.yerel.forum.ui.screens.LostPasswordScreen(vm)
                            is Screen.Latest -> com.yerel.forum.ui.screens.LatestScreen(vm, screen.mode)
                            Screen.Drafts -> com.yerel.forum.ui.screens.DraftsScreen(vm)
                            Screen.Settings -> SettingsScreen(vm)
                        }
                    }
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = overlay))
                    }
                    if (showNav && !bubble) com.yerel.forum.ui.screens.BottomNav(vm)
                    }
                    if (bubble) Box(Modifier.align(Alignment.TopCenter)) { com.yerel.forum.ui.screens.GlassTopBar(vm, chrome) }
                    if (showNav && bubble) Box(Modifier.align(Alignment.BottomCenter)) { com.yerel.forum.ui.screens.BottomNav(vm) }
                    }
                    }
                }
            }
        }
    }
}
