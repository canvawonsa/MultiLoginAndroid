package com.multilogin.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        accounts = Store.load(this)
        buildUi()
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
            text = "Tiap akun memakai sesi login sendiri. Ketuk akun untuk membuka, tombol Hapus untuk menghapus."
            textSize = 12f
        }
        root.addView(footNote)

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
            listBox.addView(accountRow(acc))
        }
    }

    private fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
        }
    }

    private fun accountRow(acc: Account): LinearLayout {
        val svc = Services.byKey(acc.service)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            isClickable = true
            setOnClickListener { openAccount(acc) }
            setOnLongClickListener {
                showRenameDialog(acc)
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
        texts.addView(TextView(this).apply {
            text = svc.label
            textSize = 12f
        })
        row.addView(texts)

        val del = Button(this).apply {
            text = "Hapus"
            textSize = 11f
            setOnClickListener { confirmDelete(acc) }
        }
        row.addView(del)
        return row
    }

    private fun openAccount(acc: Account) {
        val i = Intent(this, WebActivity::class.java).apply {
            putExtra("id", acc.id)
            putExtra("name", acc.name)
            putExtra("url", acc.url)
        }
        startActivity(i)
    }

    private fun confirmDelete(acc: Account) {
        AlertDialog.Builder(this)
            .setTitle("Hapus akun")
            .setMessage("Hapus akun \"${acc.name}\"? Sesi loginnya ikut terhapus.")
            .setPositiveButton("Hapus") { _, _ ->
                accounts.removeAll { it.id == acc.id }
                Store.save(this, accounts)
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
                accounts.add(Account(Store.newId(), name, svc.key, url))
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
