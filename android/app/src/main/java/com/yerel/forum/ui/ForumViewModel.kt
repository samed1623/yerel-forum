package com.yerel.forum.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yerel.forum.data.AppSettings
import com.yerel.forum.data.Category
import com.yerel.forum.data.DemoBackend
import com.yerel.forum.data.ForumApi
import com.yerel.forum.data.ForumBackend
import com.yerel.forum.data.ServerInfo
import com.yerel.forum.data.SettingsStore
import com.yerel.forum.data.ThreadDetail
import com.yerel.forum.data.ThreadSummary
import com.yerel.forum.data.UpdateInfo
import com.yerel.forum.data.Updater
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class Thread(val id: Int) : Screen
    data object NewThread : Screen
    data object Settings : Screen
}

data class HomeState(
    val info: ServerInfo? = null,
    val categories: List<Category> = emptyList(),
    val threads: List<ThreadSummary> = emptyList(),
    val selectedCategory: Int? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class DetailState(
    val detail: ThreadDetail? = null,
    val loading: Boolean = false,
    val sending: Boolean = false,
    val error: String? = null,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val apk: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

sealed interface TestResult {
    data object Running : TestResult
    data class Ok(val info: ServerInfo, val url: String) : TestResult
    data class Fail(val message: String, val url: String) : TestResult
}

class ForumViewModel(app: Application) : AndroidViewModel(app) {

    private val store = SettingsStore(app)

    /** null = ayarlar diskten henüz okunmadı */
    val settings = store.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---- basit gezinme ----
    private val backStack = mutableStateListOf<Screen>()
    var screen by mutableStateOf<Screen>(Screen.Home); private set
    val canGoBack get() = backStack.isNotEmpty()

    fun go(to: Screen) { backStack.add(screen); screen = to; onEnter(to) }
    fun back() { if (backStack.isNotEmpty()) { screen = backStack.removeAt(backStack.lastIndex); onEnter(screen) } }

    fun resetTo(to: Screen) { backStack.clear(); screen = to; onEnter(to) }

    private fun onEnter(s: Screen) {
        when (s) {
            is Screen.Thread -> loadThread(s.id)
            Screen.Home -> refreshHome()
            else -> Unit
        }
    }

    var home by mutableStateOf(HomeState()); private set
    var detail by mutableStateOf(DetailState()); private set
    var test by mutableStateOf<TestResult?>(null); private set
    var update by mutableStateOf<UpdateState>(UpdateState.Idle); private set

    /** Adres yoksa demo (sahte) veriler, varsa gerçek sunucu. */
    private val demo = DemoBackend()
    val isDemo get() = settings.value?.isConfigured != true
    private fun api(): ForumBackend? {
        val s = settings.value ?: return null
        return if (s.isConfigured) ForumApi(s.baseUrl) else demo
    }

    init {
        checkUpdate(silent = true)

        // Adres değişince ana sayfayı baştan yükle (boş adres = demo modu).
        viewModelScope.launch {
            settings.filterNotNull().map { it.baseUrl }.distinctUntilChanged().collect {
                home = HomeState()
                detail = DetailState()
                refreshHome()
            }
        }
    }

    fun refreshHome() {
        val api = api() ?: return
        home = home.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                // coroutineScope: paralel isteklerden biri hata verirse hata burada yakalanır,
                // dışarı kaçıp uygulamayı çökertmez.
                val cat = home.selectedCategory
                val (info, cats, threads) = coroutineScope {
                    val info = async { api.info() }
                    val cats = async { api.categories() }
                    val threads = async { api.threads(cat) }
                    Triple(info.await(), cats.await(), threads.await())
                }
                home = home.copy(info = info, categories = cats, threads = threads, loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                home = home.copy(loading = false, error = e.niceMessage())
            }
        }
    }

    fun selectCategory(id: Int?) {
        home = home.copy(selectedCategory = if (home.selectedCategory == id) null else id)
        refreshHome()
    }

    fun loadThread(id: Int) {
        val api = api() ?: return
        detail = DetailState(detail = detail.detail?.takeIf { it.thread.id == id }, loading = true)
        viewModelScope.launch {
            detail = try {
                detail.copy(detail = api.thread(id), loading = false)
            } catch (e: Exception) {
                detail.copy(loading = false, error = e.niceMessage())
            }
        }
    }

    fun reply(text: String, onDone: () -> Unit) {
        val api = api() ?: return
        val d = detail.detail ?: return
        val author = settings.value?.author ?: "Anonim"
        detail = detail.copy(sending = true, error = null)
        viewModelScope.launch {
            try {
                val post = api.reply(d.thread.id, text, author)
                detail = detail.copy(sending = false, detail = d.copy(posts = d.posts + post))
                onDone()
            } catch (e: Exception) {
                detail = detail.copy(sending = false, error = e.niceMessage())
            }
        }
    }

    var creating by mutableStateOf(false); private set
    var createError by mutableStateOf<String?>(null); private set

    fun createThread(title: String, body: String, categoryId: Int) {
        val api = api() ?: return
        val author = settings.value?.author ?: "Anonim"
        creating = true; createError = null
        viewModelScope.launch {
            try {
                val t = api.createThread(title, body, author, categoryId)
                creating = false
                screen = Screen.Thread(t.id)  // "Yeni konu" ekranının yerine geç
                loadThread(t.id)
            } catch (e: Exception) {
                creating = false; createError = e.niceMessage()
            }
        }
    }

    /** Ayarları kaydet ve sunucuya bağlantıyı dene. */
    fun saveAndTest(s: AppSettings) {
        test = TestResult.Running
        viewModelScope.launch {
            store.save(s)
            test = try {
                TestResult.Ok(ForumApi(s.baseUrl).info(), s.baseUrl)
            } catch (e: Exception) {
                TestResult.Fail(e.niceMessage(), s.baseUrl)
            }
        }
    }

    fun clearTest() { test = null }

    // ---- Uygulama içi güncelleme ----

    fun checkUpdate(silent: Boolean = false) {
        if (update is UpdateState.Downloading || update is UpdateState.Checking) return
        if (!silent) update = UpdateState.Checking
        viewModelScope.launch {
            update = try {
                Updater.check()?.let { UpdateState.Available(it) } ?: if (silent) UpdateState.Idle else UpdateState.UpToDate
            } catch (e: Exception) {
                if (silent) UpdateState.Idle else UpdateState.Error(e.niceMessage())
            }
        }
    }

    /** İndir → (gerekirse izin iste) → sistem kurulum ekranını aç */
    fun installUpdate() {
        val ctx = getApplication<Application>()
        when (val u = update) {
            is UpdateState.Available -> viewModelScope.launch {
                update = UpdateState.Downloading(u.info, 0f)
                update = try {
                    val apk = Updater.download(ctx, u.info) { p -> update = UpdateState.Downloading(u.info, p) }
                    UpdateState.Ready(u.info, apk)
                } catch (e: Exception) {
                    UpdateState.Error(e.niceMessage())
                }
                installUpdate()
            }
            is UpdateState.Ready -> {
                if (Updater.canInstall(ctx)) Updater.install(ctx, u.apk)
                else Updater.openInstallPermission(ctx) // izin verip dönünce "Kur"a tekrar basılır
            }
            else -> Unit
        }
    }

    /** Sunucu adresini sil → demo moduna dön */
    fun useDemo() {
        val s = settings.value ?: return
        test = null
        viewModelScope.launch { store.save(s.copy(address = "")) }
        resetTo(Screen.Home)
    }

    fun saveQuiet(s: AppSettings) { viewModelScope.launch { store.save(s) } }
}

private fun Exception.niceMessage(): String = when (this) {
    is java.net.UnknownHostException -> "Domain bulunamadı. Adresi kontrol et."
    is java.net.ConnectException -> "Sunucuya bağlanılamadı. Sunucu açık mı, aynı Wi-Fi'da mısın?"
    is java.net.SocketTimeoutException -> "Sunucu yanıt vermedi (zaman aşımı)."
    is javax.net.ssl.SSLException -> "HTTPS hatası. Sunucu HTTPS desteklemiyorsa ayarlardan kapat."
    is java.net.MalformedURLException -> "Adres geçersiz."
    is org.json.JSONException -> "Bu adres bir Yerel Forum sunucusu gibi görünmüyor."
    is java.io.IOException -> if (message?.contains("404") == true)
        "Bu adreste Yerel Forum sunucusu yok (404). Adresi ve portu kontrol et." else message ?: "Bağlantı hatası"
    else -> message ?: "Bilinmeyen hata"
}
