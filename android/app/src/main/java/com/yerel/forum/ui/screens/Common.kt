package com.yerel.forum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yerel.forum.data.Category
import com.yerel.forum.ui.theme.Ink
import com.yerel.forum.ui.theme.Pill

fun timeAgo(ms: Long): String {
    val min = (System.currentTimeMillis() - ms) / 60_000
    return when {
        min < 1 -> "şimdi"
        min < 60 -> "$min dk"
        min < 1440 -> "${min / 60} sa"
        min < 43200 -> "${min / 1440} gün"
        else -> "${min / 43200} ay"
    }
}

@Composable
fun CategoryTag(cat: Category?) {
    if (cat == null) return
    Text(
        text = "${cat.emoji} ${cat.name.uppercase()}",
        style = MaterialTheme.typography.labelSmall,
        color = Ink,
        modifier = Modifier
            .clip(Pill)
            .background(Color(cat.color))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Baş harften renkli avatar */
@Composable
fun Avatar(name: String, color: Color = MaterialTheme.colorScheme.secondary, size: Int = 32) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.labelLarge,
            color = Ink,
        )
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("⚠", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.tertiary)
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRetry != null) Button(onClick = onRetry) { Text("Tekrar dene") }
    }
}

@Composable
fun MetaRow(vararg parts: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEachIndexed { i, p ->
            if (i > 0) Text("·", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            Text(p, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
