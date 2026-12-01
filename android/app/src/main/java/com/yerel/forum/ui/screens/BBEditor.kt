package com.yerel.forum.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        }
        OutlinedTextField(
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
