package com.yerel.forum.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Outbox
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

/**
 * Uygulamanın tek ikon seti: Material Symbols "Rounded".
 * Eski emoji ikonların hepsi buradaki vektörlerle değişti; yeni ikon gerekirse buraya ekle.
 */
object Ic {
    // Gezinme
    val Home = Icons.Rounded.Home
    val HomeOutlined = Icons.Outlined.Home
    val New = Icons.Rounded.NewReleases
    val NewOutlined = Icons.Outlined.NewReleases
    val Mail = Icons.Rounded.Mail
    val MailOutlined = Icons.Outlined.Mail
    val Search = Icons.Rounded.Search
    val SearchOutlined = Icons.Outlined.Search
    val Menu = Icons.Rounded.Widgets
    val MenuOutlined = Icons.Outlined.Widgets
    val Back = Icons.AutoMirrored.Rounded.ArrowBack
    val Forward = Icons.AutoMirrored.Rounded.ArrowForward
    val Settings = Icons.Rounded.Settings
    val SettingsOutlined = Icons.Outlined.Settings
    val Tune = Icons.Rounded.Tune
    val Bell = Icons.Rounded.Notifications
    val BellOutlined = Icons.Outlined.Notifications
    val BellOn = Icons.Rounded.NotificationsActive
    val BellOff = Icons.Rounded.NotificationsOff

    // Kişiler / topluluk
    val Person = Icons.Rounded.Person
    val Group = Icons.Rounded.Group
    val PersonAdd = Icons.Rounded.PersonAdd
    val PersonRemove = Icons.Rounded.PersonRemove
    val Block = Icons.Rounded.Block
    val Police = Icons.Rounded.LocalPolice
    val Crown = Icons.Rounded.AdminPanelSettings
    val Trophy = Icons.Rounded.EmojiEvents
    val Leaderboard = Icons.Rounded.Leaderboard
    val Online = Icons.Rounded.Circle
    val Ghost = Icons.Rounded.VisibilityOff
    val Login = Icons.AutoMirrored.Rounded.Login
    val Logout = Icons.AutoMirrored.Rounded.Logout
    val Key = Icons.Rounded.Key
    val Sparkle = Icons.Rounded.AutoAwesome
    val Robot = Icons.Rounded.SmartToy
    val ThumbUp = Icons.Rounded.ThumbUp
    val ThumbDown = Icons.Rounded.ThumbDown

    // İçerik
    val Forum = Icons.Rounded.Forum
    val Chat = Icons.AutoMirrored.Rounded.Chat
    val Article = Icons.AutoMirrored.Rounded.Article
    val Doc = Icons.Rounded.Description
    val Pin = Icons.Rounded.PushPin
    val Lock = Icons.Rounded.Lock
    val Unlock = Icons.Rounded.LockOpen
    val Edit = Icons.Rounded.Edit
    val Note = Icons.Rounded.EditNote
    val Save = Icons.Rounded.Save
    val Delete = Icons.Rounded.Delete
    val Move = Icons.AutoMirrored.Rounded.DriveFileMove
    val Cut = Icons.Rounded.ContentCut
    val Quote = Icons.Rounded.FormatQuote
    val Attach = Icons.Rounded.AttachFile
    val Image = Icons.Rounded.Image
    val Camera = Icons.Rounded.PhotoCamera
    val Link = Icons.Rounded.Link
    val TextColor = Icons.Rounded.FormatColorText
    val Eye = Icons.Rounded.Visibility
    val Poll = Icons.Rounded.Poll
    val Star = Icons.Rounded.Star
    val StarHalf = Icons.Rounded.StarHalf
    val StarEmpty = Icons.Rounded.StarBorder
    val Folder = Icons.Rounded.Folder
    val FolderOpen = Icons.Rounded.FolderOpen
    val Inbox = Icons.Rounded.Inbox
    val Outbox = Icons.Rounded.Outbox
    val MailUnread = Icons.Rounded.MarkEmailUnread
    val MailRead = Icons.Rounded.Drafts
    val MailSeen = Icons.Rounded.MarkEmailRead
    val Share = Icons.AutoMirrored.Rounded.Forward
    val Send = Icons.AutoMirrored.Rounded.Send
    val News = Icons.Rounded.Newspaper
    val Megaphone = Icons.Rounded.Campaign

    // Takvim
    val Calendar = Icons.Rounded.CalendarMonth
    val CalendarOutlined = Icons.Outlined.CalendarMonth
    val Event = Icons.Rounded.Event
    val Today = Icons.Rounded.Today
    val Cake = Icons.Rounded.Cake
    val Clock = Icons.Rounded.Schedule
    val Place = Icons.Rounded.Place
    val Bookmark = Icons.Rounded.Bookmark
    val BookmarkAdd = Icons.Rounded.BookmarkBorder
    val BookmarkRemove = Icons.Rounded.BookmarkRemove
    val Solved = Icons.Rounded.Verified
    val Bolt = Icons.Rounded.Bolt
    val Smile = Icons.Rounded.EmojiEmotions
    val ArrowUp = Icons.Rounded.ArrowUpward
    val ArrowDown = Icons.Rounded.ArrowDownward
    val Prev = Icons.AutoMirrored.Rounded.NavigateBefore
    val Next = Icons.AutoMirrored.Rounded.NavigateNext
    val Idea = Icons.Rounded.Lightbulb
    val Info = Icons.Rounded.Info
    val Web = Icons.Rounded.Language

    // Durum / moderasyon
    val Check = Icons.Rounded.Check
    val CheckCircle = Icons.Rounded.CheckCircle
    val CheckAll = Icons.Rounded.DoneAll
    val Checkbox = Icons.Rounded.CheckBox
    val Close = Icons.Rounded.Close
    val Undo = Icons.AutoMirrored.Rounded.Undo
    val Warning = Icons.Rounded.Warning
    val Error = Icons.Rounded.ErrorOutline
    val Flag = Icons.Rounded.Flag
    val Ban = Icons.Rounded.Gavel
    val Shield = Icons.Rounded.Shield
    val Wrench = Icons.Rounded.Build
    val Hourglass = Icons.Rounded.HourglassTop
    val Lab = Icons.Rounded.Science
    val Rocket = Icons.Rounded.RocketLaunch
    val Download = Icons.Rounded.Download
    val Party = Icons.Rounded.Celebration
}

/**
 * İkon + yazı. Eski "📌 Sabitle" gibi emojili yazıların yerine geçer; [Text] ile aynı parametreleri alır.
 * İkon rengi verilmezse yazının rengini kullanır.
 */
@Composable
fun IcText(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    iconTint: Color = Color.Unspecified,
) {
    val size = if (fontSize.isSpecified) fontSize else style.fontSize
    val iconDp = if (size.isSpecified) (size.value * 1.3f).coerceIn(14f, 28f).dp else 18.dp
    val tint = when {
        iconTint != Color.Unspecified -> iconTint
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> LocalContentColor.current
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconDp))
        Text(text, color = color, fontSize = fontSize, fontWeight = fontWeight, style = style, maxLines = maxLines, overflow = overflow)
    }
}

/** Yalnız ikon (eski tek emojili Text'lerin yerine) */
@Composable
fun Ico(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Int = 20, desc: String? = null) {
    Icon(icon, contentDescription = desc, tint = tint, modifier = modifier.size(size.dp))
}
