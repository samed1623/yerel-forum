package com.yerel.forum.ui.screens

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yerel.forum.data.Updater
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.UpdateState
import com.yerel.forum.ui.theme.LeafShape
import com.yerel.forum.ui.theme.LeafShapeFlip

/** Ana sayfada: sadece yeni sürüm varken görünen şerit */
@Composable
fun UpdateBanner(vm: ForumViewModel) {
    val u = vm.update
    if (u !is UpdateState.Available && u !is UpdateState.Downloading && u !is UpdateState.NeedPermission && u !is UpdateState.Ready) return
    Surface(shape = LeafShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            UpdateBody(vm, u)
        }
    }
}

/** Ayarlarda: her zaman görünen güncelleme bölümü */
@Composable
fun UpdateSection(vm: ForumViewModel) {
    val u = vm.update
    Surface(shape = LeafShape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("GÜNCELLEME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Yüklü sürüm: v${Updater.currentVersion}", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.clickable { vm.tapVersion() })
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val official = androidx.compose.runtime.remember { Updater.isOfficialBuild(ctx) }
            when (official) {
                true -> IcText(Ic.Check, "Resmi imzalı sürüm — güncellemeler uygulamayı silmeden kurulur.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
                false -> IcText(Ic.Warning, "Bu kurulum farklı bir imzayla yapılmış (eski ya da ara derleme). Güncellemeler bunun üstüne kurulamaz: " +
                    "uygulamayı BİR KEZ sil, en son sürümü kur. Ondan sonra bir daha silmen gerekmez.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
                null -> Unit
            }
            when (u) {
                UpdateState.Idle -> OutlinedButton(onClick = { vm.checkUpdate() }, shape = LeafShapeFlip) { Text("Güncellemeleri denetle") }
                UpdateState.Checking -> Text("denetleniyor…", style = MaterialTheme.typography.labelLarge)
                UpdateState.UpToDate -> {
                    IcText(Ic.Check, "En güncel sürümü kullanıyorsun", color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(onClick = { vm.checkUpdate() }, shape = LeafShapeFlip) { Text("Tekrar denetle") }
                }
                is UpdateState.Error -> {
                    Text(u.message, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { vm.checkUpdate() }, shape = LeafShapeFlip) { Text("Tekrar dene") }
                }
                else -> UpdateBody(vm, u)
            }
        }
    }
}

@Composable
private fun UpdateBody(vm: ForumViewModel, u: UpdateState) {
    // İzin ekranından geri dönülünce kurulum kendiliğinden devam etsin
    androidx.lifecycle.compose.LifecycleResumeEffect(u) {
        if (u is UpdateState.NeedPermission) vm.continueInstall()
        onPauseOrDispose { }
    }
    when (u) {
        is UpdateState.Available -> {
            IcText(Ic.Rocket, "Yeni sürüm: v${u.info.version}", style = MaterialTheme.typography.titleMedium)
            if (u.info.notes.isNotBlank()) Text(u.info.notes, style = MaterialTheme.typography.bodySmall, maxLines = 3)
            Text("Uygulama içinde indirilir ve kurulum ekranı açılır. Uygulamayı silmene gerek yok.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = vm::installUpdate, shape = LeafShapeFlip) { Text("Güncelle") }
        }
        is UpdateState.Downloading -> {
            IcText(Ic.Download, "v${u.info.version} indiriliyor… %${(u.progress * 100).toInt()}", style = MaterialTheme.typography.titleMedium)
            androidx.compose.material3.LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
        }
        is UpdateState.NeedPermission -> {
            Text("Bir kerelik izin gerekiyor", style = MaterialTheme.typography.titleMedium)
            Text("Açılan ekranda \"Bu kaynaktan izin ver\" seçeneğini aç ve geri dön; kurulum kendiliğinden başlar.",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = vm::installUpdate, shape = LeafShapeFlip) { Text("İzin ekranını aç") }
            OutlinedButton(onClick = vm::continueInstall, shape = LeafShapeFlip) { Text("İzni verdim, kur") }
        }
        is UpdateState.Ready -> {
            IcText(Ic.Check, "v${u.info.version} indirildi", style = MaterialTheme.typography.titleMedium)
            Text("Açılan ekranda \"Güncelle\"ye bas. Ekran açılmadıysa aşağıdaki düğmeye dokun.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = vm::continueInstall, shape = LeafShapeFlip) { Text("Kurulumu aç") }
        }
        else -> Unit
    }
}
