package com.safesecret.nfcpocket

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

internal enum class PassType(
    val id: String,
    val nameRes: Int,
    val issuerRes: Int,
    val placeRes: Int,
    val iconRes: Int,
    val artworkRes: Int,
    val color: Int,
    val tint: Int,
) {
    OFFICE("office", R.string.wallet_card_title, R.string.wallet_issuer, R.string.site_name,
        R.drawable.ic_pass_office, R.drawable.card_scene_office, 0xFF18342B.toInt(), 0xFFDCE8D5.toInt()),
    PARKING("parking", R.string.parking_pass, R.string.wallet_issuer, R.string.parking_place,
        R.drawable.ic_pass_parking, R.drawable.card_scene_parking, 0xFF203449.toInt(), 0xFFDFE8F1.toInt()),
    LIBRARY("library", R.string.library_pass, R.string.library_issuer, R.string.library_place,
        R.drawable.ic_pass_library, R.drawable.card_scene_library, 0xFF4A2932.toInt(), 0xFFF5E2E3.toInt()),
    FITNESS("fitness", R.string.fitness_pass, R.string.fitness_issuer, R.string.fitness_place,
        R.drawable.ic_pass_fitness, R.drawable.card_scene_fitness, 0xFF4D3623.toInt(), 0xFFF0E5CF.toInt());

    companion object {
        fun fromId(id: String?) = values().firstOrNull { it.id == id }
    }
}

internal data class WalletPass(val type: PassType, val active: Boolean = true)

internal class WalletStore(private val preferences: SharedPreferences) {
    var cards: List<WalletPass> = load()
        private set

    fun add(type: PassType) {
        if (cards.none { it.type == type }) save(listOf(WalletPass(type)) + cards)
    }

    fun setActive(type: PassType, active: Boolean) {
        save(cards.map { if (it.type == type) it.copy(active = active) else it })
    }

    fun remove(type: PassType) = save(cards.filterNot { it.type == type })

    fun restore(pass: WalletPass, position: Int) {
        if (cards.none { it.type == pass.type }) {
            save(cards.toMutableList().apply { add(position.coerceIn(0, size), pass) })
        }
    }

    private fun load(): List<WalletPass> {
        val serialized = preferences.getString("cards", null)
        if (serialized == null) {
            return when (preferences.getString("state", null)) {
                "ACTIVE" -> listOf(WalletPass(PassType.OFFICE))
                "REVOKED" -> listOf(WalletPass(PassType.OFFICE, active = false))
                else -> emptyList()
            }
        }
        val entries = runCatching { JSONArray(serialized) }.getOrNull() ?: return emptyList()
        return (0 until entries.length()).mapNotNull { index ->
            val record = entries.optJSONObject(index) ?: return@mapNotNull null
            val type = PassType.fromId(record.optString("type")) ?: return@mapNotNull null
            WalletPass(type, record.optBoolean("active", false))
        }.distinctBy { it.type }
    }

    private fun save(updated: List<WalletPass>) {
        val entries = JSONArray()
        for (pass in updated) {
            entries.put(JSONObject().put("type", pass.type.id).put("active", pass.active))
        }
        preferences.edit().putString("cards", entries.toString()).remove("state").apply()
        cards = updated
    }
}
