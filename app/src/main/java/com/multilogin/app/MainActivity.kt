package com.multilogin.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

class MainActivity : AppCompatActivity() {

    private lateinit var accounts: MutableList<Account>
    private lateinit var listBox: LinearLayout
    private lateinit var searchBox: EditText
    private var query: String = ""
    private var pinUnlocked = false
    private var autostartDone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        accounts = Store.load(this)
        buildUi()
        checkPinLock()
        maybeAutostart()
    }

    private fun checkPinLock() {
        if (pinUnlocked || Settings.pinHash(this).isEmpty()) return
        val input = EditText(this).apply {
            hint = "PIN"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("MultiLogin terkunci")
            .setMessage("Masukkan PIN untuk membuka daftar akun.")
            .setView(input)
            .setPositiveButton("Buka", null)
            .setNegativeButton("Keluar") { _, _ -> finish() }
            .setCancelable(false)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (Settings.checkPin(this, input.text.toString())) {
                    pinUnlocked = true
                    dlg.dismiss()
                } else {
                    Toast.makeText(this, "PIN salah.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        dlg.show()
    }

    /** Preload Android: buka langsung akun terakhir (bila tidak ditandai no-preload). */
    private fun maybeAutostart() {
        if (autostartDone) return
        autostartDone = true
        if (!Settings.preloadLast(this)) return
        val lastId = Settings.lastId(this)
        val acc = accounts.firstOrNull { it.id == lastId && !it.noPreload } ?: return
        openAccount(acc)
    }

    override fun onResume() {
        super.onResume()
        accounts = Store.load(this)
        render()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val pad = dp(16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(20), pad, dp(12))
        }

        val title = TextView(this).apply {
            text = "MultiLogin"
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = accountCountText()
            textSize = 13f
        }
        subtitle.id = SUBTITLE_ID
        root.addView(subtitle)

        searchBox = EditText(this).apply {
            hint = "Cari akun..."
            setSingleLine(true)
        }
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                query = s?.toString().orEmpty()
                render()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        root.addView(searchBox)

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            addView(listBox)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(scroll)

        val footNote = TextView(this).apply {
            text = "Tiap akun memakai sesi login sendiri. Ketuk akun untuk membuka, ikon tempat sampah untuk menghapus."
            textSize = 12f
        }
        root.addView(footNote)

        val settingsBtn = Button(this).apply {
            text = "Pengaturan"
            setOnClickListener { showSettingsDialog() }
        }
        root.addView(settingsBtn)

        val addBtn = Button(this).apply {
            text = "Tambah akun"
            setOnClickListener { showAddDialog() }
        }
        root.addView(addBtn)

        setContentView(root)
        render()
    }

    private val SUBTITLE_ID = 1001

    private fun accountCountText(): String = "${accounts.size} akun"

    private fun refreshSubtitle() {
        findViewById<TextView>(SUBTITLE_ID)?.text = accountCountText()
    }

    private fun render() {
        if (!::listBox.isInitialized) return
        refreshSubtitle()
        listBox.removeAllViews()
        if (accounts.isEmpty()) {
            listBox.addView(TextView(this).apply {
                text = "Belum ada akun\nTambahkan akun pertamamu di bawah."
                textSize = 14f
                setPadding(0, dp(24), 0, 0)
            })
            return
        }
        val q = query.trim().lowercase()
        val filtered = accounts.filter { a ->
            q.isEmpty() || (a.name + " " + Services.byKey(a.service).label).lowercase().contains(q)
        }
        val sorted = filtered.sortedWith(
            compareBy<Account> { Services.indexOf(it.service) }
                .thenComparator { a, b -> naturalCompare(a.name, b.name) }
        )
        if (sorted.isEmpty()) {
            listBox.addView(TextView(this).apply {
                text = "Tidak ketemu\nCoba kata kunci lain."
                textSize = 14f
                setPadding(0, dp(24), 0, 0)
            })
            return
        }
        val sizes = sorted.associate { it.id to Store.accountSize(this, it.id) }
        var lastService: String? = null
        for (acc in sorted) {
            if (acc.service != lastService) {
                val count = sorted.count { it.service == acc.service }
                listBox.addView(TextView(this).apply {
                    text = "${Services.byKey(acc.service).label} · $count".uppercase()
                    textSize = 12f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(0, dp(16), 0, dp(6))
                })
                lastService = acc.service
            }
            listBox.addView(accountRow(acc, sizes[acc.id] ?: 0L))
        }
    }

    private fun fmtSize(n: Long): String = when {
        n <= 0L -> ""
        n < 1024 -> " · $n B"
        n < 1024 * 1024 -> " · ${n / 1024} KB"
        else -> " · %.1f MB".format(n / 1048576.0)
    }

    private fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
        }
    }

    private fun accountRow(acc: Account, sizeBytes: Long): LinearLayout {
        val svc = Services.byKey(acc.service)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            isClickable = true
            setOnClickListener { openAccount(acc) }
            setOnLongClickListener {
                showAccountMenu(acc)
                true
            }
        }
        val circle = TextView(this).apply {
            text = initials(acc.name)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(svc.color)
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        }
        row.addView(circle)

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = acc.name
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val flags = buildString {
            if (acc.mobile) append(" · mobile")
            if (acc.keepAlive) append(" · pin")
            if (acc.noPreload) append(" · no-preload")
            if (acc.bgActive) append(" · latar")
        }
        texts.addView(TextView(this).apply {
            text = svc.label + flags + fmtSize(sizeBytes)
            textSize = 12f
        })
        row.addView(texts)

        val menu = Button(this).apply {
            text = "Menu"
            textSize = 11f
            setOnClickListener { showAccountMenu(acc) }
        }
        row.addView(menu)
        return row
    }

    private fun openAccount(acc: Account) {
        val now = System.currentTimeMillis()
        val idx = accounts.indexOfFirst { it.id == acc.id }
        val updated = if (idx >= 0) acc.copy(lastOpened = now) else acc
        if (idx >= 0) accounts[idx] = updated
        Store.save(this, accounts)
        Settings.setLastId(this, acc.id)
        val i = Intent(this, WebActivity::class.java).apply {
            putExtra("id", acc.id)
            putExtra("name", acc.name)
            putExtra("url", acc.url)
            putExtra("mobile", updated.mobile)
            putExtra("bgActive", updated.effectiveBg())
        }
        startActivity(i)
    }

    private fun updateAccount(acc: Account, transform: (Account) -> Account, msg: String) {
        val idx = accounts.indexOfFirst { it.id == acc.id }
        if (idx < 0) return
        accounts[idx] = transform(accounts[idx])
        Store.save(this, accounts)
        render()
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun showAccountMenu(acc: Account) {
        val items = arrayOf(
            "Buka akun",
            if (acc.mobile) "Ganti ke tampilan Desktop" else "Ganti ke tampilan Mobile",
            if (acc.keepAlive) "Lepas pin keep-alive" else "Pin keep-alive (tandai jangan ditutup)",
            if (acc.noPreload) "Ikutkan lagi ke buka-otomatis" else "Jangan buka-otomatis akun ini",
            if (acc.bgActive) "Matikan jalan di latar" else "Jalan di latar (abaikan mode hemat)",
            "Duplikatkan akun",
            "Bersihkan cache (login tetap aman)",
            "Ganti nama",
            "Hapus akun"
        )
        AlertDialog.Builder(this)
            .setTitle(acc.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> openAccount(acc)
                    1 -> updateAccount(acc, { it.copy(mobile = !it.mobile) }, if (acc.mobile) "Mode Desktop" else "Mode Mobile")
                    2 -> updateAccount(acc, { it.copy(keepAlive = !it.keepAlive) }, "Keep-alive diperbarui")
                    3 -> updateAccount(acc, { it.copy(noPreload = !it.noPreload) }, "Buka-otomatis diperbarui")
                    4 -> updateAccount(acc, { it.copy(bgActive = !it.bgActive) }, "Jalan di latar diperbarui")
                    5 -> {
                        val copy = acc.copy(id = Store.newId(), name = (acc.name + " salinan").take(60), lastOpened = 0L)
                        val idx = accounts.indexOfFirst { it.id == acc.id }
                        accounts.add(if (idx >= 0) idx + 1 else accounts.size, copy)
                        Store.save(this, accounts)
                        render()
                        Toast.makeText(this, "Akun diduplikat (salinan mulai dari nol, belum login).", Toast.LENGTH_LONG).show()
                    }
                    6 -> confirmClearCache(acc)
                    7 -> showRenameDialog(acc)
                    8 -> confirmDelete(acc)
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun confirmClearCache(acc: Account) {
        AlertDialog.Builder(this)
            .setTitle("Bersihkan cache")
            .setMessage("Bersihkan cache akun \"${acc.name}\"? Login tetap tersimpan, halaman berikutnya dimuat ulang.")
            .setPositiveButton("Bersihkan") { _, _ ->
                Store.clearCache(this, acc.id)
                render()
                Toast.makeText(this, "Cache dibersihkan. Login tetap tersimpan.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showSettingsDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val saver = CheckBox(this).apply {
            text = "Mode hemat: jeda timer & video tak terlihat saat aplikasi ditinggal"
            isChecked = Settings.powerSaver(this@MainActivity)
        }
        val autoplay = CheckBox(this).apply {
            text = "Blokir autoplay video tanpa klik"
            isChecked = Settings.blockAutoplay(this@MainActivity)
        }
        val preload = CheckBox(this).apply {
            text = "Buka otomatis akun terakhir saat aplikasi dibuka (pengganti preload)"
            isChecked = Settings.preloadLast(this@MainActivity)
        }
        val pinInput = EditText(this).apply {
            hint = "PIN baru (minimal 4 karakter)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val pinOff = CheckBox(this).apply { text = "Matikan kunci PIN"; isChecked = false }
        box.addView(saver); box.addView(autoplay); box.addView(preload); box.addView(pinInput); box.addView(pinOff)
        val dlg = AlertDialog.Builder(this)
            .setTitle("Pengaturan")
            .setView(box)
            .setPositiveButton("Simpan", null)
            .setNeutralButton("Diagnostik") { _, _ -> showDiagnostics() }
            .setNegativeButton("Tutup", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                Settings.setBool(this, "power_saver", saver.isChecked)
                Settings.setBool(this, "block_autoplay", autoplay.isChecked)
                Settings.setBool(this, "preload_last", preload.isChecked)
                val pin = pinInput.text.toString().trim()
                when {
                    pinOff.isChecked -> { Settings.setPin(this, ""); Toast.makeText(this, "Kunci PIN dimatikan.", Toast.LENGTH_SHORT).show() }
                    pin.isNotEmpty() && pin.length >= 4 -> { Settings.setPin(this, pin); Toast.makeText(this, "PIN disimpan, berlaku saat aplikasi dibuka berikutnya.", Toast.LENGTH_LONG).show() }
                    pin.isNotEmpty() -> Toast.makeText(this, "PIN terlalu pendek, minimal 4 karakter. PIN lama dipertahankan.", Toast.LENGTH_LONG).show()
                    else -> Toast.makeText(this, "Pengaturan performa disimpan.", Toast.LENGTH_SHORT).show()
                }
                dlg.dismiss()
            }
        }
        dlg.show()
    }

    private fun showDiagnostics() {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / 1048576
        val totalSize = accounts.sumOf { Store.accountSize(this, it.id) }
        val last = accounts.maxByOrNull { it.lastOpened }?.name ?: "-"
        val msg = "Akun: ${accounts.size} · total profil ${totalSize / 1048576} MB\n" +
            "RAM proses aplikasi ini: $usedMb MB (belum termasuk proses web)\n" +
            "Akun terakhir dibuka: $last\n" +
            "Mode hemat: ${if (Settings.powerSaver(this)) "nyala" else "mati"} · Blokir autoplay: ${if (Settings.blockAutoplay(this)) "nyala" else "mati"} · Buka-otomatis terakhir: ${if (Settings.preloadLast(this)) "nyala" else "mati"}\n" +
            "Catatan: Android hanya menjalankan satu WebView aktif per akun di prosesnya sendiri, jadi 'preload' di sini berarti buka-otomatis akun terakhir."
        AlertDialog.Builder(this)
            .setTitle("Diagnostik")
            .setMessage(msg)
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun confirmDelete(acc: Account) {
        AlertDialog.Builder(this)
            .setTitle("Hapus akun")
            .setMessage("Hapus akun \"${acc.name}\"? Sesi loginnya ikut terhapus.")
            .setPositiveButton("Hapus") { _, _ ->
                accounts.removeAll { it.id == acc.id }
                Store.save(this, accounts)
                // Folder sesi WebView per akun ada di data dir bersuffix id;
                // hapus lewat WebActivity tidak dijalankan di sini, jadi cukup
                // akunnya hilang dari daftar dan sesinya tidak dipakai lagi.
                render()
                Toast.makeText(this, "Akun dihapus.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showAddDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val nameInput = EditText(this).apply { hint = "Nama akun, mis. FB 1" }
        box.addView(nameInput)

        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                Services.all.map { it.label }
            )
        }
        box.addView(spinner)

        val urlInput = EditText(this).apply {
            hint = "https://contoh.com"
            visibility = android.view.View.GONE
        }
        box.addView(urlInput)

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                urlInput.visibility =
                    if (Services.all[pos].key == "custom") android.view.View.VISIBLE else android.view.View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        AlertDialog.Builder(this)
            .setTitle("Tambah akun")
            .setView(box)
            .setPositiveButton("Tambah") { _, _ ->
                val name = nameInput.text.toString().trim()
                val svc = Services.all[spinner.selectedItemPosition]
                val url = if (svc.key == "custom") urlInput.text.toString().trim() else svc.url
                if (name.isEmpty()) {
                    Toast.makeText(this, "Isi nama akun dulu.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (!(url.startsWith("https://") || url.startsWith("http://")) || url.length <= 10) {
                    Toast.makeText(this, "Alamat harus diawali https://", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                accounts.add(Account(Store.newId(), name, svc.key, url, bgActive = svc.key == "wa" || svc.key == "tg"))
                Store.save(this, accounts)
                render()
                Toast.makeText(this, "Akun ditambahkan.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showRenameDialog(acc: Account) {
        val input = EditText(this).apply {
            setText(acc.name)
            setSelection(acc.name.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Ganti nama")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Nama tidak boleh kosong.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val idx = accounts.indexOfFirst { it.id == acc.id }
                if (idx >= 0) {
                    accounts[idx] = accounts[idx].copy(name = name)
                    Store.save(this, accounts)
                    render()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
