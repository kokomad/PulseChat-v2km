package com.pulsechat.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.pulsechat.app.model.ChatMessage
import com.pulsechat.app.model.ChatRoom
import com.pulsechat.app.model.MessagePriority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class PulseRepository {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    val currentUser: FirebaseUser? get() = auth.currentUser

    // ---------- المصادقة ----------

    fun authState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signIn(email: String, password: String) {
        val res = auth.signInWithEmailAndPassword(email, password).await()
        res.user?.let { saveProfile(it, it.displayName) }
    }

    suspend fun register(name: String, email: String, password: String) {
        val res = auth.createUserWithEmailAndPassword(email, password).await()
        val user = res.user ?: return
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        saveProfile(user, name)
    }

    suspend fun signInWithGoogle(idToken: String) {
        val res = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        res.user?.let { saveProfile(it, it.displayName) }
    }

    suspend fun resetPassword(email: String) {
        auth.sendPasswordResetEmail(email).await()
    }

    fun signOut() = auth.signOut()

    private fun saveProfile(user: FirebaseUser, name: String?) {
        val data = hashMapOf<String, Any?>(
            "name" to (name ?: user.email?.substringBefore("@") ?: ""),
            "email" to user.email
        )
        // بدون انتظار: يُزامَن تلقائياً عند توفر الاتصال
        db.collection("users").document(user.uid).set(data)
    }

    // ---------- الغرف ----------

    fun roomsFlow(uid: String): Flow<List<ChatRoom>> = callbackFlow {
        val reg = db.collection("rooms")
            .whereArrayContains("members", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.mapNotNull { it.toRoom() }.orEmpty())
            }
        awaitClose { reg.remove() }
    }

    suspend fun createRoom(title: String, ephemeral: Boolean, uid: String): String {
        val ref = db.collection("rooms").document()
        val data = hashMapOf<String, Any?>(
            "title" to title,
            "ephemeral" to ephemeral,
            "expiresAt" to if (ephemeral) System.currentTimeMillis() + ROOM_TTL_MS else null,
            "ownerId" to uid,
            "members" to listOf(uid),
            "code" to generateCode(),
            "createdAt" to FieldValue.serverTimestamp()
        )
        ref.set(data).await()
        return ref.id
    }

    /** يرجع true عند النجاح، false إذا لم توجد غرفة بهذا الكود. */
    suspend fun joinByCode(code: String, uid: String): Boolean {
        val snap = db.collection("rooms")
            .whereEqualTo("code", code.trim().uppercase())
            .limit(1)
            .get()
            .await()
        val doc = snap.documents.firstOrNull() ?: return false
        doc.reference.update("members", FieldValue.arrayUnion(uid)).await()
        return true
    }

    suspend fun leaveRoom(roomId: String, uid: String) {
        db.collection("rooms").document(roomId)
            .update("members", FieldValue.arrayRemove(uid))
            .await()
    }

    // ---------- الرسائل ----------

    private fun messagesRef(roomId: String) =
        db.collection("rooms").document(roomId).collection("messages")

    fun messagesFlow(roomId: String): Flow<List<ChatMessage>> = callbackFlow {
        val reg = messagesRef(roomId)
            .orderBy("createdAt")
            .limitToLast(300)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.mapNotNull { it.toMessage() }.orEmpty())
            }
        awaitClose { reg.remove() }
    }

    fun latestMessageFlow(roomId: String): Flow<ChatMessage?> = callbackFlow {
        val reg = messagesRef(roomId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.firstOrNull()?.toMessage())
            }
        awaitClose { reg.remove() }
    }

    fun sendMessage(
        roomId: String,
        uid: String,
        senderName: String,
        text: String,
        priority: MessagePriority,
        onError: (Throwable) -> Unit
    ) {
        val data = hashMapOf<String, Any?>(
            "senderId" to uid,
            "senderName" to senderName,
            "text" to text,
            "priority" to priority.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "expiresAt" to if (priority == MessagePriority.CONTEXT) {
                System.currentTimeMillis() + CONTEXT_TTL_MS
            } else null
        )
        messagesRef(roomId).add(data).addOnFailureListener { onError(it) }
    }

    // ---------- أدوات ----------

    private fun generateCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    private fun DocumentSnapshot.toRoom(): ChatRoom? {
        val title = getString("title") ?: return null
        return ChatRoom(
            id = id,
            title = title,
            isEphemeral = getBoolean("ephemeral") == true,
            expiresAt = getLong("expiresAt"),
            ownerId = getString("ownerId").orEmpty(),
            code = getString("code").orEmpty(),
            members = (get("members") as? List<*>)?.filterIsInstance<String>().orEmpty()
        )
    }

    private fun DocumentSnapshot.toMessage(): ChatMessage? {
        val text = getString("text") ?: return null
        val priority = runCatching { MessagePriority.valueOf(getString("priority").orEmpty()) }
            .getOrDefault(MessagePriority.NORMAL)
        val created = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: System.currentTimeMillis()
        return ChatMessage(
            id = id,
            senderId = getString("senderId").orEmpty(),
            sender = getString("senderName").orEmpty(),
            text = text,
            priority = priority,
            createdAt = created,
            expiresAt = getLong("expiresAt")
        )
    }

    companion object {
        const val ROOM_TTL_MS = 24L * 60 * 60 * 1000
        const val CONTEXT_TTL_MS = 10L * 60 * 1000
    }
}
