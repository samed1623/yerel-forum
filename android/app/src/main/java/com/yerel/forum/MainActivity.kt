package com.yerel.forum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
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
import com.yerel.forum.ui.screens.HomeScreen
import com.yerel.forum.ui.screens.NewThreadScreen
import com.yerel.forum.ui.screens.SettingsScreen
import com.yerel.forum.ui.screens.ThreadScreen
import com.yerel.forum.ui.theme.ForumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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

            ForumTheme(dynamicColor = settings?.dynamicColor == true) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (settings == null) return@Surface // ayarlar okunuyor (birkaç ms)

                    BackHandler(enabled = vm.canGoBack) { vm.back() }

                    AnimatedContent(
                        targetState = vm.screen,
                        transitionSpec = { (slideInHorizontally { it / 6 } + fadeIn()) togetherWith fadeOut() },
                        label = "ekran",
                    ) { screen ->
                        when (screen) {
                            Screen.Home -> HomeScreen(vm)
                            is Screen.Thread -> ThreadScreen(vm, screen.id)
                            Screen.NewThread -> NewThreadScreen(vm)
                            Screen.Settings -> SettingsScreen(vm)
                        }
                    }
                }
            }
        }
    }
}
