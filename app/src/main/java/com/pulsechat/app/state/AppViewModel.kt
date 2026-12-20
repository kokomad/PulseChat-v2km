package com.pulsechat.app.state

import android.app.Application
import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import com.pulsechat.app.data.GOOGLE_NOT_CONFIGURED
import com.pulsechat.app.data.PulseRepository
import com.pulsechat.app.model.ChatMessage
import com.pulsechat.app.model.ChatRoom
import com.pulsechat.app.model.MessagePriority
import com.pulsechat.app.ui.PulsePalette
import com.pulsechat.app.util.NotificationHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = PulseRepository()
    private val prefs = app.getSharedPreferences("pulsechat", Context.MODE_PRIVATE)
    private val startTime = System.currentTimeMillis()

    private val _user = MutableStateFlow(repo.currentUser)
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()
    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _palette = MutableStateFlow(
        runCatching { PulsePalette.valueOf(prefs.getString("palette", "AMBER").orEmpty()) }
            .getOrDefault(PulsePalette.AMBER)
    )
    val palette: StateFlow<PulsePalette> = _palette.asStateFlow()

    private val _focusRooms = MutableStateFlow(prefs.getStringSet("focus", emptySet()).orEmpty().toSet())
    val focusRooms: StateFlow<Set<String>> = _focusRooms.asStateFlow()

    private val _rooms = MutableStateFlow<List<ChatRoom>>(emptyList())
    val rooms: StateFlow<List<ChatRoom>> = _rooms.asStateFlow()

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    val selectedRoomId: StateFlow<String?> = _selectedRoomId.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    private val watchers = mutableMapOf<String, Job>()
    private val notified = mutableSetOf<String>()

    init {
        viewModelScope.launch { repo.authState().collect { _user.value = it } }

        viewModelScope.launch {
            _user.map { it?.uid }.distinctUntilChanged().flatMapLatest { uid ->
                if (uid == null) flowOf<List<ChatRoom>>(emptyList())
                else repo.roomsFlow(uid).catch { e ->
                    _message.value = errorText(e)
                    emit(emptyList())
                }
            }.collect { list ->
                _rooms.value = list
                syncWatchers(list)
            }
        }

        viewModelScope.launch {
            _selectedRoomId.flatMapLatest { id ->
                if (id == null) flowOf<List<ChatMessage>>(emptyList())
                else repo.messagesFlow(id).catch { e ->
                    _message.value = errorText(e)
                    emit(emptyList())
                }
            }.collect { _messages.value = it }
        }

        viewModelScope.launch {
            while (true) {
                _now.value = System.currentTimeMillis()
                delay(30_000)
            }
        }
    }

    // ---------- المصادقة ----------

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _authError.value = "أدخل البريد الإلكتروني وكلمة المرور"
            return
        }
        runAuth { repo.signIn(email.trim(), password) }
    }

    fun register(name: String, email: String, password: String) {
        when {
            name.isBlank() -> _authError.value = "أدخل اسمك"
            email.isBlank() -> _authError.value = "أدخل البريد الإلكتروني"
            password.length < 6 -> _authError.value = "كلمة المرور يجب ألا تقل عن 6 أحرف"
            else -> runAuth { repo.register(name.trim(), email.trim(), password) }
        }
    }

    fun resetPassword(email: String) {
        if (email.isBlank()) {
            _authError.value = "أدخل بريدك الإلكتروني أولاً ثم اضغط «نسيت كلمة المرور»"
            return
        }
        runAuth {
            repo.resetPassword(email.trim())
            _message.value = "تم إرسال رابط إعادة تعيين كلمة المرور إلى بريدك"
        }
    }

    fun beginAuth() {
        _authBusy.value = true
        _authError.value = null
        _message.value = null
    }

    fun onGoogleResult(result: Result<String>) {
        result.fold(
            onSuccess = { token -> runAuth { repo.signInWithGoogle(token) } },
            onFailure = { e ->
                _authBusy.value = false
                _authError.value = when (e) {
                    is GetCredentialCancellationException -> null
                    is NoCredentialException -> "لا يوجد حساب Google على هذا الجهاز. أضف حساباً من إعدادات الهاتف."
                    is IllegalStateException ->
                        if (e.message == GOOGLE_NOT_CONFIGURED)
                            "تسجيل Google غير مفعّل بعد في مشروع Firebase (راجع README)"
                        else e.message
                    else -> e.message ?: "تعذّر تسجيل الدخول بحساب Google"
                }
            }
        )
    }

    private fun runAuth(block: suspend () -> Unit) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _authError.value = errorText(e)
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun signOut() {
        _selectedRoomId.value = null
        repo.signOut()
    }

    // ---------- الإعدادات ----------

    fun setPalette(p: PulsePalette) {
        _palette.value = p
        prefs.edit().putString("palette", p.name).apply()
    }

    fun toggleFocusMode(roomId: String) {
        val updated = _focusRooms.value.toMutableSet().also {
            if (!it.add(roomId)) it.remove(roomId)
        }
        _focusRooms.value = updated
        prefs.edit().putStringSet("focus", updated).apply()
    }

    fun clearMessage() {
        _message.value = null
    }

    fun displayName(): String {
        val u = _user.value ?: return "مستخدم"
        return u.displayName?.takeIf { it.isNotBlank() }
            ?: u.email?.substringBefore("@")
            ?: "مستخدم"
    }

    // ---------- الغرف والرسائل ----------

    fun selectRoom(roomId: String?) {
        _selectedRoomId.value = roomId
    }

    fun createRoom(title: String, ephemeral: Boolean) {
        val u = _user.value ?: return
        if (title.isBlank()) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val id = withTimeoutOrNull(15_000) { repo.createRoom(title.trim(), ephemeral, u.uid) }
                _message.value = if (id == null) "تعذّر إنشاء الغرفة، تحقق من الاتصال" else "تم إنشاء الغرفة"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = errorText(e)
            } finally {
                _busy.value = false
            }
        }
    }

    fun joinRoom(code: String) {
        val u = _user.value ?: return
        if (code.isBlank()) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val ok = withTimeoutOrNull(15_000) { repo.joinByCode(code, u.uid) }
                _message.value = when (ok) {
                    null -> "تعذّر الانضمام، تحقق من الاتصال"
                    true -> "تم الانضمام إلى الغرفة"
                    false -> "لا توجد غرفة بهذا الكود"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = errorText(e)
            } finally {
                _busy.value = false
            }
        }
    }

    fun leaveRoom(roomId: String) {
        val u = _user.value ?: return
        viewModelScope.launch {
            try {
                withTimeoutOrNull(15_000) { repo.leaveRoom(roomId, u.uid) }
                _selectedRoomId.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = errorText(e)
            }
        }
    }

    fun sendMessage(text: String, priority: MessagePriority) {
        val trimmed = text.trim()
        val roomId = _selectedRoomId.value ?: return
        val u = _user.value ?: return
        if (trimmed.isEmpty()) return
        repo.sendMessage(roomId, u.uid, displayName(), trimmed, priority) {
            _message.value = errorText(it)
        }
    }

    // ---------- الإشعارات ----------

    private fun syncWatchers(list: List<ChatRoom>) {
        val ids = list.map { it.id }.toSet()
        watchers.keys.filter { it !in ids }.forEach { watchers.remove(it)?.cancel() }
        list.forEach { room ->
            if (room.id !in watchers) {
                watchers[room.id] = viewModelScope.launch {
                    repo.latestMessageFlow(room.id)
                        .catch { /* تجاهل أخطاء المراقبة */ }
                        .collect { m -> if (m != null) onIncoming(room.id, m) }
                }
            }
        }
    }

    private fun onIncoming(roomId: String, m: ChatMessage) {
        val me = _user.value?.uid ?: return
        if (m.senderId == me || m.createdAt < startTime) return
        if (m.expiresAt != null && m.expiresAt < System.currentTimeMillis()) return
        if (!notified.add(m.id)) return

        val room = _rooms.value.firstOrNull { it.id == roomId } ?: return
        val muted = roomId in _focusRooms.value
        val isOpen = roomId == _selectedRoomId.value
        val urgent = m.priority == MessagePriority.URGENT
        if (urgent || (!muted && !isOpen)) {
            NotificationHelper.show(getApplication(), room.title, "${m.sender}: ${m.text}", urgent)
        }
    }

    // ---------- أخطاء ----------

    private fun errorText(e: Throwable): String = when (e) {
        is FirebaseNetworkException -> "لا يوجد اتصال بالإنترنت"
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_INVALID_EMAIL" -> "صيغة البريد الإلكتروني غير صحيحة"
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "البريد أو كلمة المرور غير صحيحة"
            "ERROR_USER_NOT_FOUND" -> "لا يوجد حساب بهذا البريد"
            "ERROR_EMAIL_ALREADY_IN_USE" -> "هذا البريد مسجّل مسبقاً، سجّل الدخول بدلاً من ذلك"
            "ERROR_WEAK_PASSWORD" -> "كلمة المرور ضعيفة"
            "ERROR_USER_DISABLED" -> "هذا الحساب معطّل"
            "ERROR_OPERATION_NOT_ALLOWED" -> "طريقة تسجيل الدخول غير مفعّلة في Firebase"
            "ERROR_TOO_MANY_REQUESTS" -> "محاولات كثيرة، حاول لاحقاً"
            else -> "تعذّرت العملية (${e.errorCode})"
        }
        is FirebaseFirestoreException ->
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                "ليست لديك صلاحية لهذا الإجراء (تحقق من قواعد Firestore)"
            else "خطأ في الاتصال بقاعدة البيانات"
        else -> e.message ?: "حدث خطأ غير متوقع"
    }
}
