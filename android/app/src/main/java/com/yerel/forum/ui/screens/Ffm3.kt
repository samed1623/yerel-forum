package com.yerel.forum.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.User
import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.rememberHaptic
import com.yerel.forum.ui.theme.LocalBrand

/*
 * forumfena.com "ForumFena M3 Zero" eklentisinin kullanıcı kimliği ve topluluk parçaları, sitedekiyle aynı kurallarla:
 *  - Kart tonları (UserCard::toneIndex + ffm3.css [data-uc-tone]): yönetici 0 "Royal Aurora", diğerleri uid % 5 + 1
 *  - Seviye / XP (UserCard::calcLevel): mesaj×10 + konu×25 + itibar×15, 7 kademe
 *  - Rozetler (UserCard::buildBadges): en fazla 3
 *  - Tepkiler (Interactions::reactions): Beğen, Harika, Sevdim, Faydalı, Güldüm
 */

/** ffm3.css: [data-uc-tone="0..5"] --ff-uc-grad */
val UserTones: List<List<Color>> = listOf(
    listOf(Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFFA855F7)),   // 0 Royal Aurora (yönetim)
    listOf(Color(0xFF2563EB), Color(0xFF06B6D4), Color(0xFF38BDF8)),
    listOf(Color(0xFF7C3AED), Color(0xFFEC4899), Color(0xFFF43F5E)),
    listOf(Color(0xFF059669), Color(0xFF14B8A6), Color(0xFF06B6D4)),
    listOf(Color(0xFFE11D48), Color(0xFFF97316), Color(0xFFFBBF24)),
    listOf(Color(0xFF4F46E5), Color(0xFF8B5CF6), Color(0xFF10B981)),
)

fun toneOf(u: User?): List<Color> = when {
    u == null -> UserTones[1]
    u.isAdmin -> UserTones[0]
    else -> UserTones[(u.uid % 5) + 1]
}

data class Level(val level: Int, val rank: String, val xp: Int, val pct: Int, val nextXp: Int)

/** UserCard::calcLevel ile birebir */
fun levelOf(posts: Int, threads: Int, rep: Int): Level {
    val xp = posts.coerceAtLeast(0) * 10 + threads.coerceAtLeast(0) * 25 + rep.coerceAtLeast(0) * 15
    val tiers = listOf(
        Triple(1, "Yeni Üye", 0 to 100), Triple(2, "Kaşif", 100 to 350), Triple(3, "Aktif Katılımcı", 350 to 1000),
        Triple(4, "Topluluk Uzmanı", 1000 to 2500), Triple(5, "Topluluk Uzmanı", 2500 to 6000),
        Triple(6, "Usta", 6000 to 15000), Triple(7, "Efsane", 15000 to 15000),
    )
    val cur = tiers.last { xp >= it.third.first }
    val (lo, hi) = cur.third
    val pct = if (hi > lo) (((xp - lo).toFloat() / (hi - lo)) * 100).toInt().coerceIn(8, 100) else 100
    return Level(cur.first, cur.second, xp, pct, hi)
}

fun levelOf(u: User) = levelOf(u.postnum, u.threadnum, u.reputation)

data class Badge(val label: String, val kind: String)

/** UserCard::buildBadges ile aynı kurallar (en fazla 3) */
fun badgesOf(u: User): List<Badge> {
    val out = mutableListOf<Badge>()
    if (u.isAdmin) out += Badge("Yönetici", "staff") else if (u.isMod) out += Badge("Moderatör", "mod")
    if (u.reputation >= 5) out += Badge("Güvenilir", "rep")
    if (u.threadnum >= 10) out += Badge("Yıldız Yazar", "creator")
    if (u.postnum >= 50) out += Badge("Aktif Katılımcı", "writer")
    val age = System.currentTimeMillis() - u.regdate
    if (u.regdate > 0 && age >= 365L * 86_400_000) out += Badge("Veteran", "veteran")
    else if (u.regdate > 0 && age <= 7L * 86_400_000 && out.isEmpty()) out += Badge("Yeni Üye", "new")
    return out.take(3)
}

private fun badgeColor(kind: String): Color = when (kind) {
    "staff" -> Color(0xFFF59E0B); "mod" -> Color(0xFF8B5CF6); "rep" -> Color(0xFF10B981)
    "creator" -> Color(0xFFEC4899); "writer" -> Color(0xFF3B82F6); "veteran" -> Color(0xFFF97316); else -> Color(0xFF06B6D4)
}

@Composable
fun BadgeChip(b: Badge) {
    val c = badgeColor(b.kind)
    Text(b.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(c.copy(alpha = 0.14f)).border(1.dp, c.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp))
}

@Composable
fun BadgeRow(u: User) {
    val bs = badgesOf(u)
    if (bs.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { bs.forEach { BadgeChip(it) } }
}

/** Küçük seviye çipi: "Sv. 3" (kullanıcının tonunda) */
@Composable
fun LevelChip(u: User) {
    val lv = levelOf(u)
    Text("Sv. ${lv.level}", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(Brush.linearGradient(toneOf(u))).padding(horizontal = 7.dp, vertical = 2.dp))
}

/** Sitedeki ff-xp-box: seviye, rütbe, ilerleme çubuğu, XP */
@Composable
fun LevelBox(u: User, modifier: Modifier = Modifier) {
    val lv = levelOf(u)
    val cs = MaterialTheme.colorScheme
    val fill by animateFloatAsState(lv.pct / 100f, spring(dampingRatio = 1f, stiffness = 60f), label = "xp")
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cs.onSurface.copy(alpha = 0.06f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelChip(u)
            Spacer(Modifier.width(8.dp))
            Text(lv.rank, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("${lv.xp} XP", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxWidth(fill).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(toneOf(u))))
        }
        if (lv.level < 7) Text("Sonraki seviye: ${lv.nextXp} XP", fontSize = 11.sp, color = cs.onSurfaceVariant)
    }
}

// ---------------- Tepkiler ----------------
val Reactions = listOf("like" to ("👍" to "Beğen"), "fire" to ("🔥" to "Harika"), "love" to ("❤️" to "Sevdim"),
    "idea" to ("💡" to "Faydalı"), "haha" to ("😂" to "Güldüm"))

/** Sitedeki ff-react-bar: 5 tepki, sayılar, benimki vurgulu. Sayısı 0 olanlar sade görünür. */
@Composable
fun ReactionBar(counts: Map<String, Int>, mine: String, enabled: Boolean, onReact: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Reactions.forEach { (k, v) ->
            val n = counts[k] ?: 0
            val on = mine == k
            val s by animateFloatAsState(if (on) 1.08f else 1f, spring(dampingRatio = 0.6f), label = "tepki")
            Row(
                Modifier.graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape)
                    .background(if (on) cs.primary.copy(alpha = 0.22f) else cs.onSurface.copy(alpha = if (n > 0) 0.08f else 0.04f))
                    .border(1.dp, if (on) cs.primary.copy(alpha = 0.6f) else Color.Transparent, CircleShape)
                    .clickable(enabled = enabled) { haptic(false); onReact(k) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(v.first, fontSize = 14.sp)
                if (n > 0) { Spacer(Modifier.width(4.dp)); Text("$n", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) cs.primary else cs.onSurface) }
            }
        }
    }
}


// ---------------- Çözüldü ----------------
/** Konu listelerinde yeşil "✓ Çözüldü" rozeti */
@Composable
fun SolvedChip() {
    val c = LocalBrand.current.success
    Row(Modifier.clip(CircleShape).background(c.copy(alpha = 0.16f)).padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Solved, null, tint = c, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text("Çözüldü", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c)
    }
}

/** Konunun başında: "Bu konu çözüme kavuştu! · Çözüme Git" */
@Composable
fun SolutionBanner(onJump: () -> Unit) {
    val c = LocalBrand.current.success
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.copy(alpha = 0.14f)).border(1.dp, c.copy(alpha = 0.4f), shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(c), contentAlignment = Alignment.Center) {
            Icon(Ic.Solved, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Bu konu çözüme kavuştu!", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            Text("En iyi cevap olarak işaretlenen mesaja doğrudan gidebilirsin.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.FilledTonalButton(onClick = onJump,
            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = c, contentColor = Color.White)) { Text("Çözüme Git") }
    }
}

/** En iyi cevabın üstündeki rozet */
@Composable
fun BestAnswerChip() {
    val c = LocalBrand.current.success
    Row(Modifier.clip(CircleShape).background(c).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Solved, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("En İyi Cevap", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}
