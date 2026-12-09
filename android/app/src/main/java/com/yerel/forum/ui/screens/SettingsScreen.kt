package com.yerel.forum.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.material3.Icon

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.AppSettings
import com.yerel.forum.data.AppTheme
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.TestResult

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun SettingsScreen(vm: ForumViewModel) {
    val saved = vm.settings.value ?: AppSettings()
    var address by rememberSaveable { mutableStateOf(saved.address) }
    var https by rememberSaveable { mutableStateOf(saved.https) }
    val preview = AppSettings(address = address, https = https).baseUrl

    LaunchedEffect(Unit) { vm.clearTest() }

    Column(Modifier.fillMaxSize()) {
        BoardHeader(vm)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(12.dp).padding(top = LocalTopOverlay.current, bottom = LocalNavOverlay.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- Sunucu (gelişmiş: sürüm satırına 7 kez dokun) ----
            if (vm.devMode) TableBox("Sunucu", subtitle = if (saved.isConfigured) "Bağlı: ${saved.baseUrl}" else "Şu an demo modundasın (sahte veriler)") {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = address, onValueChange = { address = it.trim() },
                        label = { Text("Domain, IP veya MyBB köprüsü") },
                        placeholder = { Text("forumfena.com") },
                        singleLine = true, shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "• Kendi sunucun: 192.168.1.20:3000\n• MyBB sitesi: sadece alan adını yaz (forumfena.com), köprü kendiliğinden bulunur\n• Emülatör: 10.0.2.2:3000",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToggleRow("HTTPS kullan", "Sertifikalı gerçek domainler için aç", https) { https = it }
                    if (preview.isNotBlank()) Text("→ $preview", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Button(
                        onClick = { vm.saveAndTest(address, https) },
                        enabled = address.isNotBlank() && vm.test != TestResult.Running,
                        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (vm.test == TestResult.Running) "Deneniyor…" else "Kaydet ve Bağlan") }

                    when (val t = vm.test) {
                        is TestResult.Ok -> {
                            IcText(Ic.Check, "${t.info.name}" + if (t.info.software == "mybb") " (MyBB)" else "",
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            OutlinedButton(onClick = { vm.resetTo(Screen.Index) }) { Text("Foruma git →") }
                        }
                        is TestResult.Fail -> Text("Bağlanamadı: ${t.message}", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                        else -> Unit
                    }
                    if (saved.isConfigured) OutlinedButton(
                        onClick = { address = ""; vm.useDemo() },
                        shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sunucuyu kaldır, demo moduna dön") }
                }
            }

            // ---- Hesap ----
            TableBox("Hesap") {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val me = vm.me
                    if (me == null) {
                        Text("Giriş yapmadın.", fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.go(Screen.Login()) }) { Text("Giriş Yap") }
                            OutlinedButton(onClick = { vm.go(Screen.Login(register = true)) }) { Text("Kayıt Ol") }
                        }
                    } else {
                        Text("${me.second} olarak giriş yapıldı.", fontSize = 13.sp)
                        OutlinedButton(onClick = vm::logout) { Text("Çıkış Yap") }
                    }
                }
            }

            // ---- Görünüm (sitedeki ForumFena M3 Zero tema seçenekleri) ----
            TableBox("Görünüm") {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleRow("Balon stili", "iOS × Android 17: yüzen cam alt çubuk, baloncuk kartlar ve mesajlar", saved.bubble) { vm.setBubble(it) }
                    ToggleRow("Site renkleri", "forumfena.com ForumFena M3 Zero temasının gerçek renkleri ve ışıkları", saved.sitePalette) { vm.setSitePalette(it) }
                    ToggleRow("Titreşim", "Dokunuşlarda ve uzun basınca hafif titreşim", saved.haptics) { vm.setHaptics(it) }
                    if (saved.bubble) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val scope = androidx.compose.runtime.rememberCoroutineScope()
                        val pick = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
                            if (uri != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                // Seçilen görseli uygulamanın içine kopyala (galeri izni gerekmez, sonra da açılır)
                                val ok = runCatching {
                                    ctx.contentResolver.openInputStream(uri)!!.use { inp ->
                                        com.yerel.forum.ui.backgroundFile(ctx).outputStream().use { inp.copyTo(it) }
                                    }
                                }.isSuccess
                                if (ok) vm.setBackground("image", bump = true)
                            }
                        }
                        Text("Cam arka planı", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("lights" to "Süzülen ışıklar", "still" to "Sabit ışıklar", "site" to "Site görseli", "plain" to "Düz renk").forEach { (k, l) ->
                                androidx.compose.material3.FilterChip(selected = saved.background == k, onClick = { vm.setBackground(k) }, label = { Text(l) },
                                    leadingIcon = if (saved.background == k) ({ Icon(Ic.Check, null, Modifier.size(18.dp)) }) else null)
                            }
                            androidx.compose.material3.FilterChip(selected = saved.background == "image",
                                onClick = { pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                label = { Text(if (saved.background == "image") "Görsel (değiştir)" else "Galeriden görsel") },
                                leadingIcon = { Icon(Ic.Image, null, Modifier.size(18.dp)) })
                        }
                    }
                    ToggleRow("Koyu tema", "Sitedeki gibi koyu zemin", saved.dark) { vm.setFena(saved.accent, it) }
                    Text("Vurgu rengi", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    com.yerel.forum.data.Accent.entries.forEach { ac ->
                        Row(Modifier.fillMaxWidth().clickable { vm.setFena(ac, saved.dark) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(ac.argb)))
                            Spacer(Modifier.width(10.dp))
                            Text(ac.label, fontSize = 15.sp, modifier = Modifier.weight(1f),
                                fontWeight = if (ac == saved.accent) FontWeight.Bold else FontWeight.Normal)
                            if (ac == saved.accent) IcText(Ic.Check, "", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // ---- Bildirimler ----
            TableBox("Bildirimler") {
                Column(Modifier.padding(12.dp)) {
                    ToggleRow("Telefona bildirim gönder", "Takip ettiğin konulara yanıt, alıntı, özel mesaj ve itibar (≈15 dk'da bir kontrol)",
                        saved.pushEnabled) { vm.setPush(it) }
                    if (vm.isDemo) Text("Demo modunda telefon bildirimi çalışmaz; uygulama içi Bildirimler çalışır.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            UpdateSection(vm)
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
