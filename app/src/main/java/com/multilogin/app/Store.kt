package com.multilogin.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Account(
    val id: String,
    val name: String,
    val service: String,
    val url: String,
    val keepAlive: Boolean = false,
    val noPreload: Boolean = false,
    val bgActive: Boolean = false,
    val mobile: Boolean = false,
    val lastOpened: Long = 0L
) {
    /** Jalan di latar efektif: flag akun sendiri atau layanan chat yang memang harus hidup. */
    fun effectiveBg(): Boolean = bgActive || service == "wa" || service == "tg"
}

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
        Service("higgsfield", "Higgsfield AI", "https://higgsfield.ai/explore", 0xFF84CC16.toInt()),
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
                        o.optString("url"),
                        o.optBoolean("keepAlive", false),
                        o.optBoolean("noPreload", false),
                        o.optBoolean("bgActive", false),
                        o.optBoolean("mobile", false),
                        o.optLong("lastOpened", 0L)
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
                    .put("keepAlive", a.keepAlive)
                    .put("noPreload", a.noPreload)
                    .put("bgActive", a.bgActive)
                    .put("mobile", a.mobile)
                    .put("lastOpened", a.lastOpened)
            )
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun newId(): String = "p" + System.nanoTime().toString()

    /** Folder data WebView satu akun (suffix = id akun). */
    fun sessionDir(ctx: Context, id: String) =
        java.io.File(ctx.dataDir, "app_webview_$id")

    /** Total ukuran folder sesi akun (byte), untuk label dan diagnostik. */
    fun accountSize(ctx: Context, id: String): Long {
        var total = 0L
        fun walk(f: java.io.File) {
            if (f.isDirectory) f.listFiles()?.forEach { walk(it) } else total += f.length()
        }
        walk(sessionDir(ctx, id))
        return total
    }

    /** Hapus hanya folder cache di folder sesi. Cookie/login tidak ikut. */
    fun clearCache(ctx: Context, id: String) {
        val names = setOf("Cache", "Code Cache", "GPUCache", "ShaderCache", "DawnCache", "GrShaderCache")
        fun walk(f: java.io.File) {
            val kids = f.listFiles() ?: return
            for (k in kids) {
                if (k.isDirectory && k.name in names) k.deleteRecursively() else if (k.isDirectory) walk(k)
            }
        }
        walk(sessionDir(ctx, id))
    }
}

/** Setelan global performa & keamanan, disimpan di SharedPreferences terpisah. */
object Settings {
    private const val PREF = "settings"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getBool(ctx: Context, key: String, def: Boolean): Boolean =
        prefs(ctx).getBoolean(key, def)

    fun setBool(ctx: Context, key: String, v: Boolean) {
        prefs(ctx).edit().putBoolean(key, v).apply()
    }

    fun powerSaver(ctx: Context): Boolean = getBool(ctx, "power_saver", true)
    fun blockAutoplay(ctx: Context): Boolean = getBool(ctx, "block_autoplay", true)
    fun preloadLast(ctx: Context): Boolean = getBool(ctx, "preload_last", true)

    fun pinHash(ctx: Context): String = prefs(ctx).getString("pin_hash", "").orEmpty()
    fun lastId(ctx: Context): String = prefs(ctx).getString("last_id", "").orEmpty()
    fun setLastId(ctx: Context, id: String) {
        prefs(ctx).edit().putString("last_id", id).apply()
    }

    fun setPin(ctx: Context, pin: String) {
        val h = if (pin.isEmpty()) "" else hashPin(pin)
        prefs(ctx).edit().putString("pin_hash", h).apply()
    }

    fun checkPin(ctx: Context, pin: String): Boolean =
        pin.isNotEmpty() && hashPin(pin) == pinHash(ctx)

    /** Hash PIN lokal: FNV-1a berulang. Kunci layar pengaman, bukan enkripsi. */
    fun hashPin(pin: String): String {
        var h = 0xcbf29ce484222325uL.toLong()
        repeat(2000) {
            for (b in pin.toByteArray(Charsets.UTF_8)) {
                h = h xor (b.toLong() and 0xFF)
                h *= 0x100000001b3L
            }
            h = h xor 0x9e3779b97f4a7c15uL.toLong()
            h *= 0x100000001b3L
        }
        return java.lang.Long.toHexString(h).padStart(16, '0')
    }
}
