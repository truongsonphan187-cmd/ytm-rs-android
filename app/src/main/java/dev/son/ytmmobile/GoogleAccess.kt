package dev.son.ytmmobile

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.*

class GoogleAccess(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("youtube",0)
    private val auth by lazy { Identity.getAuthorizationClient(getApplication<Application>()) }
    var profile by mutableStateOf<MusicProfile?>(null)
        private set
    var message by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    var prompt by mutableStateOf<IntentSenderRequest?>(null)
        private set
    private var epoch = 0
    private var waiting = false
    private var job: Job? = null
    private var silent = false

    fun restore() {
        if (profile == null && prefs.contains("channel") && epoch == 0) start(true)
    }

    fun start(quiet: Boolean = false) {
        if (busy) return
        val app = getApplication<Application>()
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(app) != ConnectionResult.SUCCESS) {
            fail("Cần Dịch vụ Google Play để kết nối. Bạn vẫn có thể nghe ở chế độ khách.")
            return
        }
        val turn = ++epoch
        busy = true
        message = ""
        silent = quiet
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(YouTubeAccount.SCOPE))).build()
        auth.authorize(request).addOnSuccessListener { result ->
            if (turn != epoch) return@addOnSuccessListener
            if (result.hasResolution()) {
                val intent = result.pendingIntent
                if (silent || intent == null) fail("Hãy kết nối lại để xem nhạc đã thích.")
                else prompt = IntentSenderRequest.Builder(intent.intentSender).build()
            } else granted(result)
        }.addOnFailureListener { if (turn == epoch) apiError(it) }
    }

    fun launching() { prompt = null; waiting = true }

    fun result(code: Int, data: Intent?) {
        if (!waiting) return
        waiting = false
        if (code != Activity.RESULT_OK || data == null) {
            fail("Đã hủy kết nối. Vẫn có thể nghe nhạc ở chế độ khách.")
            return
        }
        try { granted(auth.getAuthorizationResultFromIntent(data)) }
        catch (e: ApiException) { apiError(e) }
    }

    private fun granted(result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank() || YouTubeAccount.SCOPE !in result.grantedScopes) {
            fail("Bạn chưa cấp quyền đọc YouTube.")
            return
        }
        job = viewModelScope.launch {
            try {
                val expected = if (silent) prefs.getString("channel",null) else profile?.channelId
                val loaded = withContext(Dispatchers.IO) { YouTubeAccount.read(token,expected) }
                prefs.edit { putString("channel",loaded.channelId) }
                profile = loaded
                YouTubeAccount.use(loaded)
                busy = false
            } catch (e: CancellationException) { throw e }
            catch (_: ChannelChanged) {
                fail("Kênh YouTube đã thay đổi. Hãy ngắt kết nối và chọn lại tài khoản.")
            }
            catch (e: GoogleFailure) {
                if (e.code == 401) auth.clearToken(ClearTokenRequest.builder().setToken(token).build())
                fail(e.explanation)
            } catch (_: Exception) { fail("Chưa đọc được kênh YouTube. Kiểm tra mạng và thử lại.") }
        }
    }

    private fun apiError(e: Exception) = fail(when ((e as? ApiException)?.statusCode) {
        10 -> "Google chưa nhận diện chữ ký ứng dụng. Cần kiểm tra cấu hình OAuth."
        7 -> "Không kết nối được Google. Kiểm tra mạng rồi thử lại."
        else -> "Chưa kết nối được Google. Kiểm tra tài khoản và quyền truy cập thử nghiệm."
    })

    private fun fail(text: String) { busy=false; message=text }

    fun disconnect() {
        epoch++
        job?.cancel()
        waiting=false
        prompt=null
        profile=null
        YouTubeAccount.use(null)
        prefs.edit { remove("channel") }
        busy=false
        message=""
    }
    override fun onCleared() { epoch++; job?.cancel() }
}
