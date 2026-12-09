package com.yerel.forum.ui.screens
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yerel.forum.ui.Ic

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
            Tool("yok", icon = if (icon == 0) Ic.Check else null) { onIcon(0) }
            icons.forEach { ic -> IconChoice(ic, ic.id == icon) { onIcon(if (ic.id == icon) 0 else ic.id) } }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tool("Kalın", icon = Icons.Rounded.FormatBold, iconOnly = true) { onChange(value.wrap("[b]", "[/b]")) }
            Tool("İtalik", icon = Icons.Rounded.FormatItalic, iconOnly = true) { onChange(value.wrap("[i]", "[/i]")) }
            Tool("Altı çizili", icon = Icons.Rounded.FormatUnderlined, iconOnly = true) { onChange(value.wrap("[u]", "[/u]")) }
            Tool("Üstü çizili", icon = Icons.Rounded.FormatStrikethrough, iconOnly = true) { onChange(value.wrap("[s]", "[/s]")) }
            Tool("Link", icon = Ic.Link) { onChange(value.wrap("[url=https://]", "[/url]")) }
            if (onImage != null) Tool(if (uploading) "Yükleniyor…" else "Resim yükle", icon = if (uploading) Ic.Hourglass else Ic.Camera) { if (!uploading) onImage() }
            else Tool("Resim", icon = Ic.Image) { onChange(value.wrap("[img]", "[/img]")) }
            // MyBB ifade (smiley) seçici: kodu imlecin olduğu yere ekler
            Box {
                var smOpen by remember { mutableStateOf(false) }
                Tool("İfade", icon = Ic.Smile) { smOpen = true }
                androidx.compose.material3.DropdownMenu(smOpen, { smOpen = false }) {
                    // aynı emojiye giden kodlardan ilki (MyBB'nin kendi kodu) yeter
                    smilies.distinctBy { it.second }.chunked(6).forEach { row ->
                        Row(Modifier.padding(horizontal = 8.dp)) {
                            row.forEach { (code, emo) ->
                                Text(emo, fontSize = 24.sp, modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape)
                                    .clickable { smOpen = false; onChange(value.wrap(" $code ", "")) }.padding(6.dp))
                            }
                        }
                    }
                }
            }
            Tool("Alıntı", icon = Ic.Quote) { onChange(value.wrap("[quote]", "[/quote]")) }
            Tool("Kod", icon = Icons.Rounded.Code) { onChange(value.wrap("[code]", "[/code]")) }
            Tool("Liste", icon = Icons.AutoMirrored.Rounded.FormatListBulleted) { onChange(value.wrap("[list]\n[*]", "\n[/list]")) }
            Tool("Renk", icon = Ic.TextColor) { onChange(value.wrap("[color=red]", "[/color]")) }
            Tool("Video", icon = Icons.Rounded.SmartDisplay) { onChange(value.wrap("[video=youtube]", "[/video]")) }
            Tool("Ortala", icon = Icons.Rounded.FormatAlignCenter) { onChange(value.wrap("[align=center]", "[/align]")) }
            if (onFile != null) Tool(if (uploading) "Yükleniyor…" else "Dosya", icon = if (uploading) Ic.Hourglass else Ic.Attach) { if (!uploading) onFile() }
            Tool(if (preview) "Düzenle" else "Önizle", icon = if (preview) Ic.Edit else Ic.Eye, selected = preview) { preview = !preview }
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

/** Düzenleyici araç çipi: hap şeklinde, ikonlu (biçim düğmeleri yalnız ikon) */
@Composable
private fun Tool(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, iconOnly: Boolean = false,
    selected: Boolean = false, onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.primary else cs.surfaceContainerHighest
    val fg = if (selected) cs.onPrimary else cs.onSurface
    androidx.compose.foundation.layout.Row(
        Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(bg)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = if (iconOnly) 9.dp else 12.dp, vertical = 7.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        if (!iconOnly) {
            if (icon != null) androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fg)
        }
    }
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
