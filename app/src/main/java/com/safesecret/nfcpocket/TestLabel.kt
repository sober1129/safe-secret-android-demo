package com.safesecret.nfcpocket

import android.nfc.NdefRecord

private val testLabelPattern = Regex("DEMO-ASSET-[0-9]{3}")

internal fun testLabelId(record: NdefRecord): String? {
    if (record.tnf != NdefRecord.TNF_WELL_KNOWN || !record.type.contentEquals(NdefRecord.RTD_TEXT)) {
        return null
    }

    val payload = record.payload
    if (payload.isEmpty()) return null

    val status = payload[0].toInt() and 0xff
    val textOffset = 1 + (status and 0x3f)
    if (textOffset >= payload.size) return null

    val charset = if (status and 0x80 == 0) Charsets.UTF_8 else Charsets.UTF_16
    val value = String(payload, textOffset, payload.size - textOffset, charset)
    return value.takeIf { testLabelPattern.matches(it) && it != "DEMO-ASSET-000" }
}
