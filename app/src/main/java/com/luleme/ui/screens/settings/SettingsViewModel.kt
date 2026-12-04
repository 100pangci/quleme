package com.quleme.ui.screens.settings

import android.content.Context
import androidx.annotation.Keep
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.annotations.SerializedName
import com.google.gson.stream.JsonReader
import com.quleme.data.encryption.EncryptionManager
import com.quleme.data.webdav.WebDavClient
import com.quleme.data.webdav.WebDavConfig
import com.quleme.domain.model.Record
import com.quleme.domain.model.UserSettings
import com.quleme.domain.repository.RecordRepository
import com.quleme.domain.repository.UserSettingsRepository
import com.quleme.ui.text.AppProfile
import com.quleme.ui.text.AppText
import com.quleme.ui.text.LauncherProfileManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.StringReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class SettingsUiState(
    val age: Int = 25,
    val lockEnabled: Boolean = false,
    val birthDate: String = "",
    val webDavUrl: String = "",
    val webDavUsername: String = "",
    val webDavDirectory: String = "",
    val webDavPasswordSaved: Boolean = false,
    val appProfile: AppProfile = AppProfile.BOY
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val userSettingsRepository: UserSettingsRepository,
    private val recordRepository: RecordRepository,
    private val gson: Gson,
    private val encryptionManager: EncryptionManager,
    private val webDavClient: WebDavClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            val settings = userSettingsRepository.getSettings()
            if (settings != null) {
                val profile = AppProfile.fromRaw(settings.appProfile)
                AppText.applyProfile(profile)
                LauncherProfileManager.applyProfile(appContext, profile)
                _uiState.value = SettingsUiState(
                    age = settings.age,
                    lockEnabled = settings.lockEnabled,
                    birthDate = settings.birthDate,
                    webDavUrl = settings.webDavUrl,
                    webDavUsername = settings.webDavUsername,
                    webDavDirectory = settings.webDavDirectory,
                    webDavPasswordSaved = settings.webDavPassword.isNotBlank(),
                    appProfile = profile
                )
            } else {
                // Initialize default settings
                val defaultBirthDate = LocalDate.now().minusYears(25).format(DateTimeFormatter.ISO_DATE)
                val default = UserSettings(age = 25, lockEnabled = false, birthDate = defaultBirthDate, appProfile = AppProfile.BOY.name)
                userSettingsRepository.saveSettings(default)
                AppText.applyProfile(AppProfile.BOY)
                LauncherProfileManager.applyProfile(appContext, AppProfile.BOY)
                _uiState.value = SettingsUiState(age = 25, lockEnabled = false, birthDate = defaultBirthDate, appProfile = AppProfile.BOY)
            }
        }
    }

    fun updateBirthDate(birthDate: LocalDate) {
        viewModelScope.launch {
            val current = _uiState.value
            val today = LocalDate.now()
            val calculatedAge = java.time.Period.between(birthDate, today).years.coerceIn(0, 120)
            saveSettings(
                current.copy(
                    age = calculatedAge,
                    birthDate = birthDate.format(DateTimeFormatter.ISO_DATE)
                )
            )
        }
    }

    fun toggleLock(enabled: Boolean) {
        viewModelScope.launch {
            val current = _uiState.value
            saveSettings(current.copy(lockEnabled = enabled))
        }
    }

    fun switchProfile(profile: AppProfile) {
        viewModelScope.launch {
            val current = _uiState.value
            AppText.applyProfile(profile)
            LauncherProfileManager.applyProfile(appContext, profile)
            saveSettings(current.copy(appProfile = profile))
        }
    }

    private suspend fun saveSettings(state: SettingsUiState) {
        userSettingsRepository.saveSettings(
            UserSettings(
                age = state.age,
                lockEnabled = state.lockEnabled,
                birthDate = state.birthDate,
                webDavUrl = state.webDavUrl,
                webDavUsername = state.webDavUsername,
                webDavPassword = currentEncryptedWebDavPassword(),
                webDavDirectory = state.webDavDirectory,
                appProfile = state.appProfile.name
            )
        )
        _uiState.value = state
    }

    fun clearAllData() {
        viewModelScope.launch {
            recordRepository.clearAll()
        }
    }
    
    suspend fun getAllRecordsJson(): String = withContext(Dispatchers.IO) {
        createBackupJson()
    }

    suspend fun restoreData(json: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val records = parseRecordsFromJson(json) ?: return@withContext false
            recordRepository.replaceAllRecords(records)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun saveWebDavConfig(
        url: String,
        username: String,
        password: String,
        directory: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!webDavClient.isValidHttpsUrl(url)) return@withContext false

        return@withContext try {
            val encryptedPassword = when {
                password.isNotBlank() -> encryptionManager.encryptData(password)
                _uiState.value.webDavPasswordSaved -> currentEncryptedWebDavPassword()
                else -> ""
            }
            val state = _uiState.value.copy(
                webDavUrl = url.trim(),
                webDavUsername = username.trim(),
                webDavDirectory = directory.trim().trim('/'),
                webDavPasswordSaved = encryptedPassword.isNotBlank()
            )
            userSettingsRepository.saveSettings(
                UserSettings(
                    age = state.age,
                    lockEnabled = state.lockEnabled,
                    birthDate = state.birthDate,
                    webDavUrl = state.webDavUrl,
                    webDavUsername = state.webDavUsername,
                    webDavPassword = encryptedPassword,
                    webDavDirectory = state.webDavDirectory,
                    appProfile = state.appProfile.name
                )
            )
            _uiState.value = state
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun isWebDavUrlValid(url: String): Boolean = webDavClient.isValidHttpsUrl(url)

    suspend fun testWebDavConnection(): Boolean = withContext(Dispatchers.IO) {
        return@withContext runWebDavAction { webDavClient.testConnection(it) }
    }

    suspend fun backupToWebDav(): Boolean = withContext(Dispatchers.IO) {
        return@withContext runWebDavAction { config ->
            webDavClient.uploadLatest(config, createBackupJson())
        }
    }

    suspend fun restoreFromWebDav(): Boolean = withContext(Dispatchers.IO) {
        return@withContext runWebDavAction { config ->
            val json = webDavClient.downloadLatest(config)
            val records = parseRecordsFromJson(json) ?: throw BackupFormatException()
            recordRepository.replaceAllRecords(records)
        }
    }

    @Keep
    private data class BackupPayload(
        @SerializedName("version")
        val version: Int,
        @SerializedName("exportedAt")
        val exportedAt: Long,
        @SerializedName("records")
        val records: List<BackupRecord>
    )

    @Keep
    private data class BackupRecord(
        @SerializedName("uuid")
        val uuid: String,
        @SerializedName("timestamp")
        val timestamp: Long,
        @SerializedName("note")
        val note: String?,
        @SerializedName("createdAt")
        val createdAt: Long,
        @SerializedName("updatedAt")
        val updatedAt: Long
    )

    private fun parseRecordsFromJson(json: String): List<Record>? {
        val sanitized = json.trim().trimStart('\uFEFF')
        if (sanitized.isEmpty()) return null
        val reader = JsonReader(StringReader(sanitized))
        reader.setStrictness(Strictness.LEGACY_STRICT)
        val element = JsonParser.parseReader(reader)
        if (!element.isJsonObject) return null
        val obj = element.asJsonObject
        val version = parseInt(obj.get("version")) ?: return null
        if (version != 1) return null
        val recordsElement = if (obj.has("records")) obj.get("records") else null
        return if (recordsElement != null && recordsElement.isJsonArray) {
            parseRecordsArray(recordsElement)
        } else {
            null
        }
    }

    private fun parseRecordsArray(element: JsonElement): List<Record> {
        if (!element.isJsonArray) return emptyList()
        val array = element.asJsonArray
        val records = mutableListOf<Record>()
        val uuids = mutableSetOf<String>()
        array.forEach { item ->
            if (!item.isJsonObject) throw BackupFormatException()
            val obj = item.asJsonObject
            val uuid = parseString(obj.get("uuid"))?.takeIf { it.isNotBlank() } ?: throw BackupFormatException()
            if (!uuids.add(uuid)) throw BackupFormatException()
            val timestamp = parseLong(obj.get("timestamp"))?.takeIf { it > 0 } ?: throw BackupFormatException()
            val createdAt = parseLong(obj.get("createdAt"))?.takeIf { it > 0 } ?: throw BackupFormatException()
            val updatedAt = parseLong(obj.get("updatedAt"))?.takeIf { it >= createdAt } ?: throw BackupFormatException()
            val note = parseString(obj.get("note"))
            records.add(
                Record(
                    uuid = uuid,
                    timestamp = timestamp,
                    date = timestamp.toDateString(),
                    note = note,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            )
        }
        return records
    }

    private fun parseInt(element: JsonElement?): Int? {
        return parseLong(element)?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()
    }

    private fun parseLong(element: JsonElement?): Long? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonPrimitive) {
            val prim = element.asJsonPrimitive
            return when {
                prim.isNumber -> prim.asLong
                prim.isString -> prim.asString.toLongOrNull()
                else -> null
            }
        }
        return null
    }

    private fun parseString(element: JsonElement?): String? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonPrimitive) {
            val prim = element.asJsonPrimitive
            return if (prim.isString) prim.asString else null
        }
        return null
    }

    private fun Record.toBackupRecord(): BackupRecord {
        return BackupRecord(
            uuid = uuid,
            timestamp = timestamp,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun Long.toDateString(): String {
        return Instant.ofEpochMilli(this)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(DateTimeFormatter.ISO_DATE)
    }

    private suspend fun createBackupJson(): String {
        val records = recordRepository.getAllRecords().map { it.toBackupRecord() }
        val payload = BackupPayload(
            version = 1,
            exportedAt = System.currentTimeMillis(),
            records = records
        )
        return gson.toJson(payload)
    }

    private suspend fun runWebDavAction(action: suspend (WebDavConfig) -> Unit): Boolean {
        return try {
            action(requireWebDavConfig())
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private suspend fun requireWebDavConfig(): WebDavConfig {
        val settings = userSettingsRepository.getSettings() ?: throw IllegalStateException("Missing settings")
        if (settings.webDavUrl.isBlank()) throw IllegalStateException("Missing WebDAV URL")
        return WebDavConfig(
            url = settings.webDavUrl,
            username = settings.webDavUsername,
            password = settings.webDavPassword.takeIf { it.isNotBlank() }?.let { encryptionManager.decryptData(it) }.orEmpty(),
            directory = settings.webDavDirectory
        )
    }

    private suspend fun currentEncryptedWebDavPassword(): String {
        return userSettingsRepository.getSettings()?.webDavPassword.orEmpty()
    }

    private class BackupFormatException : IllegalArgumentException()
}
