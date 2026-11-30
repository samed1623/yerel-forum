package com.yerel.forum

import android.os.Bundle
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                theme = settings?.theme ?: com.yerel.forum.data.AppTheme.MYBB,
                dynamicColor = settings?.dynamicColor == true,
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (settings == null) return@Surface // ayarlar okunuyor (birkaç ms)

                    BackHandler(enabled = vm.canGoBack) { vm.back() }

                    // Kısa bilgi mesajları (silindi, kilitlendi…)
                    val snack = remember { SnackbarHostState() }
                    LaunchedEffect(vm.notice) {
                        vm.notice?.let { snack.showSnackbar(it); vm.clearNotice() }
                    }

                    Box(Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = vm.screen,
                        transitionSpec = { (slideInHorizontally { it / 6 } + fadeIn()) togetherWith fadeOut() },
                        label = "ekran",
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
                            is Screen.PmCompose -> PmComposeScreen(vm, screen.to, screen.subject, screen.body)
                            Screen.UserCP -> UserCPScreen(vm)
                            Screen.Settings -> SettingsScreen(vm)
                        }
                    }
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
                    }
                }
            }
        }
    }
}
