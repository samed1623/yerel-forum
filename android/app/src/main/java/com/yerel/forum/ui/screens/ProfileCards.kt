package com.yerel.forum.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yerel.forum.data.User
import com.yerel.forum.ui.ForumViewModel
import com.yerel.forum.ui.Ic
import com.yerel.forum.ui.Screen
import com.yerel.forum.ui.bubbleClick
import com.yerel.forum.ui.glassCard
import com.yerel.forum.ui.theme.LocalBubble

/*
 * Profil kartları (balon/cam tasarım):
 *  - ProfileHero: grup renginde kapak, halkalı büyük avatar + çevrimiçi noktası, ad, unvan, grup çipi,
 *    istatistik baloncukları ve Android tarzı eylem düğmeleri
 *  - ProfileAbout: ikonlu bilgi satırları ve biyografi balonu
 *  - MemberCard: üye listesindeki kompakt profil kartı
 */

private val Online @Composable get() = com.yerel.forum.ui.theme.LocalBrand.current.success

/** Kartın zemini: balon stilinde cam, değilse düz tonal yüzey */
@Composable
private fun Modifier.card(shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (LocalBubble.current) this.glassCard(shape) else this.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)

/** Üyenin rengi: grup rengi varsa o, yoksa vurgu rengi */
@Composable
private fun userColor(u: User): Color = groupColor(u.groupColor) ?: MaterialTheme.colorScheme.primary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileHero(vm: ForumViewModel, u: User, reputation: Int) {
    val cs = MaterialTheme.colorScheme
    val me = vm.me
    val tone = toneOf(u)   // sitedeki kart tonu (ffm3 [data-uc-tone])
    val shape = RoundedCornerShape(36.dp)
    Column(Modifier.fillMaxWidth().card(shape)) {
        // Kapak: grup renginden süzülen ışıklar
        Box(Modifier.fillMaxWidth().height(118.dp)) {
            Canvas(Modifier.fillMaxWidth().height(118.dp)) {
                drawRect(Brush.linearGradient(tone.map { it.copy(alpha = 0.6f) },
                    start = Offset.Zero, end = Offset(size.width, size.height)))
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.2f), radius = size.width * 0.35f),
                    radius = size.width * 0.35f, center = Offset(size.width * 0.82f, size.height * 0.2f))
                drawCircle(Brush.radialGradient(listOf(cs.primary.copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height), radius = size.width * 0.4f),
                    radius = size.width * 0.4f, center = Offset(size.width * 0.1f, size.height))
            }
            // Grup çipi kapağın sağ üstünde
            Text(u.groupName, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f)).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp))
        }
        // Avatar kapağın üstüne taşar
        Column(
            Modifier.fillMaxWidth()
                // kapağın üstüne 52dp taşar ve kapladığı yerden de o kadar düşülür (altta boşluk kalmaz)
                .layout { m, c -> val pl = m.measure(c); val sh = 52.dp.roundToPx(); layout(pl.width, pl.height - sh) { pl.place(0, -sh) } }
                .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                Box(Modifier.size(104.dp).clip(CircleShape).background(cs.surfaceContainerHigh).padding(5.dp)) {
                    Box(Modifier.clip(CircleShape).border(3.dp, Brush.linearGradient(tone), CircleShape).padding(3.dp)) {
                        Avatar(u.username, u.groupColor, size = 88, url = u.avatar)
                    }
                }
                if (u.online) Box(Modifier.align(Alignment.BottomEnd).offset((-8).dp, (-8).dp).size(20.dp).clip(CircleShape)
                    .background(cs.surfaceContainerHigh).padding(3.dp).clip(CircleShape).background(Online))
            }
            Spacer(Modifier.height(10.dp))
            Text(u.username, color = groupColor(u.groupColor) ?: cs.onSurface, fontSize = 26.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (u.usertitle.isNotBlank()) Text(u.usertitle, fontSize = 14.sp, color = cs.onSurfaceVariant)
            if (u.stars > 0) Box(Modifier.padding(top = 4.dp)) { Stars(u.stars) }
            Spacer(Modifier.height(6.dp))
            // durum çipi
            val status = when {
                u.banned -> "Yasaklı"
                u.online -> "Şu an çevrimiçi"
                u.lastactive > 0 -> "Son görülme: ${mybbDate(u.lastactive)}"
                else -> "Çevrimdışı"
            }
            Row(Modifier.clip(CircleShape).background(cs.onSurface.copy(alpha = 0.07f)).padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(when { u.banned -> cs.error; u.online -> Online; else -> cs.onSurfaceVariant }))
                Spacer(Modifier.width(6.dp))
                Text(status, fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            BadgeRow(u)
            Spacer(Modifier.height(12.dp))
            LevelBox(u)
            Spacer(Modifier.height(10.dp))
            // İstatistik baloncukları
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBubble(Modifier.weight(1f), "${u.postnum}", "Gönderi", Ic.Chat) { vm.go(Screen.UserContent(u.uid, "posts", u.username)) }
                StatBubble(Modifier.weight(1f), "${u.threadnum}", "Konu", Ic.Article) { vm.go(Screen.UserContent(u.uid, "threads", u.username)) }
                StatBubble(Modifier.weight(1f), (if (reputation > 0) "+" else "") + reputation, "İtibar", Ic.Star,
                    valueColor = when { reputation > 0 -> Online; reputation < 0 -> cs.error; else -> cs.onSurface })
            }
            Spacer(Modifier.height(14.dp))
            // Eylemler (Android: dolu ana düğme + tonal düğmeler)
            if (me != null && me.first != u.uid) {
                val acc = vm.account
                val isBuddy = acc?.buddies?.any { it.uid == u.uid } == true
                val isIgnored = acc?.ignored?.any { it.uid == u.uid } == true
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.go(Screen.PmCompose(to = u.username)) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Ic.Mail, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Mesaj", fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(onClick = { vm.setBuddy(u.uid, !isBuddy) }, enabled = !vm.accBusy, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(if (isBuddy) Ic.PersonRemove else Ic.PersonAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(if (isBuddy) "Arkadaşsınız" else "Arkadaş ekle", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalIconButton(onClick = { vm.setIgnore(u.uid, !isIgnored) }, enabled = !vm.accBusy, modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isIgnored) cs.error else cs.error.copy(alpha = 0.16f),
                            contentColor = if (isIgnored) cs.onError else cs.error)) {
                        Icon(Ic.Block, if (isIgnored) "Engeli kaldır" else "Engelle")
                    }
                }
            } else if (me?.first == u.uid) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.go(Screen.UserCP) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Ic.Tune, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Profili düzenle")
                }
                FilledTonalButton(onClick = vm::logout, modifier = Modifier.height(48.dp)) {
                    Icon(Ic.Logout, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Çıkış")
                }
            }
        }
    }
}

@Composable
private fun StatBubble(modifier: Modifier, value: String, label: String, icon: ImageVector, valueColor: Color = Color.Unspecified, onClick: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(cs.onSurface.copy(alpha = 0.06f))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)), RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.bubbleClick(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = cs.primary, modifier = Modifier.size(18.dp))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (valueColor == Color.Unspecified) cs.onSurface else valueColor,
            maxLines = 1, textAlign = TextAlign.Center)
        Text(label, fontSize = 11.sp, color = cs.onSurfaceVariant)
    }
}

/** "Hakkında" kartı: ikonlu satırlar + biyografi balonu */
@Composable
fun ProfileAbout(u: User) {
    val cs = MaterialTheme.colorScheme
    val pf = u.profile
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().card(RoundedCornerShape(32.dp)).padding(vertical = 10.dp)) {
        Text("Hakkında", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
        if (pf.bio.isNotBlank()) Text(pf.bio, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp).fillMaxWidth()
            .clip(RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp)).background(cs.onSurface.copy(alpha = 0.06f)).padding(14.dp))
        AboutRow(Ic.Calendar, "Katılım", mybbDate(u.regdate))
        AboutRow(Ic.Clock, "Son ziyaret", if (u.lastactive > 0) mybbDate(u.lastactive) else "-")
        AboutRow(Ic.Crown, "Grup", u.groupName)
        if (pf.location.isNotBlank()) AboutRow(Ic.Place, "Konum", pf.location)
        if (pf.birthday.isNotBlank()) AboutRow(Ic.Cake, "Doğum günü", birthdayText(pf.birthday))
        if (pf.website.isNotBlank()) AboutRow(Ic.Web, "Web sitesi", pf.website, link = true) { runCatching { uri.openUri(pf.website) } }
    }
}

@Composable
private fun AboutRow(icon: ImageVector, label: String, value: String, link: Boolean = false, onClick: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = cs.primary, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = cs.onSurfaceVariant)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (link) cs.primary else cs.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** İmza kartı */
@Composable
fun ProfileSignature(signature: String) {
    Column(Modifier.fillMaxWidth().card(RoundedCornerShape(32.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("İmza", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        BBText(signature)
    }
}

/** Üye listesinde kompakt profil kartı */
@Composable
fun MemberCard(vm: ForumViewModel, u: User) {
    val cs = MaterialTheme.colorScheme
    val tone = toneOf(u)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.horizontalGradient(listOf(tone[0].copy(alpha = 0.16f), tone[1].copy(alpha = 0.05f), Color.Transparent)))
            .bubbleClick { vm.go(Screen.Profile(u.uid)) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Box(Modifier.clip(CircleShape).border(2.dp, Brush.linearGradient(tone), CircleShape).padding(2.dp)) { Avatar(u.username, u.groupColor, size = 44, url = u.avatar) }
            if (u.online) Box(Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(cs.surfaceContainer).padding(2.dp)
                .clip(CircleShape).background(Online))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserName(u.username, u.groupColor, size = 15); Spacer(Modifier.width(6.dp)); LevelChip(u)
            }
            Text(u.usertitle.ifBlank { u.groupName }, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Katılım: ${monthYear(u.regdate)}", fontSize = 11.sp, color = cs.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MiniStat(Ic.Chat, "${u.postnum}")
            MiniStat(Ic.Star, (if (u.reputation > 0) "+" else "") + u.reputation,
                if (u.reputation > 0) Online else if (u.reputation < 0) cs.error else cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun MiniStat(icon: ImageVector, text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
