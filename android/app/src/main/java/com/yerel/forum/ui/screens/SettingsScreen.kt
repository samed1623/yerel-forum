package com.yerel.forum.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yerel.forum.data.AppSettings
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.TestResult
import com.yerel.forum.ui.theme.LeafShape
import com.yerel.forum.ui.theme.LeafShapeFlip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: ForumViewModel) {
    val saved = vm.settings.value ?: AppSettings()
    var address by rememberSaveable { mutableStateOf(saved.address) }
    var https by rememberSaveable { mutableStateOf(saved.https) }
    var nick by rememberSaveable { mutableStateOf(saved.nickname) }
    val draft = AppSettings(address, https, nick, saved.dynamicColor)

    LaunchedEffect(Unit) { vm.clearTest() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ayarlar", style = MaterialTheme.typography.labelLarge) },
                navigationIcon = {
                    if (vm.canGoBack) IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(if (saved.isConfigured) "Sunucu" else "Hadi bağlanalım", style = MaterialTheme.typography.headlineLarge)
            Text(
                if (saved.isConfigured) "Bağlı: ${saved.baseUrl}" else "Şu an demo modundasın (sahte veriler). Adres girince gerçek foruma geçersin.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ---- Domain / adres ----
            Section("SUNUCU ADRESİ") {
                OutlinedTextField(
                    value = address, onValueChange = { address = it.trim() },
                    label = { Text("Domain veya IP") },
                    placeholder = { Text("192.168.1.20:3000") },
                    singleLine = true, shape = LeafShape,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Örnekler: 192.168.1.20:3000 · forum.benimsite.com · http://10.0.2.2:3000 (emülatör)",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ToggleRow("HTTPS kullan", "İnternetteki, sertifikalı domainler için aç", https) { https = it }
                if (draft.baseUrl.isNotBlank()) {
                    Text("→ ${draft.baseUrl}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }

            // ---- Profil ----
            Section("PROFİL") {
                OutlinedTextField(
                    value = nick, onValueChange = { nick = it.take(32) },
                    label = { Text("Takma ad") }, placeholder = { Text("Anonim") },
                    singleLine = true, shape = LeafShape, modifier = Modifier.fillMaxWidth(),
                )
            }

            // ---- Görünüm ----
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Section("GÖRÜNÜM") {
                    ToggleRow("Material You renkleri", "Kapalıyken uygulamanın kendi 'gece asidi' teması", saved.dynamicColor) {
                        vm.saveQuiet(saved.copy(dynamicColor = it))
                    }
                }
            }

            Button(
                onClick = { vm.saveAndTest(draft) },
                enabled = address.isNotBlank() && vm.test != TestResult.Running,
                shape = LeafShapeFlip,
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) {
                Text(if (vm.test == TestResult.Running) "deneniyor…" else "Kaydet ve bağlan",
                    fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
            }

            if (saved.isConfigured) {
                OutlinedButton(onClick = vm::useDemo, shape = LeafShape, modifier = Modifier.fillMaxWidth()) {
                    Text("Sunucuyu kaldır, demo moduna dön")
                }
            }

            when (val t = vm.test) {
                is TestResult.Ok -> ResultCard(true, "✓ ${t.info.name}", "${t.info.threadCount} konu · ${t.url}") {
                    OutlinedButton(onClick = { if (vm.canGoBack) vm.back() else vm.resetTo(Screen.Home) }) { Text("Foruma git →") }
                }
                is TestResult.Fail -> ResultCard(false, "Bağlanamadı", "${t.message}\n${t.url}")
                else -> Unit
            }

            UpdateSection(vm)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(shape = LeafShape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.padding(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ResultCard(ok: Boolean, title: String, detail: String, action: (@Composable () -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = LeafShapeFlip,
        color = if (ok) cs.primaryContainer else cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = if (ok) cs.primary else cs.tertiary)
            Text(detail, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            action?.invoke()
        }
    }
}
