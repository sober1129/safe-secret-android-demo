package com.safesecret.nfcpocket

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.tech.Ndef
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

private const val SAMPLE_ID = "DEMO-ASSET-000"

class TagReaderActivity : Activity() {
    private val preferences by lazy { getSharedPreferences("test_labels", MODE_PRIVATE) }
    private val entries = sortedSetOf<String>()
    private var adapter: NfcAdapter? = null
    private var activeSession: Any? = null
    private lateinit var scan: Button
    private lateinit var status: TextView
    private lateinit var collection: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tag_reader)
        adapter = NfcAdapter.getDefaultAdapter(this)
        scan = findViewById(R.id.scan)
        status = findViewById(R.id.status)
        collection = findViewById(R.id.entries)
        entries.addAll(preferences.getStringSet("entries", emptySet()).orEmpty())
        renderEntries()

        scan.setOnClickListener {
            if (activeSession == null) {
                startScan()
            } else {
                stopScan()
                showAvailability()
            }
        }
        findViewById<Button>(R.id.sample).setOnClickListener {
            stopScan()
            saveEntry(SAMPLE_ID)
        }
    }

    override fun onResume() {
        super.onResume()
        showAvailability()
    }

    override fun onPause() {
        stopScan()
        super.onPause()
    }

    private fun showAvailability() {
        val nfc = adapter
        scan.isEnabled = nfc?.isEnabled == true
        status.setText(
            when {
                nfc == null -> R.string.no_nfc
                !scan.isEnabled -> R.string.nfc_disabled
                else -> R.string.ready
            }
        )
    }

    private fun startScan() {
        val nfc = adapter
        if (nfc?.isEnabled != true) {
            showAvailability()
            return
        }

        val session = Any()
        activeSession = session
        scan.setText(R.string.stop_scan)
        status.setText(R.string.scanning)
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V

        nfc.enableReaderMode(this, { tag ->
            val id = Ndef.get(tag)?.cachedNdefMessage?.records
                ?.firstNotNullOfOrNull(::testLabelId)
            runOnUiThread {
                if (activeSession === session) {
                    stopScan()
                    if (id == null) status.setText(R.string.unsupported_tag) else saveEntry(id)
                }
            }
        }, flags, null)
    }

    private fun stopScan() {
        if (activeSession == null) return

        activeSession = null
        adapter?.disableReaderMode(this)
        scan.setText(R.string.start_scan)
        scan.isEnabled = adapter?.isEnabled == true
    }

    private fun saveEntry(id: String) {
        val added = entries.add(id)
        if (added) {
            preferences.edit().putStringSet("entries", entries.toSet()).apply()
            renderEntries()
        }
        status.text = getString(if (added) R.string.added else R.string.duplicate, id)
    }

    private fun renderEntries() {
        collection.text = if (entries.isEmpty()) {
            getString(R.string.empty)
        } else {
            entries.joinToString("\n") { id ->
                if (id == SAMPLE_ID) getString(R.string.sample_entry, id) else id
            }
        }
    }
}
