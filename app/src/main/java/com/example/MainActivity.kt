package com.example

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UsbReaderStatus
import com.example.ui.AbsenKuApp
import com.example.ui.theme.AbsenKuTheme
import com.example.util.UsbRfidParser
import com.example.util.UsbRfidReaderManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class MainActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val _nfcTagFlow = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private val nfcTagFlow = _nfcTagFlow.asSharedFlow()
    private val _usbScanFlow = MutableSharedFlow<UsbRfidParser.ParsedUsbScan>(extraBufferCapacity = 16)
    private val usbScanFlow = _usbScanFlow.asSharedFlow()
    private lateinit var usbRfidManager: UsbRfidReaderManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        usbRfidManager = UsbRfidReaderManager(this) { code, isQrPayload ->
            _usbScanFlow.tryEmit(UsbRfidParser.ParsedUsbScan(code = code, isQrPayload = isQrPayload))
        }
        handleNfcIntent(intent)
        usbRfidManager.start()
        usbRfidManager.handleAttachIntent(intent)

        setContent {
            AbsenKuTheme {
                val usbStatus = usbRfidManager.status.collectAsStateWithLifecycle(initialValue = UsbReaderStatus())
                AbsenKuApp(
                    nfcTagFlow = nfcTagFlow,
                    usbScanFlow = usbScanFlow,
                    usbReaderStatus = usbStatus.value,
                    onRefreshUsbReader = { usbRfidManager.refreshConnectedDevices(forceUserPrompt = true) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::usbRfidManager.isInitialized) {
            usbRfidManager.refreshConnectedDevices()
        }
        val adapter = nfcAdapter ?: return
        if (adapter.isEnabled) {
            val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, flags)
            try {
                adapter.enableForegroundDispatch(this, pendingIntent, null, null)
            } catch (_: Exception) {
            }
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            nfcAdapter?.disableForegroundDispatch(this)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        if (::usbRfidManager.isInitialized) {
            usbRfidManager.stop()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNfcIntent(intent)
        usbRfidManager.handleAttachIntent(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::usbRfidManager.isInitialized && usbRfidManager.onHardwareKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleNfcIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED ||
            action == NfcAdapter.ACTION_NDEF_DISCOVERED
        ) {
            val tagBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)?.id
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG)?.id
            } ?: intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)

            if (tagBytes != null && tagBytes.isNotEmpty()) {
                val uidHex = tagBytes.joinToString("") { "%02X".format(it) }
                _nfcTagFlow.tryEmit(uidHex)
            }
        }
    }
}
