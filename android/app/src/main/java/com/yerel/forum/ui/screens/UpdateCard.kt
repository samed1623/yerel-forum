package com.yerel.forum.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
    if (u !is UpdateState.Available && u !is UpdateState.Downloading && u !is UpdateState.Ready) return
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
            Text("Yüklü sürüm: v${Updater.currentVersion}", style = MaterialTheme.typography.titleMedium)
            when (u) {
                UpdateState.Idle -> OutlinedButton(onClick = { vm.checkUpdate() }, shape = LeafShapeFlip) { Text("Güncellemeleri denetle") }
                UpdateState.Checking -> Text("denetleniyor…", style = MaterialTheme.typography.labelLarge)
                UpdateState.UpToDate -> {
                    Text("✓ En güncel sürümü kullanıyorsun", color = MaterialTheme.colorScheme.primary)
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
    when (u) {
        is UpdateState.Available -> {
            Text("🚀 Yeni sürüm: v${u.info.version}", style = MaterialTheme.typography.titleMedium)
            if (u.info.notes.isNotBlank()) Text(u.info.notes, style = MaterialTheme.typography.bodySmall, maxLines = 3)
            Button(onClick = vm::installUpdate, shape = LeafShapeFlip) { Text("Güncelle") }
        }
        is UpdateState.Downloading -> {
            Text("İndiriliyor… %${(u.progress * 100).toInt()}", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
        }
        is UpdateState.Ready -> {
            Text("v${u.info.version} indirildi", style = MaterialTheme.typography.titleMedium)
            Text("Kurulum izni istenirse izin verip geri dön ve tekrar 'Kur'a bas.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = vm::installUpdate, shape = LeafShapeFlip) { Text("Kur") }
        }
        else -> Unit
    }
}
