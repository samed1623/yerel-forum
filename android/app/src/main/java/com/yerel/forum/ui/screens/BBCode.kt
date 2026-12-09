package com.yerel.forum.ui.screens

import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.IcText

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import coil3.compose.AsyncImage
import com.yerel.forum.data.Attachment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yerel.forum.ui.theme.board

/*
 * MyBB "MyCode" (BBCode) görüntüleyici.
 * Bloklar: [quote], [quote="ad"], [code], [php]
 * Satır içi: [b] [i] [u] [s] [url] [url=] [email] [color=] [size=] [font=] [img] [list] [*] [align=] [hr]
 */

private sealed interface BB {
    data class Text(val s: String) : BB
    data class Quote(val author: String?, val children: List<BB>) : BB
    data class Code(val s: String) : BB
}

private val openBlock = Regex("""\[(quote|code|php)(=[^\]]*)?\]|\[quote [^\]]*\]""", RegexOption.IGNORE_CASE)

private fun parseBlocks(src: String, depth: Int = 0): List<BB> {
    val out = mutableListOf<BB>()
    var i = 0
    while (i < src.length) {
        val m = openBlock.find(src, i)
        if (m == null || depth > 6) { out += BB.Text(src.substring(i)); break }
        if (m.range.first > i) out += BB.Text(src.substring(i, m.range.first))
        val tag = m.value.drop(1).takeWhile { it.isLetter() }.lowercase()
        val bodyStart = m.range.last + 1
        if (tag == "quote") {
            // iç içe alıntıları say
            var level = 1; var j = bodyStart; var end = -1
            val any = Regex("""\[(/?)quote([= ][^\]]*)?\]""", RegexOption.IGNORE_CASE)
            while (level > 0) {
                val n = any.find(src, j) ?: break
                if (n.groupValues[1] == "/") level-- else level++
                if (level == 0) end = n.range.first
                j = n.range.last + 1
            }
            if (end < 0) { out += BB.Text(src.substring(i, bodyStart)); i = bodyStart; continue }
            out += BB.Quote(quoteAuthor(m.value), parseBlocks(src.substring(bodyStart, end).trim('\n'), depth + 1))
            i = j
        } else {
            val close = src.indexOf("[/$tag]", bodyStart, ignoreCase = true)
            if (close < 0) { out += BB.Text(src.substring(i, bodyStart)); i = bodyStart; continue }
            out += BB.Code(src.substring(bodyStart, close).trim('\n'))
            i = close + tag.length + 3
        }
    }
    return out.filter { it !is BB.Text || it.s.isNotEmpty() }
}

/** [quote="ali" pid="3"] , [quote=ali] , [quote='ali'] → ali */
private fun quoteAuthor(open: String): String? {
    Regex("""quote=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(open)?.let { return it.groupValues[1] }
    Regex("""quote=([^\] ]+)""", RegexOption.IGNORE_CASE).find(open)?.let { return it.groupValues[1] }
    return null
}

private val inlineTag = Regex("""\[(/?)([a-zA-Z*]+)(?:=([^\]]*))?\]""")

private fun inline(src: String, link: Color): AnnotatedString = buildAnnotatedString {
    data class Open(val tag: String, val arg: String?, val start: Int)
    val stack = ArrayDeque<Open>()
    var i = 0
    fun close(o: Open) {
        val end = length
        if (end <= o.start && o.tag != "url") return
        when (o.tag) {
            "b" -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), o.start, end)
            "i" -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), o.start, end)
            "u" -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), o.start, end)
            "s" -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), o.start, end)
            "font" -> addStyle(SpanStyle(fontFamily = if (o.arg?.contains("mono", true) == true || o.arg?.contains("courier", true) == true) FontFamily.Monospace else FontFamily.Default), o.start, end)
            "color" -> parseColor(o.arg)?.let { addStyle(SpanStyle(color = it), o.start, end) }
            "size" -> addStyle(SpanStyle(fontSize = sizeOf(o.arg)), o.start, end)
            "url", "email" -> {
                val text = toAnnotatedString().text.substring(o.start, end)
                val target = (o.arg?.trim('"', '\'')?.takeIf { it.isNotBlank() } ?: text).let {
                    when {
                        o.tag == "email" -> "mailto:$it"
                        "://" in it || it.startsWith("mailto:") -> it
                        else -> "https://$it"
                    }
                }
                if (end > o.start) addLink(LinkAnnotation.Url(target, TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))), o.start, end)
            }
        }
    }
    while (i < src.length) {
        val m = inlineTag.find(src, i)
        if (m == null) { append(src.substring(i)); break }
        append(src.substring(i, m.range.first))
        val closing = m.groupValues[1] == "/"
        val tag = m.groupValues[2].lowercase()
        val arg = m.groupValues[3].ifEmpty { null }
        i = m.range.last + 1
        when {
            tag == "*" -> append("\n  •  ")
            tag == "hr" -> append("\n────────────\n")
            tag == "list" || tag == "align" -> if (closing) append("\n")
            tag == "img" && !closing -> {
                val end = src.indexOf("[/img]", i, ignoreCase = true)
                if (end >= 0) {
                    val url = src.substring(i, end).trim()
                    val s = length
                    append("[resim]")
                    addLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = link))), s, length)
                    i = end + 6
                }
            }
            tag in setOf("b", "i", "u", "s", "color", "size", "font", "url", "email") -> {
                if (!closing) stack.addLast(Open(tag, arg, length))
                else {
                    val idx = stack.indexOfLast { it.tag == tag }
                    if (idx >= 0) {
                        // araya giren kapanmamış etiketleri de kapat
                        while (stack.size > idx) close(stack.removeLast())
                    }
                }
            }
            else -> append(m.value) // bilinmeyen etiket: olduğu gibi göster
        }
    }
    while (stack.isNotEmpty()) close(stack.removeLast())
}

private fun parseColor(s: String?): Color? {
    if (s == null) return null
    val named = mapOf("red" to 0xFFE53935, "blue" to 0xFF1E88E5, "green" to 0xFF43A047, "orange" to 0xFFFB8C00,
        "purple" to 0xFF8E24AA, "yellow" to 0xFFFDD835, "gray" to 0xFF757575, "grey" to 0xFF757575,
        "black" to 0xFF000000, "white" to 0xFFFFFFFF, "brown" to 0xFF6D4C41, "pink" to 0xFFD81B60)
    named[s.lowercase()]?.let { return Color(it) }
    val hex = s.removePrefix("#")
    return when (hex.length) {
        6 -> hex.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
        3 -> "${hex[0]}${hex[0]}${hex[1]}${hex[1]}${hex[2]}${hex[2]}".toLongOrNull(16)?.let { Color(0xFF000000 or it) }
        else -> null
    }
}

private fun sizeOf(s: String?) = when (s?.lowercase()) {
    "xx-small", "1" -> 0.7.em
    "x-small", "2" -> 0.8.em
    "small", "3" -> 0.9.em
    "large", "5" -> 1.2.em
    "x-large", "6" -> 1.4.em
    "xx-large", "7" -> 1.7.em
    else -> s?.toIntOrNull()?.coerceIn(8, 40)?.sp ?: 1.em
}

/** MyBB varsayılan ifadeleri → emoji */
private val smilies = listOf(
    ":-)" to "🙂", ":)" to "🙂", ":-(" to "🙁", ":(" to "🙁", ":D" to "😄", ";)" to "😉", ":P" to "😛", ":p" to "😛",
    ":o" to "😮", ":O" to "😮", ":angel:" to "😇", ":angry:" to "😠", ":blush:" to "😊", ":confused:" to "😕",
    ":cool:" to "😎", ":cry:" to "😢", ":dodgy:" to "😒", ":exclamation:" to "❗", ":heart:" to "❤️", ":huh:" to "🤨",
    ":idea:" to "💡", ":rolleyes:" to "🙄", ":shy:" to "☺️", ":sick:" to "🤢", ":sleepy:" to "😴", ":smile:" to "🙂",
    ":tongue:" to "😛", ":undecided:" to "😐", ":wink:" to "😉", ":at:" to "@", ":lol:" to "😂", ":huh" to "🤨",
)

fun smilify(s: String): String {
    var out = s
    // uzun kodlar önce (":angry:" ":)"den önce)
    for ((k, v) in smilies.sortedByDescending { it.first.length }) out = out.replace(k, v)
    return out
}

// ---- satır içi resimler: [img]…[/img] ve MyBB ekleri [attachment=N] ----
private sealed interface Seg {
    data class T(val s: String, val align: String? = null) : Seg
    data class Img(val url: String) : Seg
    data class Att(val aid: Int) : Seg
    data class Video(val url: String) : Seg
}

private val mediaRe = Regex(
    """\[img(?:=[^\]]*)?\]([\s\S]*?)\[/img\]|\[attachment=(\d+)\]|\[video(?:=[^\]]*)?\]([\s\S]*?)\[/video\]|\[align=(left|center|right|justify)\]([\s\S]*?)\[/align\]""",
    RegexOption.IGNORE_CASE,
)

private fun splitMedia(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var i = 0
    for (m in mediaRe.findAll(s)) {
        if (m.range.first > i) out += Seg.T(s.substring(i, m.range.first))
        val g = m.groupValues
        out += when {
            g[1].isNotBlank() -> Seg.Img(g[1].trim())
            g[2].isNotBlank() -> Seg.Att(g[2].toIntOrNull() ?: 0)
            g[3].isNotBlank() -> Seg.Video(g[3].trim())
            else -> Seg.T(g[5], g[4].lowercase())
        }
        i = m.range.last + 1
    }
    if (i < s.length) out += Seg.T(s.substring(i))
    return out
}

/** YouTube adresinden video kimliği */
fun youtubeId(url: String): String? =
    Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?(?:.*&)?v=|embed/|shorts/|live/))([A-Za-z0-9_-]{11})""").find(url)?.groupValues?.get(1)

/** [video] etiketi: YouTube önizleme resmi + ▶, dokununca uygulamada/tarayıcıda açılır */
@Composable
fun VideoCard(url: String) {
    val uri = LocalUriHandler.current
    val id = youtubeId(url)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 240.dp).clip(MaterialTheme.shapes.small)
            .background(Color.Black).clickable { runCatching { uri.openUri(url) } },
        contentAlignment = Alignment.Center,
    ) {
        if (id != null) AsyncImage(model = "https://img.youtube.com/vi/$id/hqdefault.jpg", contentDescription = "video",
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp))
        Text(if (id != null) "▶" else "▶  Videoyu aç", color = Color.White, fontSize = if (id != null) 44.sp else 16.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), MaterialTheme.shapes.small).padding(horizontal = 14.dp, vertical = 4.dp))
    }
}

/** Mesajda adı geçen ek numaraları (altta "Ekli Dosyalar"da tekrar gösterilmesin) */
fun referencedAttachments(message: String): Set<Int> =
    Regex("""\[attachment=(\d+)\]""", RegexOption.IGNORE_CASE).findAll(message).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()

@Composable
fun InlineImage(url: String, maxHeight: Int = 420) {
    val uri = LocalUriHandler.current
    AsyncImage(
        model = url, contentDescription = "resim", contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp, max = maxHeight.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable { runCatching { uri.openUri(url) } },
    )
}

@Composable
fun AttachmentLink(a: Attachment) {
    val uri = LocalUriHandler.current
    IcText(Ic.Attach, "${a.filename}", color = board.link, fontSize = 13.sp,
        modifier = Modifier.clickable { runCatching { uri.openUri(a.url) } }.padding(vertical = 2.dp))
}

@Composable
fun BBText(message: String, modifier: Modifier = Modifier, attachments: List<Attachment> = emptyList()) {
    val blocks = remember(message) { parseBlocks(message.replace("\r\n", "\n")) }
    val atts = remember(attachments) { attachments.associateBy { it.aid } }
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Blocks(blocks, atts) }
    }
}

@Composable
private fun Blocks(blocks: List<BB>, atts: Map<Int, Attachment>) {
    val b = board
    val link = b.link
    for (bl in blocks) when (bl) {
        is BB.Text -> {
            for (seg in remember(bl.s) { splitMedia(bl.s) }) when (seg) {
                is Seg.T -> {
                    val t = seg.s.trim('\n')
                    val align = when (seg.align) { "center" -> TextAlign.Center; "right" -> TextAlign.End; "justify" -> TextAlign.Justify; else -> TextAlign.Start }
                    if (t.isNotBlank()) Text(remember(t, link) { inline(smilify(t), link) }, style = MaterialTheme.typography.bodyMedium,
                        textAlign = align, modifier = if (seg.align != null) Modifier.fillMaxWidth() else Modifier)
                }
                is Seg.Video -> VideoCard(seg.url)
                is Seg.Img -> InlineImage(seg.url)
                is Seg.Att -> atts[seg.aid]?.let { a -> if (a.isImage) InlineImage(a.url) else AttachmentLink(a) }
                    ?: Text("[ek #${seg.aid}]", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is BB.Quote -> Column(
            Modifier.fillMaxWidth()
                .background(b.quoteBg, MaterialTheme.shapes.small)
                .border(1.dp, b.border, MaterialTheme.shapes.small)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                if (bl.author != null) "${bl.author} yazdı:" else "Alıntı:",
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Blocks(bl.children, atts)
        }
        is BB.Code -> Column(
            Modifier.fillMaxWidth()
                .background(b.codeBg, MaterialTheme.shapes.small)
                .border(1.dp, b.border, MaterialTheme.shapes.small)
                .padding(10.dp),
        ) {
            Text("KOD:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(bl.s, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp))
        }
    }
}

/** Alıntı yaparken: alıntılar içindeki alıntıları atıp metni sadeleştir */
fun quoteFor(username: String, message: String): String {
    var m = message
    repeat(5) { m = m.replace(Regex("""\[quote[^\]]*\][\s\S]*?\[/quote\]""", RegexOption.IGNORE_CASE), "") }
    return "[quote=\"$username\"]${m.trim()}[/quote]\n"
}
