package com.yerel.forum.data

import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Sahte forum: sunucu adresi girilmemişken uygulama bununla çalışır.
 * Veriler bellekte tutulur; uygulama kapanınca açılan konular/yanıtlar sıfırlanır.
 * Ayarlardan gerçek sunucu girildiğinde otomatik olarak ForumApi'ye geçilir.
 */
class DemoBackend : ForumBackend {

    private val min = 60_000L
    private val hour = 60 * min
    private val now get() = System.currentTimeMillis()

    private val cats = listOf(
        Category(1, "Genel", "💬", 0xFFC6F432),
        Category(2, "Teknoloji", "🛠️", 0xFFA78BFA),
        Category(3, "Oyun", "🎮", 0xFFFF7A6B),
        Category(4, "Pazar", "🛒", 0xFF5CC8FF),
    )

    private data class T(val id: Int, val cat: Int, val title: String, val author: String, val posts: MutableList<Post>)

    private var nextPost = 100
    private fun p(author: String, body: String, ago: Long) = Post(nextPost++, author, body, now - ago)

    private val threads = mutableListOf(
        T(1, 1, "Foruma hoş geldin! 👋 Burası demo modu", "admin", mutableListOf(
            p("admin", "Şu an sahte verilerle çalışıyorsun. Konu açabilir, yanıt yazabilirsin; her şey bu cihazda, bellekte tutulur.\n\nGerçek sunucuya bağlanmak için sağ üstteki ⚙ simgesine dokunup domain ya da IP gir.", 3 * 24 * hour),
            p("mert", "Tema çok iyi olmuş, yeşil vurgu tam benlik 🔥", 2 * 24 * hour),
        )),
        T(2, 2, "Evde eski bilgisayarı sunucu yaptım, tavsiye?", "deniz", mutableListOf(
            p("deniz", "Eski bir laptopu 7/24 açık bırakıp forum sunucusu yaptım. Fan sesi dışında sorun yok. Güç tüketimi için ne önerirsiniz?", 9 * hour),
            p("ayse", "BIOS'tan şarj sınırı varsa %60'a çek, pil şişmesin.", 8 * hour),
            p("kaan", "Ekranı kapattır, bir de güç planını 'tasarruf' yap. Ciddi fark ediyor.", 7 * hour),
            p("deniz", "Teşekkürler, ikisini de yaptım 👍", 6 * hour),
        )),
        T(3, 3, "Cuma akşamı turnuva var mı?", "ece", mutableListOf(
            p("ece", "Geçen haftaki gibi yerel ağda turnuva yapalım mı? 8 kişi olursak iki takım kurarız.", 3 * hour),
            p("mert", "Ben varım, kulaklığımı getiririm.", 2 * hour),
            p("burak", "Saat kaçta? 21:00'den önce yetişemem.", 90 * min),
        )),
        T(4, 4, "Satılık: mekanik klavye (az kullanılmış)", "burak", mutableListOf(
            p("burak", "Kırmızı switch, Türkçe Q dizilim. Kutusu duruyor. Fiyatta anlaşırız, mesaj atın.", 26 * hour),
        )),
        T(5, 1, "Forum kuralları (lütfen oku)", "admin", mutableListOf(
            p("admin", "1. Saygılı ol.\n2. Konuyu doğru kategoriye aç.\n3. Reklam ve spam yok.\n4. Kişisel bilgi paylaşma.", 5 * 24 * hour),
        )),
        T(6, 2, "Telefonda karanlık tema mı aydınlık mı?", "ayse", mutableListOf(
            p("ayse", "Gece gözüm yoruluyor, sürekli karanlık temaya geçtim. Siz ne kullanıyorsunuz?", 30 * min),
            p("kaan", "Her zaman karanlık. Pil de daha az gidiyor (OLED ekranlarda).", 12 * min),
        )),
    )

    private fun T.summary() = ThreadSummary(
        id = id, categoryId = cat, title = title, author = author,
        createdAt = posts.first().createdAt, replyCount = posts.size - 1,
        lastActivity = posts.last().createdAt, preview = posts.first().body.take(140),
    )

    /** Gerçek ağ hissi için küçük gecikme */
    private suspend fun lag() = delay(250)

    override suspend fun info(): ServerInfo { lag(); return ServerInfo("Demo Forum", threads.size) }

    override suspend fun categories(): List<Category> { lag(); return cats }

    override suspend fun threads(categoryId: Int?): List<ThreadSummary> {
        lag()
        return threads.filter { categoryId == null || it.cat == categoryId }
            .map { it.summary() }
            .sortedByDescending { it.lastActivity }
    }

    override suspend fun thread(id: Int): ThreadDetail {
        lag()
        val t = threads.find { it.id == id } ?: throw IOException("Konu bulunamadı")
        return ThreadDetail(t.summary(), t.posts.toList())
    }

    override suspend fun createThread(title: String, body: String, author: String, categoryId: Int): ThreadSummary {
        lag()
        if (title.length < 3) throw IOException("Başlık en az 3 karakter olmalı")
        if (body.isBlank()) throw IOException("Mesaj boş olamaz")
        val t = T((threads.maxOfOrNull { it.id } ?: 0) + 1, categoryId, title, author,
            mutableListOf(Post(nextPost++, author, body, now)))
        threads.add(t)
        return t.summary()
    }

    override suspend fun reply(threadId: Int, body: String, author: String): Post {
        lag()
        val t = threads.find { it.id == threadId } ?: throw IOException("Konu bulunamadı")
        if (body.isBlank()) throw IOException("Mesaj boş olamaz")
        val post = Post(nextPost++, author, body, now)
        t.posts.add(post)
        return post
    }
}
