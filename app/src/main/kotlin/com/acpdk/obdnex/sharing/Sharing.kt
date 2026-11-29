package com.acpdk.obdnex.sharing

import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.acpdk.obdnex.BuildConfig
import com.acpdk.obdnex.core.CONSENT_VERSION
import com.acpdk.obdnex.core.Client
import com.acpdk.obdnex.core.FuelType
import com.acpdk.obdnex.core.Knowledge
import com.acpdk.obdnex.core.MAX_BATCH
import com.acpdk.obdnex.core.Report
import com.acpdk.obdnex.core.SHARE_JSON
import com.acpdk.obdnex.core.VehicleGroup
import com.acpdk.obdnex.core.batch
import com.acpdk.obdnex.data.History
import com.acpdk.obdnex.data.HistoryDatabase
import com.acpdk.obdnex.data.Pending
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class Sharing(private val context: Context, private val history: History, private val scope: CoroutineScope) {

    private val preferences = context.getSharedPreferences("sharing", Context.MODE_PRIVATE)
    private val outbox = HistoryDatabase.get(context).outbox()
    private val knowledgeFile = File(context.filesDir, "knowledge.json")
    private val lastFile = File(context.filesDir, "last-batch.json")
    private val _enabled = MutableStateFlow(preferences.getBoolean(ENABLED, false))
    private val _traces = MutableStateFlow(preferences.getBoolean(TRACES, false))
    private val _knowledge = MutableStateFlow<Knowledge?>(null)
    private val _invite = MutableStateFlow(false)
    private val lock = Mutex()

    val available = BuildConfig.SERVER.isNotBlank()
    val enabled = _enabled.asStateFlow()
    val traces = _traces.asStateFlow()
    val knowledge = _knowledge.asStateFlow()
    val pending = outbox.count()
    var fuel: FuelType? = null
    var healthy: Boolean? = null
    var lastCodes: List<String> = emptyList()
    val invite = _invite.asStateFlow()

    init {
        updateInvite()
        if (!_enabled.value) scope.launch { lock.withLock { outbox.clear() } }
    }

    fun enable(on: Boolean) {
        val wasOn = _enabled.value
        _enabled.value = on
        if (!on) _traces.value = false
        preferences.edit {
            putBoolean(ENABLED, on)
            if (on && !wasOn) putInt(CONSENT, CONSENT_VERSION)
            if (!on) putBoolean(TRACES, false)
            if (wasOn && !on) putInt(DECLINES, MAX_DECLINES)
        }
        updateInvite()
        if (on) {
            schedule()
        } else {
            WorkManager.getInstance(context).cancelUniqueWork(SOON)
            scope.launch { forget() }
        }
    }

    fun shareTraces(on: Boolean) {
        _traces.value = on && _enabled.value
        preferences.edit { putBoolean(TRACES, _traces.value) }
    }

    private fun client() = Client(
        app = BuildConfig.VERSION_NAME,
        consent = preferences.getInt(CONSENT, FIRST_CONSENT),
        knowledge = preferences.getString(ETAG, null)?.filter(Char::isDigit)?.toLongOrNull(),
    )

    fun scanned() {
        if (preferences.getBoolean(SCANNED, false)) return
        preferences.edit { putBoolean(SCANNED, true) }
        updateInvite()
    }

    fun decline() {
        preferences.edit {
            putInt(DECLINES, preferences.getInt(DECLINES, 0) + 1)
            putLong(DECLINED, System.currentTimeMillis())
        }
        updateInvite()
    }

    private fun updateInvite() {
        val rested = System.currentTimeMillis() - preferences.getLong(DECLINED, 0) > PAUSE
        _invite.value = available && !_enabled.value && preferences.getBoolean(SCANNED, false) && preferences.getInt(DECLINES, 0) < MAX_DECLINES && rested
    }

    fun schedule() {
        if (!available) return
        val work = WorkManager.getInstance(context)
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS).setConstraints(NETWORK).build()
        work.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    suspend fun offer(report: Report?): Boolean {
        if (report == null || !available) return false
        lock.withLock {
            if (!_enabled.value) return false
            outbox.add(Pending(report.id, System.currentTimeMillis(), SHARE_JSON.encodeToString(Report.serializer(), report)))
        }
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(NETWORK).build()
        WorkManager.getInstance(context).enqueueUniqueWork(SOON, ExistingWorkPolicy.KEEP, request)
        return true
    }

    fun answered(key: String) = key in preferences.getStringSet(ANSWERED, emptySet()).orEmpty()

    fun answer(key: String) = preferences.edit { putStringSet(ANSWERED, preferences.getStringSet(ANSWERED, emptySet()).orEmpty() + key) }

    suspend fun forget() = lock.withLock {
        preferences.edit { remove(ANSWERED) }
        outbox.clear()
        withContext(Dispatchers.IO) { lastFile.delete() }
    }

    suspend fun vehicle(): VehicleGroup {
        val profile = history.active.value?.let { history.profile(it) }
        return VehicleGroup(
            make = profile?.make?.takeIf { it.isNotBlank() },
            model = profile?.model?.takeIf { it.isNotBlank() },
            year = profile?.year,
            fuel = fuel?.name,
            displacement = profile?.engine?.let { LITERS.find(it)?.value?.replace(',', '.')?.toFloatOrNull() },
        )
    }

    suspend fun lastBatch(): String? = withContext(Dispatchers.IO) { lastFile.takeIf { it.exists() }?.readText() }

    suspend fun load() {
        if (_knowledge.value != null) return
        _knowledge.value = withContext(Dispatchers.IO) { knowledgeFile.takeIf { it.exists() }?.readText()?.let(Knowledge::parse) }
    }

    suspend fun sync(): Boolean = withContext(Dispatchers.IO) {
        if (!available) return@withContext true
        val uploaded = upload()
        val refreshed = refresh()
        uploaded && refreshed
    }

    private suspend fun upload(): Boolean {
        while (true) {
            val sent = lock.withLock {
                if (!_enabled.value) return true
                val chunk = outbox.oldest(MAX_BATCH)
                if (chunk.isEmpty()) return true
                val reports = chunk.mapNotNull { runCatching { SHARE_JSON.decodeFromString(Report.serializer(), it.report) }.getOrNull() }
                val json = batch(reports, client())
                val status = post("$SERVER/v1/reports", json)
                when {
                    status == ACCEPTED -> lastFile.writeText(json)
                    status in REJECTED -> Unit
                    else -> return@withLock false
                }
                outbox.remove(chunk.map { it.id })
                true
            }
            if (!sent) return false
        }
    }

    private fun refresh(): Boolean {
        val connection = open("$SERVER/v1/knowledge") ?: return false
        return try {
            preferences.getString(ETAG, null)?.let { connection.setRequestProperty("If-None-Match", it) }
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val stream = connection.inputStream.let { if (connection.contentEncoding == "gzip") GZIPInputStream(it) else it }
                    val text = stream.bufferedReader().use { it.readText() }
                    val parsed = Knowledge.parse(text) ?: return false
                    knowledgeFile.writeText(text)
                    preferences.edit { putString(ETAG, connection.getHeaderField("ETag")) }
                    _knowledge.value = parsed
                    true
                }
                HttpURLConnection.HTTP_NOT_MODIFIED, HttpURLConnection.HTTP_NO_CONTENT -> true
                else -> false
            }
        } catch (_: Exception) {
            false
        } finally {
            connection.disconnect()
        }
    }

    private fun post(url: String, json: String): Int? {
        val connection = open(url) ?: return null
        return try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Content-Encoding", "gzip")
            GZIPOutputStream(connection.outputStream).use { it.write(json.toByteArray()) }
            connection.responseCode
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection? = runCatching {
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT
            readTimeout = TIMEOUT
            useCaches = false
        }
    }.getOrNull()

    private companion object {
        val SERVER = BuildConfig.SERVER.trimEnd('/')
        val NETWORK = Constraints(requiredNetworkType = NetworkType.CONNECTED)
        val LITERS = Regex("\\d[.,]\\d")
        val REJECTED = setOf(400, 413, 422)
        const val ACCEPTED = 202
        const val TIMEOUT = 15_000
        const val ENABLED = "enabled"
        const val TRACES = "traces"
        const val CONSENT = "consent"
        const val FIRST_CONSENT = 1
        const val ETAG = "etag"
        const val ANSWERED = "answered"
        const val SCANNED = "scanned"
        const val DECLINES = "declines"
        const val DECLINED = "declined"
        const val MAX_DECLINES = 2
        val PAUSE = TimeUnit.DAYS.toMillis(30)
        const val DAILY = "sync-daily"
        const val SOON = "sync-soon"
    }
}
