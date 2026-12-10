package com.example.util

import com.example.data.model.PcServerEndpoint
import java.net.URI
import java.net.URLDecoder
import java.util.zip.CRC32

data class ParsedPcPairing(
    val endpointUrl: String,
    val apiKey: String = "",
    val serverName: String = "",
    val isLocalhostOnly: Boolean = false,
    val errorMessage: String? = null
)

object PcPairingUtils {
    private const val PIPE_PREFIX = "ABSENKU_PC|"

    fun buildQrPayload(
        endpointUrl: String,
        apiKey: String = "",
        pcName: String = ""
    ): String {
        val cleanUrl = normalizeEndpointUrl(endpointUrl)
        val cleanKey = apiKey.trim().replace("|", "")
        val cleanName = pcName.trim().replace("|", "")
        return if (cleanKey.isEmpty() && cleanName.isEmpty()) {
            cleanUrl
        } else {
            "$PIPE_PREFIX$cleanUrl|$cleanKey|$cleanName"
        }
    }

    fun buildPcConfigId(serverName: String, endpointUrl: String): String {
        val normalizedUrl = normalizeEndpointUrl(endpointUrl).ifBlank { endpointUrl.trim() }
        val uriHostPort = try {
            val u = URI(normalizedUrl)
            val host = u.host?.lowercase()?.trim().orEmpty()
            val port = u.port
            if (host.isNotEmpty() && port > 0) "$host:$port" else host
        } catch (_: Exception) {
            normalizedUrl.lowercase()
        }
        val cleanName = serverName.trim()
        val isGenericName = cleanName.isBlank() ||
            cleanName.equals("Server PC", ignoreCase = true) ||
            cleanName.equals("Aplikasi Desktop Server PC", ignoreCase = true) ||
            cleanName.equals(uriHostPort.substringBefore(':'), ignoreCase = true)
        val seed = if (!isGenericName) {
            "name:${cleanName.lowercase()}"
        } else {
            "endpoint:$uriHostPort"
        }
        val slugSource = if (!isGenericName) cleanName else uriHostPort.ifBlank { "pc" }
        val slug = slugSource
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "server" }
        val crc = CRC32().apply { update(seed.toByteArray(Charsets.UTF_8)) }.value
        val hashHex = crc.toString(16).padStart(8, '0').take(8)
        return "pc_${slug}_$hashHex".take(64)
    }

    fun encodePcServersJson(servers: List<PcServerEndpoint>): String {
        if (servers.isEmpty()) return "[]"
        return buildString {
            append('[')
            servers.forEachIndexed { idx, item ->
                if (idx > 0) append(',')
                append('{')
                append("\"id\":").append(jsonQuote(item.id.ifBlank { buildPcConfigId(item.serverName, item.endpointUrl) })).append(',')
                append("\"endpointUrl\":").append(jsonQuote(item.endpointUrl)).append(',')
                append("\"apiKey\":").append(jsonQuote(item.apiKey)).append(',')
                append("\"serverName\":").append(jsonQuote(item.serverName)).append(',')
                append("\"connectedAt\":").append(jsonQuote(item.connectedAt)).append(',')
                append("\"enabled\":").append(item.enabled)
                append('}')
            }
            append(']')
        }
    }

    fun decodePcServersJson(raw: String): List<PcServerEndpoint> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]") || trimmed == "[]") {
            return emptyList()
        }
        val objects = splitJsonObjects(trimmed)
        return objects.mapNotNull { obj ->
            val endpointUrl = extractJsonField(obj, "endpointUrl", "url").trim()
            if (endpointUrl.isEmpty()) return@mapNotNull null
            val serverName = extractJsonField(obj, "serverName", "pcName", "name").trim()
            val id = extractJsonField(obj, "id").trim()
                .ifBlank { buildPcConfigId(serverName, endpointUrl) }
            val apiKey = extractJsonField(obj, "apiKey", "key").trim()
            val connectedAt = extractJsonField(obj, "connectedAt").trim()
            val enabledMatch = Regex(""""enabled"\s*:\s*(true|false)""").find(obj)
            val enabled = enabledMatch?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: true
            PcServerEndpoint(
                id = id,
                endpointUrl = endpointUrl,
                apiKey = apiKey,
                serverName = serverName,
                connectedAt = connectedAt,
                enabled = enabled
            )
        }
    }

    private fun jsonQuote(value: String): String = buildString(value.length + 2) {
        append('"')
        for (c in value) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
        append('"')
    }

    private fun splitJsonObjects(arrayText: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var inString = false
        var escaped = false
        var startIdx = -1
        for (i in arrayText.indices) {
            val c = arrayText[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            if (c == '{') {
                if (depth == 0) startIdx = i
                depth++
            } else if (c == '}') {
                depth--
                if (depth == 0 && startIdx >= 0) {
                    result.add(arrayText.substring(startIdx, i + 1))
                    startIdx = -1
                }
            }
        }
        return result
    }

    fun parseQrPayload(raw: String): ParsedPcPairing {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedPcPairing(
                endpointUrl = "",
                errorMessage = "Kode QR kosong. Arahkan kamera ke QR di layar aplikasi Server PC."
            )
        }

        // 1. Compact pipe format: ABSENKU_PC|<url>|<apiKey>|<pcName>
        if (trimmed.startsWith(PIPE_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(PIPE_PREFIX.length).split("|")
            val rawUrl = parts.getOrNull(0)?.trim().orEmpty()
            val key = parts.getOrNull(1)?.trim().orEmpty()
            val name = parts.getOrNull(2)?.trim().orEmpty()
            return finalizeParsed(rawUrl, key, name)
        }

        // 2. JSON format: {"url":"...", "apiKey":"...", "pcName":"..."}
        if (trimmed.startsWith("{")) {
            if (!trimmed.endsWith("}")) {
                return ParsedPcPairing(
                    endpointUrl = "",
                    errorMessage = "Format QR JSON Server PC tidak valid."
                )
            }
            val rawUrl = extractJsonField(trimmed, "url", "endpoint", "endpointUrl")
            val key = extractJsonField(trimmed, "apiKey", "key")
            val name = extractJsonField(trimmed, "pcName", "serverName", "name")
            return finalizeParsed(rawUrl, key, name)
        }

        // 3. Reject School Multi-HP QR code scanned into PC endpoint scanner by mistake
        if (trimmed.startsWith("ABSENKU_SERVER:", ignoreCase = true) ||
            trimmed.matches(Regex("^SRV-[A-Z0-9]{2,16}$", RegexOption.IGNORE_CASE))
        ) {
            return ParsedPcPairing(
                endpointUrl = "",
                errorMessage = "Ini adalah QR Kode Server Sekolah (Multi-HP), bukan QR Server PC. Gunakan menu Gabung Kode Server untuk HP Guru."
            )
        }

        // 4. Direct HTTP/HTTPS URL or host:port
        return finalizeParsed(trimmed, "", "")
    }

    fun normalizeEndpointUrl(rawUrl: String): String {
        var clean = rawUrl.trim()
        if (clean.isEmpty()) return ""
        val hadScheme = clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
        if (!hadScheme) {
            clean = "http://$clean"
        }

        val withoutQuery = clean.substringBefore("?").trimEnd('/')
        val withDefaultPort = try {
            val uri = URI(withoutQuery)
            val host = uri.host
            val isPlainIpv4 = !host.isNullOrBlank() && Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$").matches(host)
            if (!host.isNullOrBlank() && uri.port == -1 &&
                (!hadScheme || (uri.scheme.equals("http", ignoreCase = true) && isPlainIpv4)) &&
                !host.equals("localhost", ignoreCase = true) &&
                !host.startsWith("127.")
            ) {
                val path = uri.rawPath.orEmpty()
                "${uri.scheme ?: "http"}://$host:8080$path".trimEnd('/')
            } else {
                withoutQuery
            }
        } catch (_: Exception) {
            withoutQuery
        }

        val lower = withDefaultPort.lowercase()
        return when {
            lower.endsWith("/api/attendance") -> withDefaultPort
            else -> "$withDefaultPort/api/attendance"
        }
    }

    private fun finalizeParsed(
        rawUrl: String,
        explicitKey: String,
        explicitName: String
    ): ParsedPcPairing {
        val candidate = rawUrl.trim()
        if (candidate.isEmpty()) {
            return ParsedPcPairing(
                endpointUrl = "",
                errorMessage = "Alamat Server PC pada QR kosong."
            )
        }

        val withScheme = if (candidate.startsWith("http://", ignoreCase = true) ||
            candidate.startsWith("https://", ignoreCase = true)
        ) {
            candidate
        } else {
            "http://$candidate"
        }

        val uri = try {
            URI(withScheme)
        } catch (_: Exception) {
            return ParsedPcPairing(
                endpointUrl = "",
                errorMessage = "QR tidak berisi alamat Server PC yang valid ($candidate)."
            )
        }

        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty()) {
            return ParsedPcPairing(
                endpointUrl = "",
                errorMessage = "QR tidak memiliki host/IP Server PC yang valid."
            )
        }

        var parsedKey = explicitKey.trim()
        var parsedName = explicitName.trim()
        val query = uri.rawQuery.orEmpty()
        if (query.isNotEmpty()) {
            query.split("&").forEach { param ->
                val idx = param.indexOf('=')
                if (idx > 0) {
                    val k = URLDecoder.decode(param.substring(0, idx), "UTF-8").lowercase()
                    val v = URLDecoder.decode(param.substring(idx + 1), "UTF-8").trim()
                    if ((k == "key" || k == "apikey" || k == "token") && parsedKey.isEmpty()) {
                        parsedKey = v
                    } else if ((k == "pc" || k == "name" || k == "servername") && parsedName.isEmpty()) {
                        parsedName = v
                    }
                }
            }
        }

        val isLocalhost = host.equals("localhost", ignoreCase = true) ||
            host == "127.0.0.1" ||
            host == "::1"

        val normalizedEndpoint = normalizeEndpointUrl(candidate)
        val resolvedName = parsedName.ifBlank { host }

        if (isLocalhost) {
            return ParsedPcPairing(
                endpointUrl = normalizedEndpoint,
                apiKey = parsedKey,
                serverName = resolvedName,
                isLocalhostOnly = true,
                errorMessage = "QR mengarah ke localhost ($host) yang hanya berjalan di PC itu sendiri. Hubungkan PC ke Wi-Fi yang sama atau klik 'Aktifkan Link Beda Wi-Fi (Tunnel)' di aplikasi PC lalu scan ulang QR-nya."
            )
        }

        return ParsedPcPairing(
            endpointUrl = normalizedEndpoint,
            apiKey = parsedKey,
            serverName = resolvedName,
            isLocalhostOnly = false,
            errorMessage = null
        )
    }

    private fun extractJsonField(json: String, vararg keys: String): String {
        for (k in keys) {
            val regex = Regex(""""${Regex.escape(k)}"\s*:\s*"((?:[^"\\]|\\.)*)"""")
            val match = regex.find(json)
            if (match != null) {
                val rawVal = match.groupValues[1]
                    .replace("\\/", "/")
                    .replace("\\\"", "\"")
                    .replace("\\n", "\n")
                    .replace("\\r", "\r")
                    .replace("\\t", "\t")
                    .replace("\\\\", "\\")
                    .trim()
                if (rawVal.isNotEmpty()) return rawVal
            }
        }
        return ""
    }
}
