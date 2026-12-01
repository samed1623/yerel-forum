package com.yerel.forum.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.ui.theme.board

/** Seçili metni [tag]...[/tag] ile sarar; seçim yoksa imleç arasına boş etiket koyar */
private fun TextFieldValue.wrap(open: String, close: String): TextFieldValue {
    val s = selection.min; val e = selection.max
    val t = text.substring(0, s) + open + text.substring(s, e) + close + text.substring(e)
    val cursor = if (s == e) s + open.length else e + open.length + close.length
    return TextFieldValue(t, TextRange(cursor))
}

/** MyBB editörü gibi: üstte MyCode düğmeleri, altta metin alanı */
@Composable
fun BBEditor(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    placeholder: String,
    minLines: Int = 4,
    modifier: Modifier = Modifier,
    /** Galeriden resim seçip yükleme (verilmezse sadece [img] etiketi eklenir) */
    onImage: (() -> Unit)? = null,
    uploading: Boolean = false,
    /** Resim dışı dosya ekleme (pdf, zip…) */
    onFile: (() -> Unit)? = null,
    /** Mesaj ikonları; boşsa seçici gösterilmez */
    icons: List<com.yerel.forum.data.PostIcon> = emptyList(),
    icon: Int = 0,
    onIcon: (Int) -> Unit = {},
) {
    var preview by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icons.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("İkon:", fontSize = 12.sp)
            Tool(if (icon == 0) "✓ yok" else "yok") { onIcon(0) }
            icons.forEach { ic -> IconChoice(ic, ic.id == icon) { onIcon(if (ic.id == icon) 0 else ic.id) } }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Tool("B", bold = true) { onChange(value.wrap("[b]", "[/b]")) }
            Tool("I", italic = true) { onChange(value.wrap("[i]", "[/i]")) }
            Tool("U", underline = true) { onChange(value.wrap("[u]", "[/u]")) }
            Tool("S", strike = true) { onChange(value.wrap("[s]", "[/s]")) }
            Tool("🔗 Link") { onChange(value.wrap("[url=https://]", "[/url]")) }
            if (onImage != null) Tool(if (uploading) "⏳ Yükleniyor…" else "📷 Resim yükle") { if (!uploading) onImage() }
            else Tool("🖼 Resim") { onChange(value.wrap("[img]", "[/img]")) }
            Tool("❝ Alıntı") { onChange(value.wrap("[quote]", "[/quote]")) }
            Tool("</> Kod") { onChange(value.wrap("[code]", "[/code]")) }
            Tool("• Liste") { onChange(value.wrap("[list]\n[*]", "\n[/list]")) }
            Tool("🔴 Renk") { onChange(value.wrap("[color=red]", "[/color]")) }
            Tool("▶ Video") { onChange(value.wrap("[video=youtube]", "[/video]")) }
            Tool("↔ Ortala") { onChange(value.wrap("[align=center]", "[/align]")) }
            if (onFile != null) Tool(if (uploading) "⏳" else "📎 Dosya") { if (!uploading) onFile() }
            Tool(if (preview) "✎ Düzenle" else "👁 Önizle") { preview = !preview }
        }
        if (preview) {
            Column(Modifier.fillMaxWidth().border(1.dp, board.border, MaterialTheme.shapes.medium).padding(12.dp)) {
                Text("ÖNİZLEME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (value.text.isBlank()) Text("(boş)", fontSize = 13.sp) else BBText(value.text)
            }
        } else OutlinedTextField(
            value = value, onValueChange = onChange,
            placeholder = { Text(placeholder) },
            minLines = minLines, maxLines = 12,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Tool(label: String, bold: Boolean = false, italic: Boolean = false, underline: Boolean = false, strike: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 13.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        textDecoration = when { underline -> TextDecoration.Underline; strike -> TextDecoration.LineThrough; else -> null },
        modifier = Modifier.clip(MaterialTheme.shapes.extraSmall)
            .border(1.dp, board.border, MaterialTheme.shapes.extraSmall)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** İmlecin olduğu yere metin ekler (yüklenen resmin BBCode'u gibi) */
fun TextFieldValue.insertAtCursor(text: String): TextFieldValue {
    val at = selection.max.coerceIn(0, this.text.length)
    val before = this.text.substring(0, at)
    val add = (if (before.isNotEmpty() && !before.endsWith("\n")) "\n" else "") + text + "\n"
    val t = before + add + this.text.substring(at)
    return TextFieldValue(t, TextRange(at + add.length))
}

@Composable
private fun IconChoice(ic: com.yerel.forum.data.PostIcon, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.clip(MaterialTheme.shapes.extraSmall)
            .border(if (selected) 2.dp else 1.dp, if (selected) board.link else board.border, MaterialTheme.shapes.extraSmall)
            .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 3.dp),
    ) { PostIconView(ic, 18) }
}

/** Mesaj ikonunu çiz (emoji ya da MyBB resmi) */
@Composable
fun PostIconView(ic: com.yerel.forum.data.PostIcon?, size: Int = 16) {
    if (ic == null) return
    if (ic.url != null) coil3.compose.AsyncImage(model = ic.url, contentDescription = null,
        modifier = Modifier.padding(0.dp).then(Modifier.size(size.dp)))
    else Text(ic.emoji ?: "", fontSize = (size - 2).sp)
}
