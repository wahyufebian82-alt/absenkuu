package com.example.util

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.input.InputManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.model.Student
import com.example.data.model.UsbReaderStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/**
 * Pure Kotlin parser & USB interface helpers for USB RFID reader streams
 * (Serial/UART ASCII, RDM6300 STX/ETX, CCID/ACR122U APDU, and USB HID Boot Keyboard).
 */
object UsbRfidParser {

    fun isHidKeyboardInterface(
        interfaceClass: Int,
        interfaceSubclass: Int,
        interfaceProtocol: Int
    ): Boolean {
        return interfaceClass == UsbConstants.USB_CLASS_HID &&
            (interfaceSubclass == 1 || interfaceProtocol == 1)
    }

    /**
     * Lower number = higher priority for USB Host claiming.
     * Returns -1 for HID Boot Keyboard interfaces so we never detach Android's kernel usbhid driver.
     */
    fun selectPreferredInterfacePriority(
        interfaceClass: Int,
        interfaceSubclass: Int,
        interfaceProtocol: Int
    ): Int {
        if (isHidKeyboardInterface(interfaceClass, interfaceSubclass, interfaceProtocol)) {
            return -1
        }
        return when (interfaceClass) {
            UsbConstants.USB_CLASS_CDC_DATA -> 0
            UsbConstants.USB_CLASS_CSCID -> 1
            UsbConstants.USB_CLASS_VENDOR_SPEC -> 2
            UsbConstants.USB_CLASS_HID -> 3
            UsbConstants.USB_CLASS_COMM -> 4
            else -> 9
        }
    }

    /**
     * Android UsbDeviceConnection.bulkTransfer fails/returns -1 (EOVERFLOW) on Interrupt IN endpoints
     * if requested length exceeds endpoint.maxPacketSize (typically 8 or 64 bytes on USB HID scanners).
     */
    fun computeTransferLength(
        endpointType: Int,
        maxPacketSize: Int,
        bufferCapacity: Int
    ): Int {
        if (bufferCapacity <= 0) return 0
        if (endpointType == UsbConstants.USB_ENDPOINT_XFER_INT && maxPacketSize > 0) {
            return minOf(maxPacketSize, bufferCapacity)
        }
        return bufferCapacity
    }

    private val ALWAYS_IGNORED_INPUT_KEYWORDS = listOf(
        "gpio", "pwrkey", "qpnp_pon", "pmic_pon",
        "uinput", "touch", "headset", "fingerprint", "hall_sensor", "hall-sensor", "adc-key", "saradc"
    )

    private val INTERNAL_ONLY_IGNORED_INPUT_KEYWORDS = listOf(
        "virtual", "qwerty", "keypad", "kpd", "button"
    )

    internal val EXPLICIT_SCANNER_NAME_KEYWORDS = listOf(
        "usb", "hid", "scan", "barcode", "qr", "rfid", "2d", "reader", "ccd", "laser",
        "cashcow", "cascow", "hc-p10", "hc_p10", "hcp10", "c-p10", "cp10",
        "superlead", "newland", "honeywell", "zebra", "symbol", "netum", "datalogic",
        "sycreader", "handheld", "desktop", "omnidirectional", "pos", "wedge", "wch",
        "stm32", "gd32", "gigadevice", "ch57", "sino", "holtek", "keykoard"
    )

    fun isScannerInputDeviceMetadata(
        name: String,
        isVirtual: Boolean,
        isExternal: Boolean,
        vendorId: Int,
        productId: Int,
        sources: Int
    ): Boolean {
        val isKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
        val hasHardwareVendor = vendorId != 0 && productId != 0
        if (isVirtual && !isExternal && !hasHardwareVendor) return false
        val trimmed = name.trim()
        if (trimmed.isEmpty() && !((isExternal || vendorId != 0) && isKeyboard)) return false
        if (ALWAYS_IGNORED_INPUT_KEYWORDS.any { trimmed.contains(it, ignoreCase = true) }) {
            return false
        }
        val hasExplicitScannerName = EXPLICIT_SCANNER_NAME_KEYWORDS.any { trimmed.contains(it, ignoreCase = true) }
        if (!isExternal && !hasHardwareVendor && !hasExplicitScannerName &&
            INTERNAL_ONLY_IGNORED_INPUT_KEYWORDS.any { trimmed.contains(it, ignoreCase = true) }
        ) {
            return false
        }
        return isKeyboard || isExternal || vendorId != 0 || hasExplicitScannerName
    }

    data class ParsedUsbScan(
        val code: String,
        val isQrPayload: Boolean
    )

    fun keyCodeToFallbackChar(keyCode: Int, shift: Boolean = false): Char? {
        return when (keyCode) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                if (shift) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_1 -> '!'
                        KeyEvent.KEYCODE_2 -> '@'
                        KeyEvent.KEYCODE_3 -> '#'
                        KeyEvent.KEYCODE_4 -> '$'
                        KeyEvent.KEYCODE_5 -> '%'
                        KeyEvent.KEYCODE_6 -> '^'
                        KeyEvent.KEYCODE_7 -> '&'
                        KeyEvent.KEYCODE_8 -> '*'
                        KeyEvent.KEYCODE_9 -> '('
                        KeyEvent.KEYCODE_0 -> ')'
                        else -> ('0' + (keyCode - KeyEvent.KEYCODE_0))
                    }
                } else {
                    ('0' + (keyCode - KeyEvent.KEYCODE_0))
                }
            }
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> ('0' + (keyCode - KeyEvent.KEYCODE_NUMPAD_0))
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                val offset = keyCode - KeyEvent.KEYCODE_A
                if (shift) ('A' + offset) else ('a' + offset)
            }
            KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> if (shift && keyCode == KeyEvent.KEYCODE_MINUS) '_' else '-'
            KeyEvent.KEYCODE_EQUALS, KeyEvent.KEYCODE_NUMPAD_EQUALS -> if (shift && keyCode == KeyEvent.KEYCODE_EQUALS) '+' else '='
            KeyEvent.KEYCODE_SEMICOLON -> if (shift) ':' else ';'
            KeyEvent.KEYCODE_PERIOD, KeyEvent.KEYCODE_NUMPAD_DOT -> if (shift && keyCode == KeyEvent.KEYCODE_PERIOD) '>' else '.'
            KeyEvent.KEYCODE_COMMA, KeyEvent.KEYCODE_NUMPAD_COMMA -> if (shift && keyCode == KeyEvent.KEYCODE_COMMA) '<' else ','
            KeyEvent.KEYCODE_SLASH, KeyEvent.KEYCODE_NUMPAD_DIVIDE -> if (shift && keyCode == KeyEvent.KEYCODE_SLASH) '?' else '/'
            KeyEvent.KEYCODE_BACKSLASH -> if (shift) '|' else '\\'
            KeyEvent.KEYCODE_LEFT_BRACKET -> if (shift) '{' else '['
            KeyEvent.KEYCODE_RIGHT_BRACKET -> if (shift) '}' else ']'
            KeyEvent.KEYCODE_APOSTROPHE -> if (shift) '"' else '\''
            KeyEvent.KEYCODE_GRAVE -> if (shift) '~' else '`'
            KeyEvent.KEYCODE_SPACE -> ' '
            KeyEvent.KEYCODE_AT -> '@'
            KeyEvent.KEYCODE_POUND -> '#'
            KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> '*'
            KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_NUMPAD_ADD -> '+'
            else -> null
        }
    }

    /**
     * Extracts UID hex string from a CCID RDR_to_PC_DataBlock (0x80) or raw ISO14443 APDU response
     * ending with SW1=0x90, SW2=0x00 (e.g. from FF CA 00 00 00 on ACR122U / CCID readers).
     */
    fun extractCcidUidHex(apduResponse: ByteArray, length: Int = apduResponse.size): String? {
        val len = minOf(length, apduResponse.size)
        if (len < 6) return null

        // Check CCID 10-byte RDR_to_PC_DataBlock header (bMessageType == 0x80)
        if ((apduResponse[0].toInt() and 0xFF) == 0x80 && len >= 12) {
            val dwLen = (apduResponse[1].toInt() and 0xFF) or
                ((apduResponse[2].toInt() and 0xFF) shl 8) or
                ((apduResponse[3].toInt() and 0xFF) shl 16) or
                ((apduResponse[4].toInt() and 0xFF) shl 24)
            val payloadEnd = minOf(len, 10 + dwLen)
            if (payloadEnd - 10 >= 6) {
                val sw1 = apduResponse[payloadEnd - 2].toInt() and 0xFF
                val sw2 = apduResponse[payloadEnd - 1].toInt() and 0xFF
                if (sw1 == 0x90 && sw2 == 0x00) {
                    val uidLen = payloadEnd - 12
                    if (uidLen in 4..10) {
                        return formatUidBytes(apduResponse, 10, uidLen)
                    }
                }
            }
        }

        // Fallback: raw APDU payload ending in 90 00
        val sw1 = apduResponse[len - 2].toInt() and 0xFF
        val sw2 = apduResponse[len - 1].toInt() and 0xFF
        if (sw1 == 0x90 && sw2 == 0x00) {
            val uidLen = len - 2
            if (uidLen in 4..10) {
                return formatUidBytes(apduResponse, 0, uidLen)
            }
        }
        return null
    }

    private fun formatUidBytes(bytes: ByteArray, offset: Int, count: Int): String {
        val sb = StringBuilder(count * 2)
        for (i in offset until (offset + count)) {
            val b = bytes[i].toInt() and 0xFF
            sb.append("%02X".format(b))
        }
        return sb.toString()
    }

    fun isLikelyQrPayload(cleaned: String): Boolean {
        if (cleaned.isEmpty()) return false
        val lower = cleaned.lowercase()
        if (lower.startsWith("absenku:") ||
            lower.startsWith("absenku;") ||
            lower.startsWith("absenku_pc|") ||
            lower.startsWith("absenku_server:") ||
            lower.startsWith("srv-") ||
            lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            cleaned.startsWith("{")
        ) {
            return true
        }
        val hasHyphen = cleaned.contains('-')
        val isHyphenBytePairs = hasHyphen && cleaned.split('-').let { parts ->
            parts.size in 3..10 && parts.all { p -> p.length == 2 && p.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } }
        }
        val hexCandidate = cleaned.replace(":", "").replace("-", "").replace(" ", "")
        val isPureHexUid = hexCandidate.length in 6..20 &&
            hexCandidate.length % 2 == 0 &&
            hexCandidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } &&
            (!hasHyphen || isHyphenBytePairs) &&
            !cleaned.contains('_') &&
            !cleaned.contains('/') &&
            !cleaned.contains('|') &&
            !cleaned.contains('.')
        val isPureDecimalCard = cleaned.length in 6..16 && cleaned.all { it.isDigit() }
        return !(isPureHexUid || isPureDecimalCard)
    }

    private val AIM_SYMBOLOGY_PREFIX_REGEX = Regex("^](?:Q\\d|C\\d|E\\d|A\\d|d\\d|[A-Za-z]\\d)(?=.{3,})")

    /**
     * Strips optional AIM Symbology Identifier prefixes sent by 2D QR/barcode readers
     * such as CashCow HC-P10 (e.g., "]Q1ABSENKU:2026001" -> "ABSENKU:2026001").
     */
    fun stripAimSymbologyPrefix(raw: String): String {
        val trimmed = raw.trim()
        val stripped = AIM_SYMBOLOGY_PREFIX_REGEX.replaceFirst(trimmed, "").trim()
        return stripped.ifEmpty { trimmed }
    }

    /**
     * Extracts UTF-8 text from a USB HID-POS / Bulk interrupt packet, cleanly handling
     * `[reportId, payloadLen, utf8..., 0x00...]` framing regardless of reportId value.
     */
    fun extractHidPosText(packet: ByteArray, length: Int = packet.size): String {
        val len = minOf(length, packet.size)
        if (len <= 0) return ""
        if (len >= 3) {
            val reportId = packet[0].toInt() and 0xFF
            val payloadLen = packet[1].toInt() and 0xFF
            val trailingAllZero = (2 + payloadLen until len).all { (packet[it].toInt() and 0xFF) == 0 }
            val nonPrintableReportId = reportId !in 0x20..0x7E
            if (payloadLen in 1..(len - 2) && nonPrintableReportId && (trailingAllZero || len >= 8 || len == 2 + payloadLen)) {
                var effectiveEnd = 2 + payloadLen
                while (effectiveEnd > 2 && packet[effectiveEnd - 1].toInt() == 0) {
                    effectiveEnd--
                }
                if (effectiveEnd > 2) {
                    return String(packet, 2, effectiveEnd - 2, Charsets.UTF_8)
                }
            }
        }
        val cleanBytes = ByteArray(len)
        var count = 0
        for (i in 0 until len) {
            val b = packet[i]
            if (b.toInt() != 0) {
                cleanBytes[count++] = b
            }
        }
        return if (count > 0) String(cleanBytes, 0, count, Charsets.UTF_8) else ""
    }

    /**
     * Normalizes common USB HID Shift/CapsLock glitches and AIM prefixes on AbsenKu QR codes
     * (e.g., "]Q1absenku;2026001" -> "ABSENKU:2026001").
     */
    fun normalizeQrPayload(raw: String): String {
        val trimmed = stripAimSymbologyPrefix(raw)
        val match = Regex("^absenku[;:>/]\\s*(.+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (match != null) {
            return "ABSENKU:${match.groupValues[1].trim()}"
        }
        val serverMatch = Regex("^absenku_server[;:>/]\\s*(.+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (serverMatch != null) {
            return "ABSENKU_SERVER:${serverMatch.groupValues[1].trim()}"
        }
        return trimmed
    }

    fun parseScannedPayload(raw: String, minLength: Int = 3): ParsedUsbScan? {
        val sanitized = raw
            .replace("\u0002", "")
            .replace("\u0003", "")
            .replace("\u0000", "")
            .replace("\r", "")
            .replace("\n", "")
            .replace("\t", "")
            .filter { !it.isISOControl() }
            .trim()
        val cleaned = stripAimSymbologyPrefix(sanitized)
        if (cleaned.length < minLength.coerceAtLeast(1)) return null
        val isQr = isLikelyQrPayload(cleaned)
        if (!isQr) {
            val normalized = RfidUidGenerator.normalizeUid(cleaned)
            if (normalized.length < minLength.coerceAtLeast(2)) return null
            return ParsedUsbScan(code = normalized, isQrPayload = false)
        }
        return ParsedUsbScan(code = normalizeQrPayload(cleaned), isQrPayload = true)
    }

    fun normalizeScannedCode(raw: String): String {
        return parseScannedPayload(raw)?.code ?: ""
    }

    fun matchStudentByScanCode(students: List<Student>, rawCode: String): Student? {
        val cleanRaw = stripAimSymbologyPrefix(rawCode.trim())
        if (cleanRaw.isEmpty()) return null
        val normalizedQr = normalizeQrPayload(cleanRaw)
        val normalizedRfid = RfidUidGenerator.normalizeUid(cleanRaw)
        val absenkuTail = Regex("^absenku(?:[:;>/\\s_-]+)?(.+)$", RegexOption.IGNORE_CASE)
            .matchEntire(normalizedQr)
            ?.groupValues?.get(1)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        return students.firstOrNull { stu ->
            val stuNis = stu.nis.trim()
            val stuQr = stu.qrCode.trim()
            val stuRfid = RfidUidGenerator.normalizeUid(stu.rfidUid)
            val stuNisNormalized = RfidUidGenerator.normalizeUid(stuNis)
            stu.active && (
                (stuRfid.isNotBlank() && stuRfid.equals(normalizedRfid, ignoreCase = true)) ||
                    (stuQr.isNotBlank() && (
                        stuQr.equals(normalizedQr, ignoreCase = true) ||
                            stuQr.equals(cleanRaw, ignoreCase = true) ||
                            normalizeQrPayload(stuQr).equals(normalizedQr, ignoreCase = true)
                        )) ||
                    (stuNis.isNotBlank() && (
                        stuNis.equals(normalizedQr, ignoreCase = true) ||
                            stuNis.equals(cleanRaw, ignoreCase = true) ||
                            (absenkuTail != null && stuNis.equals(absenkuTail, ignoreCase = true)) ||
                            (stuNisNormalized.length >= 2 && stuNisNormalized.equals(normalizedRfid, ignoreCase = true)) ||
                            "ABSENKU:$stuNis".equals(normalizedQr, ignoreCase = true)
                        ))
                )
        }
    }

    fun extractParsedLines(rawChunk: String, carryBuffer: StringBuilder): List<ParsedUsbScan> {
        val out = mutableListOf<ParsedUsbScan>()
        for (ch in rawChunk) {
            when (ch) {
                '\r', '\n', '\u0003', '\t' -> {
                    if (carryBuffer.isNotEmpty()) {
                        val parsed = parseScannedPayload(carryBuffer.toString())
                        carryBuffer.clear()
                        if (parsed != null) {
                            out.add(parsed)
                        }
                    }
                }
                '\u0002', '\u0000' -> {
                    // STX / NUL frame marker: reset partial garbage before frame start
                    if (ch == '\u0002' && carryBuffer.isNotEmpty()) {
                        carryBuffer.clear()
                    }
                }
                else -> {
                    if (!ch.isISOControl() && carryBuffer.length < 512) {
                        carryBuffer.append(ch)
                    }
                }
            }
        }
        return out
    }

    fun flushCarryBuffer(carryBuffer: StringBuilder): ParsedUsbScan? {
        if (carryBuffer.isEmpty()) return null
        val parsed = parseScannedPayload(carryBuffer.toString())
        carryBuffer.clear()
        return parsed
    }

    fun extractLines(rawChunk: String, carryBuffer: StringBuilder): List<String> {
        return extractParsedLines(rawChunk, carryBuffer).map { it.code }
    }

    /**
     * Extracts an 8-byte Boot-Keyboard slice `[modifier, reserved(0), key1..key6]` from:
     * - Standard 3..8 byte Boot Keyboard reports
     * - 64-byte zero-padded Boot Keyboard reports
     * - Report-ID-prefixed Keyboard reports (e.g., `[0x01, mod, 0x00, k1..k6, 0x00...]`)
     */
    fun extractHidBootKeyboardSlice(packet: ByteArray, length: Int = packet.size): ByteArray? {
        val len = minOf(length, packet.size)
        if (len < 3) return null
        fun isValidUsage(u: Int): Boolean = u == 0 || u in 0x04..0x67 || u in 0xE0..0xE7

        if ((packet[1].toInt() and 0xFF) == 0) {
            val bootEnd = minOf(len, 8)
            var validBoot = true
            for (i in 2 until bootEnd) {
                val u = packet[i].toInt() and 0xFF
                if (!isValidUsage(u)) {
                    validBoot = false
                    break
                }
            }
            val trailingZero = if (len > 8) {
                (8 until len).all { (packet[it].toInt() and 0xFF) == 0 }
            } else {
                true
            }
            if (validBoot && trailingZero) {
                return packet.copyOfRange(0, bootEnd)
            }
        }
        if (len >= 8) {
            val reportId = packet[0].toInt() and 0xFF
            if (reportId in 1..15 && (packet[2].toInt() and 0xFF) == 0) {
                val endIdx = minOf(len, 9)
                var validUsages = true
                for (i in 3 until endIdx) {
                    val u = packet[i].toInt() and 0xFF
                    if (!isValidUsage(u)) {
                        validUsages = false
                        break
                    }
                }
                val trailingZero = if (len > 9) {
                    (9 until len).all { (packet[it].toInt() and 0xFF) == 0 }
                } else {
                    true
                }
                if (validUsages && trailingZero) {
                    return packet.copyOfRange(1, endIdx)
                }
            }
        }
        return null
    }

    fun isLikelyHidBootKeyboardReport(packet: ByteArray, length: Int = packet.size): Boolean {
        return extractHidBootKeyboardSlice(packet, length) != null
    }

    /**
     * Decodes a standard 8-byte (or padded / Report-ID-prefixed) USB HID Keyboard report into parsed QR/RFID scans.
     */
    fun decodeHidKeyboardReportParsed(
        packet: ByteArray,
        previousKeys: MutableSet<Int>,
        carryBuffer: StringBuilder,
        length: Int = packet.size
    ): List<ParsedUsbScan> {
        val slice = extractHidBootKeyboardSlice(packet, length)
            ?: if (minOf(length, packet.size) >= 3) packet.copyOfRange(0, minOf(length, packet.size, 8)) else return emptyList()
        if (slice.size < 3) return emptyList()
        val modifier = slice[0].toInt() and 0xFF
        val shift = (modifier and 0x22) != 0
        val currentKeys = LinkedHashSet<Int>()
        for (i in 2 until minOf(slice.size, 8)) {
            val usage = slice[i].toInt() and 0xFF
            if (usage != 0) currentKeys.add(usage)
        }
        val newlyPressed = currentKeys.filter { it !in previousKeys }
        previousKeys.clear()
        previousKeys.addAll(currentKeys)

        if (newlyPressed.isEmpty()) return emptyList()
        val chunk = StringBuilder()
        for (usage in newlyPressed) {
            val ch = hidUsageToChar(usage, shift)
            if (ch != null) chunk.append(ch)
        }
        return if (chunk.isNotEmpty()) extractParsedLines(chunk.toString(), carryBuffer) else emptyList()
    }

    /**
     * Decodes a standard 8-byte USB HID Boot Keyboard report into newly pressed characters.
     */
    fun decodeHidKeyboardReport(
        packet: ByteArray,
        previousKeys: MutableSet<Int>,
        carryBuffer: StringBuilder
    ): List<String> {
        return decodeHidKeyboardReportParsed(packet, previousKeys, carryBuffer).map { it.code }
    }

    fun hidUsageToChar(usageId: Int, shift: Boolean = false): Char? {
        return when (usageId) {
            in 0x04..0x1D -> {
                val base = 'a' + (usageId - 0x04)
                if (shift) base.uppercaseChar() else base
            }
            in 0x1E..0x26 -> {
                if (shift) {
                    when (usageId) {
                        0x1E -> '!'
                        0x1F -> '@'
                        0x20 -> '#'
                        0x21 -> '$'
                        0x22 -> '%'
                        0x23 -> '^'
                        0x24 -> '&'
                        0x25 -> '*'
                        0x26 -> '('
                        else -> ('1' + (usageId - 0x1E))
                    }
                } else {
                    ('1' + (usageId - 0x1E))
                }
            }
            0x27 -> if (shift) ')' else '0'
            0x28, 0x58 -> '\n' // Enter / Keypad Enter
            0x2B -> '\n' // Tab acts as frame terminator for some readers
            0x2C -> ' '
            0x2D -> if (shift) '_' else '-'
            0x2E -> if (shift) '+' else '='
            0x2F -> if (shift) '{' else '['
            0x30 -> if (shift) '}' else ']'
            0x31 -> if (shift) '|' else '\\'
            0x33 -> if (shift) ':' else ';'
            0x36 -> if (shift) '<' else ','
            0x37 -> if (shift) '>' else '.'
            0x38 -> if (shift) '?' else '/'
            in 0x59..0x61 -> ('1' + (usageId - 0x59))
            0x62 -> '0'
            else -> null
        }
    }
}

/**
 * Automatically detects, connects, and reads USB QR Code & USB RFID readers upon plug-in.
 * Supports:
 * 1) USB HID Keyboard-Wedge scanners (HC-P10, 2D QR guns, 125kHz/13.56MHz RFID) via InputManager + KeyEvent burst capture
 * 2) USB-Serial / UART / CDC-ACM readers (CH340, CP210x, FTDI, PL2303, CDC)
 * 3) USB CCID readers (ACR122U, etc.) via APDU FF CA 00 00 00 polling
 * Explicitly skips USB Video (UVC) external cameras so cameras are never claimed.
 */
class UsbRfidReaderManager(
    context: Context,
    private val onCodeScanned: (code: String, isQrPayload: Boolean) -> Unit
) {
    constructor(context: Context, onUidScanned: (String) -> Unit) : this(
        context = context,
        onCodeScanned = { code, _ -> onUidScanned(code) }
    )

    companion object {
        private const val TAG = "UsbRfidManager"
        private const val ACTION_USB_PERMISSION = "com.example.absenku.USB_RFID_PERMISSION"
        private const val BURST_KEY_TIMEOUT_MS = 650L
        private const val FALLBACK_BURST_KEY_DELTA_MS = 380L
        private const val IDLE_FLUSH_DELAY_MS = 400L
        private const val HID_PROBE_SETTLE_MS = 1150L
        private const val PERMISSION_COOLDOWN_MS = 8_000L

        private val DEDICATED_SERIAL_VENDOR_IDS = setOf(
            0x1A86, // WCH CH340 / CH341
            0x10C4, // Silicon Labs CP210x
            0x0403, // FTDI FT232
            0x067B, // Prolific PL2303
            0x072F  // ACS ACR122U / CCID
        )

        private val SERIAL_VENDOR_IDS = DEDICATED_SERIAL_VENDOR_IDS + setOf(
            0x0483, // STMicroelectronics (CashCow / 2D scanners in HID or VCP)
            0x28E9, // GD32 (CashCow HC-P10 / 2D QR scanners)
            0x04D8, // Microchip
            0x0525, // Netchip / CDC 2D QR scanners
            0x27DD, // Generic 2D QR scanners
            0x2DD6, // SuperLead / 2D barcode scanner VID
            0x1EAB, // Newland / 2D barcode scanner VID
            0x05E0, // Symbol / Zebra
            0x0C2E, // Honeywell / Metrologic
            0x080C, // Datalogic
            0x05F9, // PSC / Datalogic
            0x0536, // HandHeld Products / Honeywell
            0x1504, // Opticon
            0x1C4F, // SiGma Micro / Generic 2D HID scanner
            0x1A2C, // China Resource Semico / HID scanner
            0x058F, // Alcor / HID scanner
            0x04B4, // Cypress
            0x04D9, // Holtek
            0x258A, // Sino Wealth
            0x26F1, // Generic 2D scanner MCU
            0x0416, // Winbond / Nuvoton
            0x16C0, // V-USB HID
            0x3203, // Generic barcode scanner
            0x2010, // Generic 2D scanner
            0x0603, // Novatek / generic HID
            0x18F8, // Generic HID
            0xFFFF  // Generic 125kHz/13.56MHz USB RFID
        )

        fun isVideoOrNonRfidDevice(device: UsbDevice): Boolean {
            if (device.deviceClass == UsbConstants.USB_CLASS_VIDEO ||
                device.deviceClass == UsbConstants.USB_CLASS_HUB ||
                device.deviceClass == UsbConstants.USB_CLASS_PRINTER
            ) {
                return true
            }
            var hasScannerInterface = false
            var hasAudioOrStorage = false
            for (i in 0 until device.interfaceCount) {
                val cls = device.getInterface(i).interfaceClass
                if (cls == UsbConstants.USB_CLASS_VIDEO ||
                    cls == UsbConstants.USB_CLASS_HUB ||
                    cls == UsbConstants.USB_CLASS_PRINTER
                ) {
                    return true
                }
                if (cls == UsbConstants.USB_CLASS_HID ||
                    cls == UsbConstants.USB_CLASS_COMM ||
                    cls == UsbConstants.USB_CLASS_CDC_DATA ||
                    cls == UsbConstants.USB_CLASS_CSCID
                ) {
                    hasScannerInterface = true
                } else if (cls == UsbConstants.USB_CLASS_AUDIO ||
                    cls == UsbConstants.USB_CLASS_MASS_STORAGE
                ) {
                    hasAudioOrStorage = true
                }
            }
            if ((device.deviceClass == UsbConstants.USB_CLASS_AUDIO ||
                    device.deviceClass == UsbConstants.USB_CLASS_MASS_STORAGE ||
                    hasAudioOrStorage) && !hasScannerInterface
            ) {
                return true
            }
            return false
        }

        fun isLikelyRfidUsbDevice(device: UsbDevice): Boolean {
            if (isVideoOrNonRfidDevice(device)) return false
            if (device.vendorId in SERIAL_VENDOR_IDS) return true
            for (i in 0 until device.interfaceCount) {
                val cls = device.getInterface(i).interfaceClass
                if (cls == UsbConstants.USB_CLASS_COMM ||
                    cls == UsbConstants.USB_CLASS_CDC_DATA ||
                    cls == UsbConstants.USB_CLASS_HID ||
                    cls == UsbConstants.USB_CLASS_CSCID ||
                    cls == UsbConstants.USB_CLASS_VENDOR_SPEC
                ) {
                    return true
                }
            }
            return false
        }
    }

    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val inputManager = appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow(UsbReaderStatus())
    val status: StateFlow<UsbReaderStatus> = _status.asStateFlow()

    private val activeReaders = ConcurrentHashMap<Int, ReaderSession>()
    private val lastPermissionReqAt = ConcurrentHashMap<Int, Long>()
    private val firstHidSeenAt = ConcurrentHashMap<Int, Long>()
    private val deniedDeviceKeys = ConcurrentHashMap.newKeySet<String>()
    private var receiverRegistered = false
    private var inputListenerRegistered = false

    private fun deviceKey(device: UsbDevice): String =
        "${device.vendorId}:${device.productId}:${device.deviceName}"

    // Keyboard-wedge hardware KeyEvent accumulator
    private val keyBuffer = StringBuilder()
    private val consumedDownKeyCodes = HashSet<Int>()
    private var lastKeyEventAtMs = 0L
    private var burstStartAtMs = 0L
    private var rapidKeyStreak = 0
    private var consumeNextTerminatorUp = false
    private var suppressTerminatorUntilMs = 0L
    private var shiftLeftHeld = false
    private var shiftRightHeld = false

    private val idleFlushRunnable = Runnable {
        flushBufferedHardwareKeys()
    }

    private val delayedRefreshRunnable = Runnable {
        refreshConnectedDevices()
    }

    private fun clearShiftState() {
        shiftLeftHeld = false
        shiftRightHeld = false
    }

    private fun flushBufferedHardwareKeys() {
        val raw = keyBuffer.toString()
        val elapsedMs = System.currentTimeMillis() - burstStartAtMs
        val cleanLen = raw.trim().length
        val looksLikeScan = cleanLen >= 3 && (
            rapidKeyStreak >= 1 ||
                raw.trim().startsWith("ABSENKU", ignoreCase = true) ||
                raw.trim().startsWith("]") ||
                raw.trim().startsWith("http", ignoreCase = true) ||
                (cleanLen >= 5 && elapsedMs <= 2_200L)
            )
        keyBuffer.clear()
        rapidKeyStreak = 0
        consumeNextTerminatorUp = false
        clearShiftState()
        if (looksLikeScan) {
            val parsed = UsbRfidParser.parseScannedPayload(raw)
            if (parsed != null && parsed.code.length >= 3) {
                suppressTerminatorUntilMs = System.currentTimeMillis() + 500L
                emitParsedScan(parsed.code, parsed.isQrPayload)
            }
        }
    }

    private data class ReaderSession(
        val device: UsbDevice,
        val connection: UsbDeviceConnection,
        val usbInterface: UsbInterface,
        val controlInterface: UsbInterface? = null,
        @Volatile var running: Boolean = true
    )

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    device?.let {
                        deniedDeviceKeys.remove(deviceKey(it))
                        firstHidSeenAt[it.deviceId] = System.currentTimeMillis()
                        onDeviceAttached(it)
                    }
                    refreshConnectedDevices()
                    mainHandler.removeCallbacks(delayedRefreshRunnable)
                    mainHandler.postDelayed(delayedRefreshRunnable, HID_PROBE_SETTLE_MS + 80L)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    device?.let {
                        lastPermissionReqAt.remove(it.deviceId)
                        firstHidSeenAt.remove(it.deviceId)
                        deniedDeviceKeys.remove(deviceKey(it))
                        closeDeviceSession(it.deviceId)
                    }
                    refreshConnectedDevices()
                }
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (device != null) {
                        if (granted) {
                            lastPermissionReqAt.remove(device.deviceId)
                            deniedDeviceKeys.remove(deviceKey(device))
                            val matchedInput = hasMatchingKeyboardInputDevice(device)
                            val hidNames = detectExternalKeyboardWedgeNames()
                            if (!isPureHidKeyboardWedgeDevice(device, hidNames.size, matchedInput)) {
                                openDeviceSession(device)
                            }
                        } else {
                            deniedDeviceKeys.add(deviceKey(device))
                            Log.w(TAG, "USB permission denied for ${device.deviceId}")
                        }
                    }
                    refreshConnectedDevices()
                }
            }
        }
    }

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshConnectedDevices()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshConnectedDevices()
        override fun onInputDeviceChanged(deviceId: Int) = refreshConnectedDevices()
    }

    fun start() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
                addAction(ACTION_USB_PERMISSION)
            }
            ContextCompat.registerReceiver(
                appContext,
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
        if (!inputListenerRegistered) {
            try {
                inputManager?.registerInputDeviceListener(inputDeviceListener, mainHandler)
                inputListenerRegistered = true
            } catch (_: Exception) {
            }
        }
        refreshConnectedDevices()
    }

    fun stop() {
        mainHandler.removeCallbacks(idleFlushRunnable)
        mainHandler.removeCallbacks(delayedRefreshRunnable)
        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(usbReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
        if (inputListenerRegistered) {
            try {
                inputManager?.unregisterInputDeviceListener(inputDeviceListener)
            } catch (_: Exception) {
            }
            inputListenerRegistered = false
        }
        activeReaders.keys.toList().forEach { closeDeviceSession(it) }
    }

    fun handleAttachIntent(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
        device?.let {
            firstHidSeenAt[it.deviceId] = System.currentTimeMillis()
            onDeviceAttached(it)
        }
        refreshConnectedDevices()
        mainHandler.removeCallbacks(delayedRefreshRunnable)
        mainHandler.postDelayed(delayedRefreshRunnable, HID_PROBE_SETTLE_MS + 80L)
    }

    private fun isCandidateScannerInputDevice(dev: InputDevice): Boolean {
        val isKeyboard = (dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
        val isExternalFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            dev.isExternal
        } else {
            !dev.isVirtual && dev.id > 0 && isKeyboard &&
                (dev.vendorId != 0 || dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC)
        }
        return UsbRfidParser.isScannerInputDeviceMetadata(
            name = dev.name.orEmpty(),
            isVirtual = dev.isVirtual || dev.id <= 0,
            isExternal = isExternalFlag,
            vendorId = dev.vendorId,
            productId = dev.productId,
            sources = dev.sources
        )
    }

    private fun isDedicatedHardwareScanner(dev: InputDevice?): Boolean {
        if (dev == null || !isCandidateScannerInputDevice(dev)) return false
        if (dev.vendorId in SERIAL_VENDOR_IDS) return true
        val n = dev.name.orEmpty()
        if (UsbRfidParser.EXPLICIT_SCANNER_NAME_KEYWORDS.any { kw ->
                kw != "usb" && kw != "hid" && n.contains(kw, ignoreCase = true)
            }
        ) {
            return true
        }
        val mgr = usbManager
        if (mgr != null && dev.vendorId != 0) {
            val matchedUsb = mgr.deviceList.values.any { usbDev ->
                usbDev.vendorId == dev.vendorId &&
                    (dev.productId == 0 || usbDev.productId == dev.productId) &&
                    isLikelyRfidUsbDevice(usbDev)
            }
            if (matchedUsb) return true
        }
        return false
    }

    private fun hasMatchingKeyboardInputDevice(device: UsbDevice): Boolean {
        val mgr = inputManager ?: return false
        val usbTokens = listOfNotNull(device.productName, device.manufacturerName)
            .flatMap { it.split(' ', '-', '_', ':') }
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
            .toSet()
        val hasOnlyHid = (0 until device.interfaceCount).all {
            device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_HID
        }
        for (id in mgr.inputDeviceIds) {
            val inputDev = mgr.getInputDevice(id) ?: continue
            if (!isCandidateScannerInputDevice(inputDev)) continue
            val isKeyboard = (inputDev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
            if (!isKeyboard) continue
            if (device.vendorId != 0 && inputDev.vendorId == device.vendorId &&
                (device.productId == 0 || inputDev.productId == device.productId)
            ) {
                return true
            }
            val inputNameLower = inputDev.name.orEmpty().lowercase()
            if (usbTokens.any { token -> inputNameLower.contains(token) }) {
                return true
            }
            val isExternalFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                inputDev.isExternal
            } else {
                !inputDev.isVirtual && inputDev.id > 0
            }
            if (hasOnlyHid && isExternalFlag) {
                return true
            }
        }
        return false
    }

    /**
     * Returns true when a USB device operates as a standard HID keyboard-wedge reader
     * so we must NOT claim its USB interface via UsbHost (which would detach the kernel usbhid driver
     * or spam Android USB permission popups on composite HID devices).
     */
    private fun isPureHidKeyboardWedgeDevice(
        device: UsbDevice,
        hidKeyboardCount: Int,
        hasMatchingKernelKeyboard: Boolean = hasMatchingKeyboardInputDevice(device)
    ): Boolean {
        var hasInEndpointInterface = false
        var hasBootKeyboardInterface = false
        var hasNonHidDataInterface = false
        var allBootKeyboard = true
        var anyHid = false
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            var hasIn = false
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.direction == UsbConstants.USB_DIR_IN &&
                    (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK || ep.type == UsbConstants.USB_ENDPOINT_XFER_INT)
                ) {
                    hasIn = true
                    break
                }
            }
            if (!hasIn) continue
            hasInEndpointInterface = true
            if (intf.interfaceClass == UsbConstants.USB_CLASS_HID) {
                anyHid = true
                if (UsbRfidParser.isHidKeyboardInterface(
                        intf.interfaceClass,
                        intf.interfaceSubclass,
                        intf.interfaceProtocol
                    )
                ) {
                    hasBootKeyboardInterface = true
                } else {
                    allBootKeyboard = false
                }
            } else {
                hasNonHidDataInterface = true
                allBootKeyboard = false
            }
        }
        if (device.vendorId in DEDICATED_SERIAL_VENDOR_IDS && !(allBootKeyboard && anyHid)) return false
        if (!hasInEndpointInterface) return hidKeyboardCount > 0 || hasMatchingKernelKeyboard
        if (allBootKeyboard && anyHid) return true
        // Android kernel usbhid already exposed a keyboard InputDevice for this USB HID device and there are no serial/CDC interfaces
        if (hasMatchingKernelKeyboard && !hasNonHidDataInterface) return true
        // Composite HID Boot Keyboard + auxiliary vendor config interface: InputManager handles keyboard-wedge cleanly
        if (hasBootKeyboardInterface && !hasNonHidDataInterface) return true
        return false
    }

    fun refreshConnectedDevices(forceUserPrompt: Boolean = false) {
        if (forceUserPrompt) {
            deniedDeviceKeys.clear()
        }
        val hidKeyboardNames = detectExternalKeyboardWedgeNames()
        val mgr = usbManager
        var awaitingPerm = false
        var scheduleSettleCheck = false
        val readyHostNames = mutableListOf<String>()
        val pendingNames = mutableListOf<String>()
        val now = System.currentTimeMillis()

        if (mgr != null) {
            val attached = mgr.deviceList.values.filter { isLikelyRfidUsbDevice(it) }
            val attachedIds = attached.map { it.deviceId }.toSet()
            activeReaders.keys.filter { it !in attachedIds }.forEach { closeDeviceSession(it) }
            firstHidSeenAt.keys.filter { it !in attachedIds }.forEach { firstHidSeenAt.remove(it) }

            for (dev in attached) {
                val label = dev.productName?.takeIf { it.isNotBlank() }
                    ?: dev.manufacturerName?.takeIf { it.isNotBlank() }
                    ?: "USB Scanner/RFID (${dev.vendorId})"
                val matchedKernelKb = hasMatchingKeyboardInputDevice(dev)
                if (isPureHidKeyboardWedgeDevice(dev, hidKeyboardNames.size, matchedKernelKb)) {
                    // Let Android kernel InputManager/KeyEvent handle HID keyboard-wedge readers cleanly
                    readyHostNames.add(label)
                    continue
                }
                // Give InputManager a generous settle window on freshly attached HID-only devices before claiming UsbHost
                val hasOnlyHid = (0 until dev.interfaceCount).all {
                    dev.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_HID
                }
                if (hasOnlyHid && !forceUserPrompt) {
                    val firstSeen = firstHidSeenAt.putIfAbsent(dev.deviceId, now) ?: now
                    if (now - firstSeen < HID_PROBE_SETTLE_MS) {
                        scheduleSettleCheck = true
                        pendingNames.add(label)
                        continue
                    }
                }
                if (!activeReaders.containsKey(dev.deviceId)) {
                    if (mgr.hasPermission(dev)) {
                        deniedDeviceKeys.remove(deviceKey(dev))
                        openDeviceSession(dev)
                    } else if (forceUserPrompt || !deniedDeviceKeys.contains(deviceKey(dev))) {
                        awaitingPerm = true
                        pendingNames.add(label)
                        requestUsbPermission(dev, force = forceUserPrompt)
                    } else {
                        pendingNames.add(label)
                    }
                }
                if (activeReaders.containsKey(dev.deviceId)) {
                    readyHostNames.add(label)
                }
            }
        }

        if (scheduleSettleCheck) {
            mainHandler.removeCallbacks(delayedRefreshRunnable)
            mainHandler.postDelayed(delayedRefreshRunnable, HID_PROBE_SETTLE_MS)
        }

        val allReadyNames = (readyHostNames + hidKeyboardNames).distinct()
        val displayNames = if (allReadyNames.isNotEmpty()) allReadyNames else pendingNames.distinct()
        val mode = when {
            activeReaders.isNotEmpty() && hidKeyboardNames.isNotEmpty() -> "USB Host + HID QR/RFID Auto"
            activeReaders.isNotEmpty() -> "USB Serial / HID-POS Auto"
            hidKeyboardNames.isNotEmpty() || readyHostNames.isNotEmpty() -> "USB HID Keyboard Auto"
            awaitingPerm -> "Menunggu izin akses USB..."
            scheduleSettleCheck -> "Mengenali USB Scanner..."
            pendingNames.isNotEmpty() -> "Klik Cek USB untuk izin perangkat"
            else -> "Belum terdeteksi (colokkan via OTG)"
        }

        val prev = _status.value
        _status.value = prev.copy(
            connected = allReadyNames.isNotEmpty() || activeReaders.isNotEmpty(),
            deviceName = displayNames.joinToString(", "),
            modeLabel = mode,
            awaitingPermission = awaitingPerm
        )
    }

    private fun detectExternalKeyboardWedgeNames(): List<String> {
        val mgr = inputManager ?: return emptyList()
        val names = mutableListOf<String>()
        for (id in mgr.inputDeviceIds) {
            val dev = mgr.getInputDevice(id) ?: continue
            if (isCandidateScannerInputDevice(dev)) {
                val isKeyboard = (dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
                val isExternal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) dev.isExternal else false
                val hasHardwareVendor = dev.vendorId != 0 && dev.productId != 0
                val n = dev.name.orEmpty().trim()
                val hasScannerKeyword = UsbRfidParser.EXPLICIT_SCANNER_NAME_KEYWORDS.any { n.contains(it, ignoreCase = true) } ||
                    n.contains("reader", true) || n.contains("2d", true)
                val isAlphabeticExternal = isKeyboard &&
                    (isExternal || hasHardwareVendor || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) &&
                    dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                if (isExternal || hasHardwareVendor || isAlphabeticExternal || (isKeyboard && hasScannerKeyword)) {
                    names.add(n.ifEmpty { "USB Scanner (${dev.vendorId})" })
                }
            }
        }
        return names
    }

    private fun onDeviceAttached(device: UsbDevice) {
        if (!isLikelyRfidUsbDevice(device)) return
        val hidKeyboardNames = detectExternalKeyboardWedgeNames()
        if (isPureHidKeyboardWedgeDevice(device, hidKeyboardNames.size)) return
        val hasOnlyHid = (0 until device.interfaceCount).all {
            device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_HID
        }
        if (hasOnlyHid) {
            firstHidSeenAt.putIfAbsent(device.deviceId, System.currentTimeMillis())
            return
        }
        val mgr = usbManager ?: return
        if (mgr.hasPermission(device)) {
            openDeviceSession(device)
        } else {
            requestUsbPermission(device, force = true)
        }
    }

    private fun requestUsbPermission(device: UsbDevice, force: Boolean = false) {
        val mgr = usbManager ?: return
        val now = System.currentTimeMillis()
        val lastReq = lastPermissionReqAt[device.deviceId] ?: 0L
        if (!force && (now - lastReq) < PERMISSION_COOLDOWN_MS) {
            return
        }
        lastPermissionReqAt[device.deviceId] = now
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        try {
            val pi = PendingIntent.getBroadcast(appContext, device.deviceId, intent, flags)
            mgr.requestPermission(device, pi)
        } catch (e: Exception) {
            Log.w(TAG, "requestPermission failed", e)
        }
    }

    private fun openDeviceSession(device: UsbDevice) {
        val mgr = usbManager ?: return
        if (activeReaders.containsKey(device.deviceId)) return
        if (!isLikelyRfidUsbDevice(device)) return
        val conn = mgr.openDevice(device) ?: return

        data class InterfaceCandidate(
            val priority: Int,
            val intf: UsbInterface,
            val inEp: UsbEndpoint,
            val outEp: UsbEndpoint?
        )

        val candidates = mutableListOf<InterfaceCandidate>()
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            val priority = UsbRfidParser.selectPreferredInterfacePriority(
                intf.interfaceClass,
                intf.interfaceSubclass,
                intf.interfaceProtocol
            )
            if (priority < 0) continue

            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.direction == UsbConstants.USB_DIR_IN &&
                    (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK || ep.type == UsbConstants.USB_ENDPOINT_XFER_INT)
                ) {
                    if (inEp == null || ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        inEp = ep
                    }
                } else if (ep.direction == UsbConstants.USB_DIR_OUT &&
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
                ) {
                    if (outEp == null) outEp = ep
                }
            }
            if (inEp != null) {
                candidates.add(InterfaceCandidate(priority, intf, inEp, outEp))
            }
        }

        val best = candidates.minByOrNull { it.priority }
        if (best == null) {
            conn.close()
            return
        }
        val chosenInterface = best.intf
        val inEndpoint = best.inEp
        val outEndpoint = best.outEp
        val isCcidMode = (chosenInterface.interfaceClass == UsbConstants.USB_CLASS_CSCID ||
            (device.vendorId == 0x072F && outEndpoint != null))
        val isHidMode = chosenInterface.interfaceClass == UsbConstants.USB_CLASS_HID

        if (!conn.claimInterface(chosenInterface, true)) {
            conn.close()
            return
        }

        var commControlInterface: UsbInterface? = null
        if (!isCcidMode && !isHidMode && chosenInterface.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA) {
            for (i in 0 until device.interfaceCount) {
                val candIntf = device.getInterface(i)
                if (candIntf.interfaceClass == UsbConstants.USB_CLASS_COMM && candIntf.id != chosenInterface.id) {
                    if (conn.claimInterface(candIntf, true)) {
                        commControlInterface = candIntf
                    }
                    break
                }
            }
        }

        val hintName = listOfNotNull(device.productName, device.manufacturerName).joinToString(" ").lowercase()
        var currentBaud = if (hintName.contains("hc-p10") || hintName.contains("c-p10") || hintName.contains("2d") ||
            hintName.contains("qr") || hintName.contains("barcode") || hintName.contains("cashcow")
        ) {
            115200
        } else {
            9600
        }

        if (!isCcidMode && !isHidMode) {
            configureSerialIfNeeded(device, conn, commControlInterface ?: chosenInterface, currentBaud)
        } else if (isHidMode) {
            try {
                // HID SET_IDLE(0) so USB HID-POS / scanner endpoints immediately report data
                conn.controlTransfer(0x21, 0x0A, 0, chosenInterface.id, null, 0, 200)
            } catch (_: Exception) {
            }
        }

        val session = ReaderSession(device, conn, chosenInterface, commControlInterface)
        activeReaders[device.deviceId] = session

        thread(isDaemon = true, name = "UsbRfidReader-${device.deviceId}") {
            val buf = ByteArray(maxOf(inEndpoint.maxPacketSize, 256))
            val transferLen = UsbRfidParser.computeTransferLength(
                endpointType = inEndpoint.type,
                maxPacketSize = inEndpoint.maxPacketSize,
                bufferCapacity = buf.size
            )
            val carry = StringBuilder()
            val prevHidKeys = LinkedHashSet<Int>()
            var lastDataAtMs = 0L
            var garbageBytesCount = 0
            var firstGarbageAtMs = 0L
            try {
                fun handleReadBytes(read: Int, now: Long) {
                    lastDataAtMs = now
                    if (isHidMode && UsbRfidParser.isLikelyHidBootKeyboardReport(buf, read)) {
                        val scannedList = UsbRfidParser.decodeHidKeyboardReportParsed(buf, prevHidKeys, carry, read)
                        for (item in scannedList) {
                            emitParsedScan(item.code, item.isQrPayload, device.productName)
                        }
                    } else {
                        val text = if (isHidMode) {
                            UsbRfidParser.extractHidPosText(buf, read)
                        } else {
                            String(buf, 0, read, Charsets.UTF_8)
                        }
                        val scannedList = UsbRfidParser.extractParsedLines(text, carry)
                        if (scannedList.isNotEmpty()) {
                            garbageBytesCount = 0
                            firstGarbageAtMs = 0L
                            for (item in scannedList) {
                                emitParsedScan(item.code, item.isQrPayload, device.productName)
                            }
                        } else if (!isHidMode && text.isNotEmpty()) {
                            val printable = text.count { !it.isISOControl() && it.code in 0x20..0x7E }
                            if (printable < text.length / 2) {
                                if (firstGarbageAtMs == 0L) firstGarbageAtMs = now
                                garbageBytesCount += text.length
                                if (garbageBytesCount >= 4 && (now - firstGarbageAtMs) >= 350L) {
                                    currentBaud = if (currentBaud == 9600) 115200 else 9600
                                    configureSerialIfNeeded(device, conn, commControlInterface ?: chosenInterface, currentBaud)
                                    carry.clear()
                                    garbageBytesCount = 0
                                    firstGarbageAtMs = 0L
                                }
                            }
                        }
                    }
                }

                fun flushUsbCarryIfIdle(now: Long) {
                    if (carry.isNotEmpty() && lastDataAtMs > 0L && (now - lastDataAtMs) >= IDLE_FLUSH_DELAY_MS) {
                        val flushed = UsbRfidParser.flushCarryBuffer(carry)
                        lastDataAtMs = 0L
                        if (flushed != null) {
                            garbageBytesCount = 0
                            emitParsedScan(flushed.code, flushed.isQrPayload, device.productName)
                        }
                    }
                }

                if (isCcidMode && outEndpoint != null) {
                    runCcidPollingLoop(session, conn, inEndpoint, outEndpoint, buf)
                } else {
                    var ranAsyncIntLoop = false
                    if (inEndpoint.type == UsbConstants.USB_ENDPOINT_XFER_INT &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ) {
                        val usbReq = UsbRequest()
                        if (usbReq.initialize(conn, inEndpoint)) {
                            val directBuf = ByteBuffer.allocateDirect(transferLen.coerceAtLeast(8))
                            try {
                                if (usbReq.queue(directBuf)) {
                                    ranAsyncIntLoop = true
                                    while (session.running) {
                                        val completed = try {
                                            conn.requestWait(260)
                                        } catch (_: TimeoutException) {
                                            null
                                        }
                                        val now = System.currentTimeMillis()
                                        if (completed === usbReq) {
                                            directBuf.flip()
                                            val read = directBuf.remaining().coerceIn(0, buf.size)
                                            if (read > 0) {
                                                directBuf.get(buf, 0, read)
                                                handleReadBytes(read, now)
                                            }
                                            directBuf.clear()
                                            if (session.running && !usbReq.queue(directBuf)) {
                                                break
                                            }
                                        } else {
                                            flushUsbCarryIfIdle(now)
                                        }
                                    }
                                }
                            } finally {
                                try { usbReq.cancel() } catch (_: Exception) {}
                                try { usbReq.close() } catch (_: Exception) {}
                            }
                        }
                    }
                    if (!ranAsyncIntLoop) {
                        while (session.running) {
                            val read = conn.bulkTransfer(inEndpoint, buf, transferLen, 220)
                            val now = System.currentTimeMillis()
                            if (read > 0) {
                                handleReadBytes(read, now)
                            } else {
                                flushUsbCarryIfIdle(now)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "USB reader loop ended for ${device.deviceId}: ${e.message}")
            } finally {
                closeDeviceSession(device.deviceId)
                mainHandler.post { refreshConnectedDevices() }
            }
        }
    }

    private fun runCcidPollingLoop(
        session: ReaderSession,
        conn: UsbDeviceConnection,
        inEp: UsbEndpoint,
        outEp: UsbEndpoint,
        buf: ByteArray
    ) {
        var seq = 1
        var lastEmittedUid = ""
        var lastEmittedAt = 0L

        val inXferLen = UsbRfidParser.computeTransferLength(inEp.type, inEp.maxPacketSize, buf.size)
        // PC_to_RDR_IccPowerOn (0x62) to wake slot 0
        val powerOn = byteArrayOf(0x62, 0x00, 0x00, 0x00, 0x00, 0x00, (seq++ and 0xFF).toByte(), 0x01, 0x00, 0x00)
        conn.bulkTransfer(outEp, powerOn, powerOn.size, 500)
        conn.bulkTransfer(inEp, buf, inXferLen, 400)

        // CCID PC_to_RDR_XfrBlock (0x6F) with APDU FF CA 00 00 00 (Get Card UID)
        while (session.running) {
            val bSeq = (seq++ and 0xFF).toByte()
            val xfrGetUid = byteArrayOf(
                0x6F, 0x05, 0x00, 0x00, 0x00, 0x00, bSeq, 0x00, 0x00, 0x00,
                0xFF.toByte(), 0xCA.toByte(), 0x00, 0x00, 0x00
            )
            val sent = conn.bulkTransfer(outEp, xfrGetUid, xfrGetUid.size, 400)
            if (sent > 0) {
                val read = conn.bulkTransfer(inEp, buf, inXferLen, 450)
                if (read > 0) {
                    val uid = UsbRfidParser.extractCcidUidHex(buf, read)
                    val now = System.currentTimeMillis()
                    if (uid != null && (uid != lastEmittedUid || (now - lastEmittedAt) > 1_800L)) {
                        lastEmittedUid = uid
                        lastEmittedAt = now
                        emitParsedScan(uid, isQrPayload = false)
                    } else if (uid == null) {
                        lastEmittedUid = ""
                    }
                }
            }
            Thread.sleep(320)
        }
    }

    private fun configureSerialIfNeeded(
        device: UsbDevice,
        conn: UsbDeviceConnection,
        intf: UsbInterface,
        baudRate: Int = 9600
    ) {
        val is115200 = baudRate >= 115200
        try {
            when (device.vendorId) {
                0x1A86 -> { // CH340/CH341 8N1
                    conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, 500)
                    val valBaud = if (is115200) 0xCC03 else 0xB202
                    conn.controlTransfer(0x40, 0x9A, 0x1312, valBaud, null, 0, 500)
                    conn.controlTransfer(0x40, 0x9A, 0x0F2C, if (is115200) 0x000B else 0x0008, null, 0, 500)
                    conn.controlTransfer(0x40, 0xA4, 0x0000, 0, null, 0, 500)
                }
                0x10C4 -> { // CP210x 8N1 + DTR/RTS
                    conn.controlTransfer(0x41, 0x00, 0x0001, 0, null, 0, 500)
                    val baud = if (is115200) {
                        byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00) // 115200 LE
                    } else {
                        byteArrayOf(0x80.toByte(), 0x25, 0x00, 0x00) // 9600 LE
                    }
                    conn.controlTransfer(0x41, 0x1E, 0, 0, baud, 4, 500)
                    conn.controlTransfer(0x41, 0x07, 0x0303, 0, null, 0, 500)
                }
                0x0403 -> { // FTDI 8N1 + DTR/RTS
                    conn.controlTransfer(0x40, 0x00, 0x0000, 0, null, 0, 500)
                    val divisor = if (is115200) 0x001A else 0x4138
                    conn.controlTransfer(0x40, 0x03, divisor, 0, null, 0, 500)
                    conn.controlTransfer(0x40, 0x04, 0x0008, 0, null, 0, 500)
                    conn.controlTransfer(0x40, 0x01, 0x0303, 0, null, 0, 500)
                }
                0x067B -> { // Prolific PL2303 8N1
                    val dummy = ByteArray(1)
                    conn.controlTransfer(0xC0, 0x01, 0x8484, 0, dummy, 1, 500)
                    conn.controlTransfer(0x40, 0x01, 0x0404, 0, null, 0, 500)
                    conn.controlTransfer(0xC0, 0x01, 0x8484, 0, dummy, 1, 500)
                    conn.controlTransfer(0xC0, 0x01, 0x8383, 0, dummy, 1, 500)
                    val lineCoding = if (is115200) {
                        byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00, 0x00, 0x00, 0x08)
                    } else {
                        byteArrayOf(0x80.toByte(), 0x25, 0x00, 0x00, 0x00, 0x00, 0x08)
                    }
                    conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, 7, 500)
                    conn.controlTransfer(0x21, 0x22, 0x0003, 0, null, 0, 500)
                }
                else -> {
                    if (intf.interfaceClass == UsbConstants.USB_CLASS_COMM ||
                        intf.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                    ) {
                        val lineCoding = if (is115200) {
                            byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00, 0x00, 0x00, 0x08)
                        } else {
                            byteArrayOf(0x80.toByte(), 0x25, 0x00, 0x00, 0x00, 0x00, 0x08)
                        }
                        val ifIdx = if (intf.interfaceClass == UsbConstants.USB_CLASS_COMM) {
                            intf.id
                        } else if (intf.id > 0) {
                            intf.id - 1
                        } else {
                            0
                        }
                        conn.controlTransfer(0x21, 0x20, 0, ifIdx, lineCoding, 7, 500)
                        conn.controlTransfer(0x21, 0x22, 0x0003, ifIdx, null, 0, 500)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun closeDeviceSession(deviceId: Int) {
        val session = activeReaders.remove(deviceId) ?: return
        session.running = false
        try {
            session.controlInterface?.let { session.connection.releaseInterface(it) }
        } catch (_: Exception) {
        }
        try {
            session.connection.releaseInterface(session.usbInterface)
        } catch (_: Exception) {
        }
        try {
            session.connection.close()
        } catch (_: Exception) {
        }
    }

    /**
     * Captures high-speed keystrokes from plugged USB HID Keyboard-Wedge QR & RFID readers
     * (such as CashCow HC-P10, 2D barcode guns, and 125kHz/13.56MHz RFID readers)
     * regardless of which tab or button currently has focus, including scanners without Enter suffix.
     */
    fun onHardwareKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        // Never intercept Android system/navigation/volume/media keys
        when (code) {
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_CALL,
            KeyEvent.KEYCODE_ENDCALL,
            KeyEvent.KEYCODE_SEARCH,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_STOP -> return false
        }

        val dev = if (event.deviceId > 0) InputDevice.getDevice(event.deviceId) else null
        val isKnownScanner = dev != null && isCandidateScannerInputDevice(dev)
        val isDedicatedScanner = isDedicatedHardwareScanner(dev)
        val effectiveTimeoutMs = if (isKnownScanner) BURST_KEY_TIMEOUT_MS else FALLBACK_BURST_KEY_DELTA_MS

        if (code == KeyEvent.KEYCODE_SHIFT_LEFT) {
            if (event.action == KeyEvent.ACTION_DOWN) shiftLeftHeld = true
            else if (event.action == KeyEvent.ACTION_UP) shiftLeftHeld = false
            return false
        }
        if (code == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            if (event.action == KeyEvent.ACTION_DOWN) shiftRightHeld = true
            else if (event.action == KeyEvent.ACTION_UP) shiftRightHeld = false
            return false
        }
        if (code == KeyEvent.KEYCODE_CTRL_LEFT ||
            code == KeyEvent.KEYCODE_CTRL_RIGHT ||
            code == KeyEvent.KEYCODE_ALT_LEFT ||
            code == KeyEvent.KEYCODE_ALT_RIGHT ||
            code == KeyEvent.KEYCODE_META_LEFT ||
            code == KeyEvent.KEYCODE_META_RIGHT ||
            code == KeyEvent.KEYCODE_CAPS_LOCK ||
            code == KeyEvent.KEYCODE_NUM_LOCK ||
            code == KeyEvent.KEYCODE_SCROLL_LOCK
        ) {
            return false
        }

        val isCtrlStx = event.isCtrlPressed && code == KeyEvent.KEYCODE_B
        val isCtrlEtx = event.isCtrlPressed && code == KeyEvent.KEYCODE_C
        val isCtrlTerminator = event.isCtrlPressed &&
            (code == KeyEvent.KEYCODE_J || code == KeyEvent.KEYCODE_M)
        val isAsciiTerminator = event.unicodeChar == 10 || event.unicodeChar == 13
        val isDpadEnterDuringBurst = code == KeyEvent.KEYCODE_DPAD_CENTER &&
            isKnownScanner && keyBuffer.isNotEmpty()
        val isTerminator = (code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            code == KeyEvent.KEYCODE_TAB ||
            isDpadEnterDuringBurst ||
            isCtrlTerminator ||
            isCtrlEtx ||
            isAsciiTerminator)

        if (event.action == KeyEvent.ACTION_MULTIPLE) {
            val batch = event.characters
            if (!batch.isNullOrEmpty() && (isKnownScanner || batch.length >= 3)) {
                mainHandler.removeCallbacks(idleFlushRunnable)
                val now = System.currentTimeMillis()
                if (now - lastKeyEventAtMs > effectiveTimeoutMs) {
                    keyBuffer.clear()
                    consumedDownKeyCodes.clear()
                    rapidKeyStreak = 0
                    clearShiftState()
                    burstStartAtMs = now
                } else if (keyBuffer.isEmpty()) {
                    burstStartAtMs = now
                }
                lastKeyEventAtMs = now
                val emitted = UsbRfidParser.extractParsedLines(batch, keyBuffer)
                if (emitted.isNotEmpty()) {
                    rapidKeyStreak = 0
                    clearShiftState()
                    suppressTerminatorUntilMs = now + 500L
                    val hintName = dev?.name?.trim()?.takeIf { it.isNotEmpty() }
                    emitted.forEach { emitParsedScan(it.code, it.isQrPayload, hintName) }
                    return true
                }
                if (keyBuffer.length >= 3) {
                    rapidKeyStreak += batch.length
                    mainHandler.postDelayed(idleFlushRunnable, IDLE_FLUSH_DELAY_MS)
                    return true
                }
            }
            return false
        }

        val now = System.currentTimeMillis()
        if (event.action == KeyEvent.ACTION_UP) {
            if (consumedDownKeyCodes.remove(code)) {
                if (isTerminator) consumeNextTerminatorUp = false
                return true
            }
            if (isTerminator && (consumeNextTerminatorUp || now < suppressTerminatorUntilMs)) {
                consumeNextTerminatorUp = false
                return true
            }
            if (code == KeyEvent.KEYCODE_SPACE && (keyBuffer.isNotEmpty() || now < suppressTerminatorUntilMs)) {
                return true
            }
            return false
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false

        if (isCtrlStx) {
            mainHandler.removeCallbacks(idleFlushRunnable)
            keyBuffer.clear()
            consumedDownKeyCodes.clear()
            rapidKeyStreak = 0
            clearShiftState()
            burstStartAtMs = now
            lastKeyEventAtMs = now
            consumedDownKeyCodes.add(code)
            return true
        }

        // Ignore non-printable function/escape keys sent as prefix/suffix by some scanners without clearing buffer
        if ((code in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12) ||
            code == KeyEvent.KEYCODE_ESCAPE ||
            code == KeyEvent.KEYCODE_INSERT
        ) {
            if (isDedicatedScanner || keyBuffer.isNotEmpty() || now < suppressTerminatorUntilMs) {
                consumedDownKeyCodes.add(code)
                return true
            }
            return false
        }

        if (code == KeyEvent.KEYCODE_SPACE && keyBuffer.isEmpty() && now < suppressTerminatorUntilMs) {
            consumedDownKeyCodes.add(code)
            return true
        }

        val delta = now - lastKeyEventAtMs
        if (delta > effectiveTimeoutMs) {
            mainHandler.removeCallbacks(idleFlushRunnable)
            keyBuffer.clear()
            consumedDownKeyCodes.clear()
            rapidKeyStreak = 0
            clearShiftState()
            burstStartAtMs = now
        } else if (keyBuffer.isEmpty()) {
            burstStartAtMs = now
        }
        lastKeyEventAtMs = now

        if (isTerminator) {
            mainHandler.removeCallbacks(idleFlushRunnable)
            val bufferedRaw = keyBuffer.toString()
            val minLen = if (isKnownScanner) 2 else 3
            val parsed = UsbRfidParser.parseScannedPayload(bufferedRaw, minLength = minLen)
            val elapsedMs = now - burstStartAtMs
            val minStreak = if (isKnownScanner) 1 else 2
            val wasRapidBurst = rapidKeyStreak >= minStreak ||
                bufferedRaw.trim().startsWith("ABSENKU", ignoreCase = true) ||
                bufferedRaw.trim().startsWith("]") ||
                bufferedRaw.trim().startsWith("http", ignoreCase = true) ||
                ((parsed?.code?.length ?: 0) >= minLen && elapsedMs <= 2_500L)
            keyBuffer.clear()
            rapidKeyStreak = 0
            clearShiftState()
            if (parsed != null && parsed.code.length >= minLen && wasRapidBurst) {
                consumeNextTerminatorUp = true
                suppressTerminatorUntilMs = now + 500L
                consumedDownKeyCodes.add(code)
                val hintName = dev?.name?.trim()?.takeIf { it.isNotEmpty() }
                emitParsedScan(parsed.code, parsed.isQrPayload, hintName)
                return true
            }
            if (now < suppressTerminatorUntilMs || isDedicatedScanner) {
                consumeNextTerminatorUp = true
                consumedDownKeyCodes.add(code)
                return true
            }
            return false
        }

        // Never fall back to printable characters when Ctrl/Alt/Meta is held (e.g., Ctrl+B/Ctrl+C/Ctrl+A)
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return false
        }

        val hardwareShiftHeld = shiftLeftHeld || shiftRightHeld
        val effectiveShift = event.isShiftPressed || hardwareShiftHeld
        val rawUnicode = if (hardwareShiftHeld && !event.isShiftPressed) {
            event.getUnicodeChar(event.metaState or KeyEvent.META_SHIFT_ON)
        } else {
            event.unicodeChar
        } and 0x7FFFFFFF
        val ch = rawUnicode.takeIf { it > 0 && it != 10 && it != 13 }?.toChar()
            ?: UsbRfidParser.keyCodeToFallbackChar(code, effectiveShift)
        if (ch != null && !ch.isISOControl()) {
            if (delta <= effectiveTimeoutMs || keyBuffer.isEmpty()) {
                if (keyBuffer.isNotEmpty()) rapidKeyStreak++
                if (keyBuffer.length < 512) {
                    keyBuffer.append(ch)
                }
                mainHandler.removeCallbacks(idleFlushRunnable)
                val minIdleStreak = if (isKnownScanner) 1 else 2
                if (keyBuffer.length >= 3 &&
                    (rapidKeyStreak >= minIdleStreak ||
                        keyBuffer.toString().startsWith("ABSENKU", ignoreCase = true) ||
                        keyBuffer.toString().startsWith("]") ||
                        keyBuffer.length >= 4)
                ) {
                    mainHandler.postDelayed(idleFlushRunnable, IDLE_FLUSH_DELAY_MS)
                }
                val isHardwareExternal = dev != null && (
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) dev.isExternal else !dev.isVirtual) ||
                        (dev.vendorId != 0 && dev.productId != 0) ||
                        dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                    )
                if (isDedicatedScanner || rapidKeyStreak >= 2 || (isKnownScanner && isHardwareExternal && rapidKeyStreak >= 1)) {
                    consumedDownKeyCodes.add(code)
                    return true
                }
            }
        }
        return false
    }

    private fun emitParsedScan(rawCode: String, isQrPayload: Boolean, detectedDeviceName: String? = null) {
        val clean = if (isQrPayload) UsbRfidParser.normalizeQrPayload(rawCode) else RfidUidGenerator.normalizeUid(rawCode)
        if (clean.length < 2) return
        mainHandler.post {
            val prev = _status.value
            val resolvedName = prev.deviceName.ifBlank {
                detectedDeviceName?.ifBlank { null } ?: "USB HID Scanner Auto"
            }
            val resolvedMode = if (prev.connected && prev.modeLabel.isNotBlank() && !prev.modeLabel.startsWith("Belum")) {
                prev.modeLabel
            } else {
                "USB HID QR/RFID Auto"
            }
            _status.value = prev.copy(
                connected = true,
                deviceName = resolvedName,
                modeLabel = resolvedMode,
                lastReadUid = clean,
                lastReadAtMs = System.currentTimeMillis()
            )
            onCodeScanned(clean, isQrPayload)
        }
    }
}
