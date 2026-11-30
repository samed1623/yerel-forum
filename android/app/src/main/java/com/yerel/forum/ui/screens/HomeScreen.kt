package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yerel.forum.data.Category
import com.yerel.forum.data.ThreadSummary
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.theme.LeafShape
import com.yerel.forum.ui.theme.LeafShapeFlip
import com.yerel.forum.ui.theme.Pill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: ForumViewModel) {
    val s = vm.home
    val address = if (vm.isDemo) "demo modu · sahte veri" else vm.settings.value?.address.orEmpty()

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { vm.go(Screen.NewThread) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Konu aç", fontWeight = FontWeight.ExtraBold) },
                shape = LeafShapeFlip,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = s.loading && s.threads.isNotEmpty(),
            onRefresh = vm::refreshHome,
            modifier = Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { Header(name = s.info?.name ?: "forum", address = address, online = s.info != null && s.error == null, onSettings = { vm.go(Screen.Settings) }) }

                item { UpdateBanner(vm) }

                if (vm.isDemo) item { DemoBanner { vm.go(Screen.Settings) } }

                if (s.categories.isNotEmpty()) item {
                    CategoryStrip(s.categories, s.selectedCategory, vm::selectCategory)
                }

                when {
                    s.error != null && s.threads.isEmpty() -> item { ErrorBox(s.error, vm::refreshHome) }
                    s.loading && s.threads.isEmpty() -> item {
                        Text("yükleniyor…", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                    }
                    s.threads.isEmpty() -> item {
                        Text("Burada henüz konu yok. İlk sen aç! ✍️", style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                    }
                }

                items(s.threads, key = { it.id }) { t ->
                    ThreadCard(t, s.categories.find { it.id == t.categoryId }) { vm.go(Screen.Thread(t.id)) }
                }
            }
        }
    }
}

@Composable
private fun Header(name: String, address: String, online: Boolean, onSettings: () -> Unit) {
    Column(Modifier.statusBarsPadding().padding(top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Bağlantı durumu hapı
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(Pill)
                    .border(1.dp, MaterialTheme.colorScheme.outline, Pill)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape)
                    .background(if (online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary))
                Spacer(Modifier.width(8.dp))
                Text(address.ifBlank { "sunucu yok" }, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            FilledTonalIconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Ayarlar") }
        }
        Spacer(Modifier.height(20.dp))
        // Dev, sıkışık başlık + asit noktası
        Row(verticalAlignment = Alignment.Bottom) {
            Text(name.lowercase(), style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(".", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun DemoBanner(onConnect: () -> Unit) {
    Surface(
        onClick = onConnect,
        shape = LeafShapeFlip,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🧪", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Demo modundasın", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text("Veriler sahte ve sadece bu cihazda. Sunucu bağlamak için dokun →",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

@Composable
private fun CategoryStrip(cats: List<Category>, selected: Int?, onSelect: (Int?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
        item { Chip("✳ tümü", selected == null, MaterialTheme.colorScheme.primary) { onSelect(null) } }
        items(cats, key = { it.id }) { c ->
            Chip("${c.emoji} ${c.name.lowercase()}", selected == c.id, Color(c.color)) { onSelect(c.id) }
        }
    }
}

@Composable
private fun Chip(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    val bg = if (active) color else Color.Transparent
    val fg = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        modifier = Modifier
            .clip(Pill)
            .background(bg)
            .border(1.5.dp, if (active) color else MaterialTheme.colorScheme.outline, Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun ThreadCard(t: ThreadSummary, cat: Category?, onClick: () -> Unit) {
    val accent = cat?.let { Color(it.color) } ?: MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = LeafShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            // Kategori rengiyle ince dikey şerit
            Box(Modifier.width(6.dp).fillMaxHeight().background(accent))
            Column(Modifier.padding(start = 14.dp, end = 18.dp, top = 16.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryTag(cat)
                    Spacer(Modifier.weight(1f))
                    // Yanıt sayısı balonu
                    Text(
                        "${t.replyCount}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.clip(LeafShapeFlip)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(t.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (t.preview.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(t.preview, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                MetaRow("@${t.author}", "${timeAgo(t.lastActivity)} önce")
            }
        }
    }
}
