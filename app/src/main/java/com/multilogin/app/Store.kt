package com.multilogin.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Account(
    val id: String,
    val name: String,
    val service: String,
    val url: String
)

data class Service(val key: String, val label: String, val url: String, val color: Int)

object Services {
    val all = listOf(
        Service("muse", "Muse.ai", "https://muse.ai", 0xFFEC4899.toInt()),
        Service("fb", "Facebook", "https://www.facebook.com", 0xFF3B82F6.toInt()),
        Service("ig", "Instagram", "https://www.instagram.com", 0xFFE1306C.toInt()),
        Service("tiktok", "TikTok", "https://www.tiktok.com", 0xFF0891B2.toInt()),
        Service("x", "X / Twitter", "https://x.com", 0xFF64748B.toInt()),
        Service("yt", "YouTube", "https://www.youtube.com", 0xFFEF4444.toInt()),
        Service("wa", "WhatsApp Web", "https://web.whatsapp.com", 0xFF16A34A.toInt()),
        Service("tg", "Telegram Web", "https://web.telegram.org", 0xFF0284C7.toInt()),
        Service("custom", "Custom URL", "", 0xFF717171.toInt())
    )

    fun byKey(key: String): Service = all.firstOrNull { it.key == key } ?: all.last()
    fun indexOf(key: String): Int = all.indexOfFirst { it.key == key }.let { if (it < 0) all.size else it }
}

/** Urutan nama alami: muse2 sebelum muse10. */
fun naturalCompare(a: String, b: String): Int {
    fun chunks(s: String): List<Any> {
        val out = mutableListOf<Any>()
        var i = 0
        while (i < s.length) {
            if (s[i].isDigit()) {
                var j = i
                while (j < s.length && s[j].isDigit()) j++
                out.add(s.substring(i, j).trimStart('0').ifEmpty { "0" })
                i = j
            } else {
                var j = i
                while (j < s.length && !s[j].isDigit()) j++
                out.add(s.substring(i, j).lowercase())
                i = j
            }
        }
        return out
    }
    val ca = chunks(a)
    val cb = chunks(b)
    for (k in 0 until minOf(ca.size, cb.size)) {
        val x = ca[k]
        val y = cb[k]
        val xs = x as String
        val ys = y as String
        val c = if (
            xs.isNotEmpty() && ys.isNotEmpty() &&
            xs[0].isDigit() && ys[0].isDigit()
        ) {
            if (xs.length != ys.length) xs.length - ys.length else xs.compareTo(ys)
        } else {
            xs.compareTo(ys)
        }
        if (c != 0) return c
    }
    return ca.size - cb.size
}

object Store {
    private const val PREF = "accounts"
    private const val KEY = "list"

    fun load(ctx: Context): MutableList<Account> {
        val raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return mutableListOf()
        val list = mutableListOf<Account>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Account(
                        o.optString("id"),
                        o.optString("name"),
                        o.optString("service", "custom"),
                        o.optString("url")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list.filter { it.id.isNotBlank() && it.url.isNotBlank() }.toMutableList()
    }

    fun save(ctx: Context, list: List<Account>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("service", a.service)
                    .put("url", a.url)
            )
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun newId(): String = "p" + System.nanoTime().toString()
}
