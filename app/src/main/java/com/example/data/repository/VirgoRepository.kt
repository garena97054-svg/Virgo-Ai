package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AssistantMemory
import com.example.data.model.AssistantNote
import com.example.data.model.AssistantReminder
import com.example.data.model.AutomationRoutine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.UserProfile
import com.example.data.model.VoiceCommandLog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VirgoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before syncing data.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.logFirestoreErrors(op: OperationType, path: String, uid: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // region User Profile
    suspend fun ensureUserProfile(
        uid: String,
        displayName: String,
        preferredLanguage: String,
        personalityTone: String,
        memoryEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Friend" }.take(100)
                userDoc(uid).set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "preferredLanguage" to preferredLanguage,
                        "personalityTone" to personalityTone,
                        "memoryEnabled" to memoryEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfilePreferences(
        uid: String,
        preferredLanguage: String,
        personalityTone: String,
        memoryEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            userDoc(uid).update(
                mapOf(
                    "preferredLanguage" to preferredLanguage,
                    "personalityTone" to personalityTone,
                    "memoryEnabled" to memoryEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
    // endregion

    // region Chat Sessions & Messages
    fun observeChatSessions(uid: String): Flow<List<ChatSession>> = flow {
        val path = "users/$uid/chat_sessions"
        emitAll(
            userDoc(uid).collection("chat_sessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ChatSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeMessages(uid: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$uid/chat_sessions/$sessionId/messages"
        emitAll(
            userDoc(uid).collection("chat_sessions").document(sessionId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun createChatSession(uid: String, title: String): Result<String> {
        val col = userDoc(uid).collection("chat_sessions")
        val docRef = col.document()
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val safeTitle = title.trim().ifBlank { "New Conversation" }.take(120)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "lastMessagePreview" to "",
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addChatMessage(
        uid: String,
        sessionId: String,
        role: String,
        content: String,
        inputSource: String,
        currentCount: Long,
        updateTitleIfFirst: Boolean = false
    ): Result<String> {
        val sessionRef = userDoc(uid).collection("chat_sessions").document(sessionId)
        val msgRef = sessionRef.collection("messages").document()
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val safeContent = content.trim().take(16000)
            require(safeContent.isNotEmpty()) { "Message content cannot be empty." }
            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "sessionId" to sessionId,
                    "role" to if (role == "model") "model" else "user",
                    "content" to safeContent,
                    "inputSource" to if (inputSource == "voice") "voice" else "text",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val updateMap = mutableMapOf<String, Any>(
                "lastMessagePreview" to safeContent.replace("\n", " ").take(280),
                "messageCount" to (currentCount + 1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updateTitleIfFirst && role == "user") {
                updateMap["title"] = safeContent.replace("\n", " ").take(48).ifBlank { "Conversation" }
            }
            sessionRef.update(updateMap).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun editChatMessage(
        uid: String,
        sessionId: String,
        messageId: String,
        newContent: String
    ): Result<Unit> {
        val msgRef = userDoc(uid).collection("chat_sessions").document(sessionId)
            .collection("messages").document(messageId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val safe = newContent.trim().take(16000)
            require(safe.isNotEmpty()) { "Message cannot be empty." }
            msgRef.update(mapOf("content" to safe)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatSession(uid: String, sessionId: String): Result<Unit> {
        val sessionRef = userDoc(uid).collection("chat_sessions").document(sessionId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val msgs = sessionRef.collection("messages").get().await()
            for (doc in msgs.documents) {
                doc.reference.delete().await()
            }
            sessionRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, sessionRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearSessionMessages(uid: String, sessionId: String): Result<Unit> {
        val sessionRef = userDoc(uid).collection("chat_sessions").document(sessionId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val msgs = sessionRef.collection("messages").get().await()
            for (doc in msgs.documents) {
                doc.reference.delete().await()
            }
            sessionRef.update(
                mapOf(
                    "lastMessagePreview" to "",
                    "messageCount" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, sessionRef.path)
            Result.failure(e)
        }
    }
    // endregion

    // region AI Memories
    fun observeMemories(uid: String): Flow<List<AssistantMemory>> = flow {
        val path = "users/$uid/memories"
        emitAll(
            userDoc(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AssistantMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun upsertMemory(
        uid: String,
        memoryId: String?,
        category: String,
        key: String,
        value: String,
        approved: Boolean
    ): Result<Unit> {
        val safeKey = key.trim().take(80)
        val safeVal = value.trim().take(500)
        val safeCat = if (category in listOf("preference", "language", "command", "personal", "general")) category else "general"
        val col = userDoc(uid).collection("memories")
        val docRef = if (memoryId.isNullOrBlank()) col.document() else col.document(memoryId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            require(safeKey.isNotEmpty() && safeVal.isNotEmpty()) { "Memory key and value are required." }
            if (memoryId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "category" to safeCat,
                        "key" to safeKey,
                        "value" to safeVal,
                        "approved" to approved,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "category" to safeCat,
                        "key" to safeKey,
                        "value" to safeVal,
                        "approved" to approved,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(uid: String, memoryId: String): Result<Unit> {
        val docRef = userDoc(uid).collection("memories").document(memoryId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
    // endregion

    // region Automation Routines
    fun observeRoutines(uid: String): Flow<List<AutomationRoutine>> = flow {
        val path = "users/$uid/routines"
        emitAll(
            userDoc(uid).collection("routines")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AutomationRoutine::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveRoutine(
        uid: String,
        routineId: String?,
        name: String,
        description: String,
        triggerType: String,
        triggerValue: String,
        actions: List<String>,
        requiredPermissions: List<String>,
        enabled: Boolean
    ): Result<Unit> {
        val safeName = name.trim().take(80)
        val safeDesc = description.trim().take(300)
        val safeTrigger = if (triggerType in listOf("voice", "schedule", "manual", "shortcut")) triggerType else "manual"
        val safeVal = triggerValue.trim().take(120)
        val safeActions = actions.take(12)
        val safePerms = requiredPermissions.take(10)
        val col = userDoc(uid).collection("routines")
        val docRef = if (routineId.isNullOrBlank()) col.document() else col.document(routineId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            require(safeName.isNotEmpty()) { "Routine name is required." }
            if (routineId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "description" to safeDesc,
                        "triggerType" to safeTrigger,
                        "triggerValue" to safeVal,
                        "actions" to safeActions,
                        "requiredPermissions" to safePerms,
                        "enabled" to enabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "description" to safeDesc,
                        "triggerType" to safeTrigger,
                        "triggerValue" to safeVal,
                        "actions" to safeActions,
                        "requiredPermissions" to safePerms,
                        "enabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleRoutine(uid: String, routineId: String, enabled: Boolean): Result<Unit> {
        val docRef = userDoc(uid).collection("routines").document(routineId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoutine(uid: String, routineId: String): Result<Unit> {
        val docRef = userDoc(uid).collection("routines").document(routineId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
    // endregion

    // region Notes
    fun observeNotes(uid: String): Flow<List<AssistantNote>> = flow {
        val path = "users/$uid/notes"
        emitAll(
            userDoc(uid).collection("notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AssistantNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveNote(uid: String, noteId: String?, title: String, body: String, source: String): Result<Unit> {
        val safeTitle = title.trim().ifBlank { "Quick Note" }.take(120)
        val safeBody = body.trim().take(8000)
        val safeSource = if (source == "voice") "voice" else "text"
        val col = userDoc(uid).collection("notes")
        val docRef = if (noteId.isNullOrBlank()) col.document() else col.document(noteId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            if (noteId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "body" to safeBody,
                        "source" to safeSource,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "body" to safeBody,
                        "source" to safeSource,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(uid: String, noteId: String): Result<Unit> {
        val docRef = userDoc(uid).collection("notes").document(noteId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
    // endregion

    // region Reminders
    fun observeReminders(uid: String): Flow<List<AssistantReminder>> = flow {
        val path = "users/$uid/reminders"
        emitAll(
            userDoc(uid).collection("reminders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AssistantReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun addReminder(uid: String, title: String, dueTimeText: String): Result<Unit> {
        val docRef = userDoc(uid).collection("reminders").document()
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            val safeTitle = title.trim().take(160)
            require(safeTitle.isNotEmpty()) { "Reminder title is required." }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "dueTimeText" to dueTimeText.trim().take(80),
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReminder(uid: String, reminderId: String, completed: Boolean): Result<Unit> {
        val docRef = userDoc(uid).collection("reminders").document(reminderId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(uid: String, reminderId: String): Result<Unit> {
        val docRef = userDoc(uid).collection("reminders").document(reminderId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
    // endregion

    // region Voice Command History
    fun observeVoiceCommands(uid: String): Flow<List<VoiceCommandLog>> = flow {
        val path = "users/$uid/voice_commands"
        emitAll(
            userDoc(uid).collection("voice_commands")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { it.toObjects(VoiceCommandLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun logVoiceCommand(
        uid: String,
        transcript: String,
        intent: String,
        actionResult: String,
        succeeded: Boolean
    ): Result<Unit> {
        val docRef = userDoc(uid).collection("voice_commands").document()
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "transcript" to transcript.trim().ifBlank { "(empty)" }.take(500),
                    "intent" to intent.trim().ifBlank { "GENERAL" }.take(80),
                    "actionResult" to actionResult.trim().take(300),
                    "succeeded" to succeeded,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteVoiceCommand(uid: String, commandId: String): Result<Unit> {
        val docRef = userDoc(uid).collection("voice_commands").document(commandId)
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Account changed; refusing cross-user write." }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
    // endregion
}
