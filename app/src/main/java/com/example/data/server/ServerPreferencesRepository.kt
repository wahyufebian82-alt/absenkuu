package com.example.data.server

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PcServerEndpoint
import com.example.data.model.ServerPreferences
import com.example.util.PcPairingUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.serverDataStore: DataStore<Preferences> by preferencesDataStore(name = "absenku_server_prefs")

class ServerPreferencesRepository(private val context: Context) {
    private object Keys {
        val LAN_SERVER_ENABLED = booleanPreferencesKey("lan_server_enabled")
        val LAN_SERVER_PORT = intPreferencesKey("lan_server_port")
        val PC_CLIENT_ENABLED = booleanPreferencesKey("pc_client_enabled")
        val PC_SERVER_URL = stringPreferencesKey("pc_server_url")
        val PC_API_KEY = stringPreferencesKey("pc_api_key")
        val PC_SERVER_NAME = stringPreferencesKey("pc_server_name")
        val PC_CONNECTED_AT = stringPreferencesKey("pc_connected_at")
        val PC_MANUALLY_DISCONNECTED = booleanPreferencesKey("pc_manually_disconnected")
        val PC_SERVERS_JSON = stringPreferencesKey("pc_servers_json")
        val DISCONNECTED_PC_IDS = stringPreferencesKey("disconnected_pc_ids")
        val JOINED_SERVER_OWNER_UID = stringPreferencesKey("joined_server_owner_uid")
        val JOINED_SERVER_OWNER_EMAIL = stringPreferencesKey("joined_server_owner_email")
        val JOINED_SERVER_SCHOOL_NAME = stringPreferencesKey("joined_server_school_name")
        val JOINED_SERVER_CODE = stringPreferencesKey("joined_server_code")
        val DEDICATED_SERVER_ADMIN_EMAIL = stringPreferencesKey("dedicated_server_admin_email")
        val HOSTED_WEB_URL = stringPreferencesKey("hosted_web_url")
    }

    val preferencesFlow: Flow<ServerPreferences> = context.serverDataStore.data.map { prefs ->
        val enabled = prefs[Keys.PC_CLIENT_ENABLED] ?: false
        val rawUrl = prefs[Keys.PC_SERVER_URL].orEmpty().trim()
        val effectiveUrl = if (!enabled && rawUrl == "http://192.168.1.100:8080/api/attendance") {
            ""
        } else {
            rawUrl
        }
        val legacyName = prefs[Keys.PC_SERVER_NAME] ?: ""
        val legacyKey = prefs[Keys.PC_API_KEY] ?: ""
        val legacyConnectedAt = prefs[Keys.PC_CONNECTED_AT] ?: ""

        val rawListJson = prefs[Keys.PC_SERVERS_JSON].orEmpty().trim()
        val decodedList = if (rawListJson.isNotEmpty()) {
            PcPairingUtils.decodePcServersJson(rawListJson)
        } else if (enabled && effectiveUrl.isNotBlank()) {
            listOf(
                PcServerEndpoint(
                    id = "primary",
                    endpointUrl = effectiveUrl,
                    apiKey = legacyKey,
                    serverName = legacyName,
                    connectedAt = legacyConnectedAt,
                    enabled = true
                )
            )
        } else {
            emptyList()
        }

        val activeList = decodedList.filter { it.enabled && it.endpointUrl.isNotBlank() }
        val firstActive = activeList.firstOrNull()
        val disconnectedIds = prefs[Keys.DISCONNECTED_PC_IDS].orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        ServerPreferences(
            lanServerEnabled = prefs[Keys.LAN_SERVER_ENABLED] ?: false,
            lanServerPort = prefs[Keys.LAN_SERVER_PORT] ?: 8088,
            pcClientEnabled = firstActive != null || (enabled && effectiveUrl.isNotBlank()),
            pcServerUrl = firstActive?.endpointUrl ?: effectiveUrl,
            pcApiKey = firstActive?.apiKey ?: legacyKey,
            pcServerName = firstActive?.serverName ?: legacyName,
            pcConnectedAt = firstActive?.connectedAt ?: legacyConnectedAt,
            pcManuallyDisconnected = prefs[Keys.PC_MANUALLY_DISCONNECTED] ?: false,
            pcServers = decodedList,
            disconnectedPcIds = disconnectedIds,
            joinedServerOwnerUid = prefs[Keys.JOINED_SERVER_OWNER_UID] ?: "",
            joinedServerOwnerEmail = prefs[Keys.JOINED_SERVER_OWNER_EMAIL] ?: "",
            joinedServerSchoolName = prefs[Keys.JOINED_SERVER_SCHOOL_NAME] ?: "",
            joinedServerCode = prefs[Keys.JOINED_SERVER_CODE] ?: "",
            dedicatedServerAdminEmail = prefs[Keys.DEDICATED_SERVER_ADMIN_EMAIL] ?: "",
            hostedWebUrl = prefs[Keys.HOSTED_WEB_URL] ?: ""
        )
    }

    suspend fun updatePreferences(updated: ServerPreferences) {
        context.serverDataStore.edit { prefs ->
            prefs[Keys.LAN_SERVER_ENABLED] = updated.lanServerEnabled
            prefs[Keys.LAN_SERVER_PORT] = updated.lanServerPort.coerceIn(1024, 65535)
            val resolvedList = updated.pcServers.ifEmpty {
                if (updated.pcClientEnabled && updated.pcServerUrl.isNotBlank()) {
                    listOf(
                        PcServerEndpoint(
                            id = PcPairingUtils.buildPcConfigId(updated.pcServerName, updated.pcServerUrl),
                            endpointUrl = updated.pcServerUrl.trim(),
                            apiKey = updated.pcApiKey.trim(),
                            serverName = updated.pcServerName.trim(),
                            connectedAt = updated.pcConnectedAt.trim(),
                            enabled = true
                        )
                    )
                } else {
                    emptyList()
                }
            }
            writePcServerList(prefs, resolvedList, updated.pcManuallyDisconnected, updated.disconnectedPcIds)
            prefs[Keys.JOINED_SERVER_OWNER_UID] = updated.joinedServerOwnerUid.trim()
            prefs[Keys.JOINED_SERVER_OWNER_EMAIL] = updated.joinedServerOwnerEmail.trim()
            prefs[Keys.JOINED_SERVER_SCHOOL_NAME] = updated.joinedServerSchoolName.trim()
            prefs[Keys.JOINED_SERVER_CODE] = updated.joinedServerCode.trim().uppercase()
            prefs[Keys.DEDICATED_SERVER_ADMIN_EMAIL] = updated.dedicatedServerAdminEmail.trim().lowercase()
            prefs[Keys.HOSTED_WEB_URL] = updated.hostedWebUrl.trim()
        }
    }

    suspend fun savePcConnection(
        url: String,
        apiKey: String,
        serverName: String,
        connectedAt: String,
        configId: String = ""
    ) {
        val cleanUrl = url.trim()
        val cleanName = serverName.trim()
        val cleanKey = apiKey.trim()
        val cleanTime = connectedAt.trim()
        if (cleanUrl.isEmpty()) return
        val resolvedId = configId.trim().ifBlank {
            PcPairingUtils.buildPcConfigId(cleanName, cleanUrl)
        }

        context.serverDataStore.edit { prefs ->
            val current = readPcServerList(prefs).toMutableList()
            val idx = current.indexOfFirst {
                it.id == resolvedId || it.endpointUrl.equals(cleanUrl, ignoreCase = true)
            }
            val updatedEntry = PcServerEndpoint(
                id = if (idx >= 0 && current[idx].id.isNotBlank() && configId.isBlank()) current[idx].id else resolvedId,
                endpointUrl = cleanUrl,
                apiKey = cleanKey,
                serverName = cleanName,
                connectedAt = cleanTime,
                enabled = true
            )
            if (idx >= 0) {
                current[idx] = updatedEntry
            } else {
                current.add(updatedEntry)
            }
            val currentDisconnected = readDisconnectedIds(prefs) - updatedEntry.id - resolvedId
            writePcServerList(prefs, current, manuallyDisconnected = false, disconnectedIds = currentDisconnected)
        }
    }

    suspend fun setPcServerList(
        servers: List<PcServerEndpoint>,
        manuallyDisconnected: Boolean = false,
        disconnectedIds: Set<String>? = null
    ) {
        context.serverDataStore.edit { prefs ->
            val disc = disconnectedIds ?: readDisconnectedIds(prefs)
            writePcServerList(prefs, servers, manuallyDisconnected, disc)
        }
    }

    suspend fun disconnectPcServer(serverId: String? = null) {
        context.serverDataStore.edit { prefs ->
            if (serverId.isNullOrBlank()) {
                val allIds = readPcServerList(prefs).map { it.id }.filter { it.isNotBlank() }.toSet()
                val mergedDisc = readDisconnectedIds(prefs) + allIds
                writePcServerList(
                    prefs = prefs,
                    list = emptyList(),
                    manuallyDisconnected = true,
                    disconnectedIds = mergedDisc
                )
            } else {
                val remaining = readPcServerList(prefs).filterNot { it.id == serverId }
                val mergedDisc = readDisconnectedIds(prefs) + serverId
                writePcServerList(
                    prefs = prefs,
                    list = remaining,
                    manuallyDisconnected = remaining.none { it.enabled && it.endpointUrl.isNotBlank() },
                    disconnectedIds = mergedDisc
                )
            }
        }
    }

    private fun readPcServerList(prefs: Preferences): List<PcServerEndpoint> {
        val raw = prefs[Keys.PC_SERVERS_JSON].orEmpty().trim()
        if (raw.isNotEmpty()) {
            return PcPairingUtils.decodePcServersJson(raw)
        }
        val legacyEnabled = prefs[Keys.PC_CLIENT_ENABLED] ?: false
        val legacyUrl = prefs[Keys.PC_SERVER_URL].orEmpty().trim()
        return if (legacyEnabled && legacyUrl.isNotBlank() && legacyUrl != "http://192.168.1.100:8080/api/attendance") {
            listOf(
                PcServerEndpoint(
                    id = "primary",
                    endpointUrl = legacyUrl,
                    apiKey = prefs[Keys.PC_API_KEY] ?: "",
                    serverName = prefs[Keys.PC_SERVER_NAME] ?: "",
                    connectedAt = prefs[Keys.PC_CONNECTED_AT] ?: "",
                    enabled = true
                )
            )
        } else {
            emptyList()
        }
    }

    private fun readDisconnectedIds(prefs: Preferences): Set<String> =
        prefs[Keys.DISCONNECTED_PC_IDS].orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun writePcServerList(
        prefs: MutablePreferences,
        list: List<PcServerEndpoint>,
        manuallyDisconnected: Boolean,
        disconnectedIds: Set<String>
    ) {
        val deduplicated = list
            .filter { it.endpointUrl.isNotBlank() }
            .distinctBy { it.id.ifBlank { it.endpointUrl.lowercase() } }
        val firstActive = deduplicated.firstOrNull { it.enabled && it.endpointUrl.isNotBlank() }

        prefs[Keys.PC_SERVERS_JSON] = PcPairingUtils.encodePcServersJson(deduplicated)
        prefs[Keys.DISCONNECTED_PC_IDS] = disconnectedIds.joinToString(",")
        prefs[Keys.PC_CLIENT_ENABLED] = firstActive != null
        prefs[Keys.PC_SERVER_URL] = firstActive?.endpointUrl ?: ""
        prefs[Keys.PC_API_KEY] = firstActive?.apiKey ?: ""
        prefs[Keys.PC_SERVER_NAME] = firstActive?.serverName ?: ""
        prefs[Keys.PC_CONNECTED_AT] = firstActive?.connectedAt ?: ""
        prefs[Keys.PC_MANUALLY_DISCONNECTED] = manuallyDisconnected && firstActive == null
    }

    suspend fun setJoinedServer(
        ownerUid: String,
        ownerEmail: String,
        schoolName: String,
        serverCode: String
    ) {
        context.serverDataStore.edit { prefs ->
            prefs[Keys.JOINED_SERVER_OWNER_UID] = ownerUid.trim()
            prefs[Keys.JOINED_SERVER_OWNER_EMAIL] = ownerEmail.trim()
            prefs[Keys.JOINED_SERVER_SCHOOL_NAME] = schoolName.trim()
            prefs[Keys.JOINED_SERVER_CODE] = serverCode.trim().uppercase()
        }
    }

    suspend fun clearJoinedServer() {
        context.serverDataStore.edit { prefs ->
            prefs[Keys.JOINED_SERVER_OWNER_UID] = ""
            prefs[Keys.JOINED_SERVER_OWNER_EMAIL] = ""
            prefs[Keys.JOINED_SERVER_SCHOOL_NAME] = ""
            prefs[Keys.JOINED_SERVER_CODE] = ""
        }
    }
}
