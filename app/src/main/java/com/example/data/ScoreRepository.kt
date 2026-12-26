package com.example.data

import com.example.domain.InstrumentSpec
import com.example.domain.MusicalScore
import com.example.domain.ScoreClef
import com.example.domain.ScoreNote
import com.example.domain.ScoreSource
import com.example.domain.TuningPreference
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ScoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder a tus partituras.")

    fun observeScores(userId: String): Flow<List<MusicalScore>> = flow {
        val path = "users/$userId/scores"
        emitAll(
            db.collection("users").document(userId).collection("scores")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MusicalScore::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTuningPreference(userId: String): Flow<TuningPreference?> = flow {
        val path = "users/$userId/preferences/tuning"
        emitAll(
            db.collection("users").document(userId)
                .collection("preferences").document("tuning")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            TuningPreference::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createScore(
        title: String,
        composer: String,
        instrument: InstrumentSpec,
        tempoBpm: Int,
        timeSigNumerator: Int,
        timeSigDenominator: Int,
        keyFifths: Int,
        clef: ScoreClef,
        referenceA4Hz: Double,
        notes: List<ScoreNote>,
        source: ScoreSource,
        audioDurationSec: Double = 0.0
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scores"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifBlank { "Nueva partitura" }.take(120)
            val safeComposer = composer.trim().take(100)
            val safeDen = if (timeSigDenominator in listOf(2, 4, 8, 16)) timeSigDenominator else 4
            val boundedNotes = notes.take(512).map { it.toFirestoreMap() }

            val docRef = db.collection("users").document(uid).collection("scores").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "composer" to safeComposer,
                "instrumentKey" to instrument.key,
                "tempoBpm" to tempoBpm.coerceIn(30, 260),
                "timeSigNumerator" to timeSigNumerator.coerceIn(2, 12),
                "timeSigDenominator" to safeDen,
                "keyFifths" to keyFifths.coerceIn(-7, 7),
                "clef" to clef.name,
                "referenceA4Hz" to referenceA4Hz.coerceIn(415.0, 466.0),
                "notesData" to boundedNotes,
                "source" to source.name,
                "audioDurationSec" to audioDurationSec.coerceIn(0.0, 3600.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateScore(
        scoreId: String,
        title: String? = null,
        composer: String? = null,
        instrument: InstrumentSpec? = null,
        tempoBpm: Int? = null,
        timeSigNumerator: Int? = null,
        timeSigDenominator: Int? = null,
        keyFifths: Int? = null,
        clef: ScoreClef? = null,
        referenceA4Hz: Double? = null,
        notes: List<ScoreNote>? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scores/$scoreId"
        return try {
            val uid = requireUserId()
            require(scoreId.isNotBlank()) { "El identificador de la partitura es obligatorio." }
            val docRef = db.collection("users").document(uid).collection("scores").document(scoreId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            title?.let { updates["title"] = it.trim().ifBlank { "Partitura" }.take(120) }
            composer?.let { updates["composer"] = it.trim().take(100) }
            instrument?.let { updates["instrumentKey"] = it.key }
            tempoBpm?.let { updates["tempoBpm"] = it.coerceIn(30, 260) }
            timeSigNumerator?.let { updates["timeSigNumerator"] = it.coerceIn(2, 12) }
            timeSigDenominator?.let {
                updates["timeSigDenominator"] = if (it in listOf(2, 4, 8, 16)) it else 4
            }
            keyFifths?.let { updates["keyFifths"] = it.coerceIn(-7, 7) }
            clef?.let { updates["clef"] = it.name }
            referenceA4Hz?.let { updates["referenceA4Hz"] = it.coerceIn(415.0, 466.0) }
            notes?.let { list -> updates["notesData"] = list.take(512).map { it.toFirestoreMap() } }

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScore(scoreId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scores/$scoreId"
        return try {
            val uid = requireUserId()
            require(scoreId.isNotBlank()) { "ID inválido." }
            val docRef = db.collection("users").document(uid).collection("scores").document(scoreId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveTuningPreference(
        defaultInstrument: InstrumentSpec,
        referenceA4Hz: Double
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/tuning"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("preferences").document("tuning")
            docPath = docRef.path
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "defaultInstrumentKey" to defaultInstrument.key,
                        "referenceA4Hz" to referenceA4Hz.coerceIn(415.0, 466.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "defaultInstrumentKey" to defaultInstrument.key,
                        "referenceA4Hz" to referenceA4Hz.coerceIn(415.0, 466.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
