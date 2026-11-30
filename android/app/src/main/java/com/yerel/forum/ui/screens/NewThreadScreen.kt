package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.theme.LeafShape
import com.yerel.forum.ui.theme.LeafShapeFlip
import com.yerel.forum.ui.theme.Pill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewThreadScreen(vm: ForumViewModel) {
    val cats = vm.home.categories
    var catId by rememberSaveable { mutableStateOf(vm.home.selectedCategory ?: cats.firstOrNull()?.id) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    val ok = title.trim().length >= 3 && body.isNotBlank() && catId != null && !vm.creating

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("yeni konu", style = MaterialTheme.typography.labelLarge) },
                navigationIcon = { IconButton(onClick = vm::back) { Icon(Icons.Default.Close, "Kapat") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Ne konuşalım?", style = MaterialTheme.typography.headlineLarge)
            Text("@${vm.settings.value?.author ?: "Anonim"} olarak paylaşılacak",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { c ->
                    val active = c.id == catId
                    val color = Color(c.color)
                    Text(
                        "${c.emoji} ${c.name}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.background(if (active) color else Color.Transparent, Pill)
                            .border(1.5.dp, if (active) color else MaterialTheme.colorScheme.outline, Pill)
                            .clickable { catId = c.id }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            OutlinedTextField(
                value = title, onValueChange = { title = it.take(120) },
                label = { Text("Başlık") }, singleLine = true, shape = LeafShape,
                textStyle = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body, onValueChange = { body = it.take(5000) },
                label = { Text("Mesaj") }, shape = LeafShape, minLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            vm.createError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = { catId?.let { vm.createThread(title.trim(), body.trim(), it) } },
                enabled = ok, shape = LeafShapeFlip,
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) {
                Text(if (vm.creating) "gönderiliyor…" else "Paylaş →", fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
