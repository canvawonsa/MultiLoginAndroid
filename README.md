# MultiLogin Android

Versi Android dari MultiLogin: daftar akun multi-login dengan sesi terpisah per akun.

- Tambah/hapus/ganti nama akun, dikelompokkan per layanan (Muse, Facebook,
  Instagram, TikTok, X, YouTube, WhatsApp, Telegram, Custom URL), urut nama alami.
- Ketuk akun untuk membuka situsnya di WebView dengan toolbar
  (kembali, maju, muat ulang, halaman utama, zoom).
- Tiap akun memakai folder data WebView sendiri lewat proses terpisah
  (`setDataDirectorySuffix`): sesi login satu akun tidak tercampur akun lain.
  Membuka akun lain akan memulai ulang proses web sebentar.

Build APK debug otomatis lewat GitHub Actions setiap push ke branch `main`
dan setiap pull request (atau manual dari tab Actions). APK-nya ada di
halaman run tersebut, bagian **Artifacts** (`app-debug-apk-<nomor run>`).
Build lokal:

```text
gradlew assembleDebug
```

APK debug memakai debug keystore: untuk dipakai sendiri, bukan Play Store.
