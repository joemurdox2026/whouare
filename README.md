# whouare

Aplikasi Android berbasis **Kotlin + Jetpack Compose + CameraX** untuk menganalisis wajah atau benda secara **100% offline (on-device)** dengan **penguncian hasil otomatis** (tidak perlu menekan tombol):

1. **Mode Wajah** (saat wajah terdeteksi):
   - **Umur** (median dari beberapa frame agar stabil)
   - **Jenis Kelamin** (voting mayoritas agar stabil)
   - **Mood** (voting mayoritas: Senang, Cukup Senang, Netral, Kurang Bersemangat, Mengantuk / Berkedip)
2. **Mode Benda & Teks** (otomatis aktif saat bukan wajah):
   - **Kategori Benda** (Mobil, Sepeda Motor, Remote Kontrol, Buku, Buku Tulis, Laptop, dll.) melalui **ML Kit Image Labeling** offline
   - **Merek / Model Kendaraan** (contoh: *BYD Atto 1*, *Honda PCX*, *Yamaha NMAX*, dll.) & **Remote Kontrol TV/AC** melalui **ML Kit Text Recognition (OCR)** offline
   - **Detail Buku / Buku Tulis** (ekstraksi heuristik **Judul**, **Penulis**, dan **Penerbit** dari teks sampul/halaman)

## Privasi & Tanpa Penyimpanan Data
- **Tanpa izin `INTERNET`** — tidak ada data atau gambar yang dikirim ke server/media sosial mana pun.
- **Tanpa penyimpanan lokal** — `android:allowBackup="false"`, tanpa database, tanpa SharedPreferences, dan tanpa menyimpan foto ke galeri.
- Semua frame kamera dianalisis murni di memori (RAM) lalu langsung ditutup/di-recycle.
- Hasil analisis hanya bersifat sementara di layar dan langsung hilang saat menekan tombol **Hapus Hasil**, menutup layar, atau keluar dari aplikasi.

## Status Model On-Device
| Fitur | Teknologi | Status Bawaan |
| :--- | :--- | :--- |
| **Deteksi Wajah & Mood** | Google ML Kit Face Detection (bundled offline) | Langsung aktif tanpa file tambahan |
| **Deteksi Benda & Buku/Teks** | Google ML Kit Image Labeling + Text Recognition (offline) | Langsung aktif tanpa file tambahan |
| **Umur** | TensorFlow Lite (`app/src/main/assets/age_model.tflite`) | Opsional — otomatis aktif saat file model ditambahkan |
| **Jenis Kelamin** | TensorFlow Lite (`app/src/main/assets/gender_model.tflite`) | Opsional — otomatis aktif saat file model ditambahkan |

Lihat detail format input/output tensor pada [`app/src/main/assets/README_MODELS.md`](app/src/main/assets/README_MODELS.md).

## Struktur Proyek
```text
app/src/main/java/com/whouare/app/
├── MainActivity.kt
├── ml/
│   ├── AnalysisModels.kt      # Model data sementara (wajah, benda, buku)
│   ├── MoodClassifier.kt      # Klasifikasi mood & formatter rentang umur
│   ├── ObjectTextParser.kt    # Terjemahan label, merek/model kendaraan, & parser buku
│   ├── ObjectAnalyzer.kt      # Wrapper ML Kit Image Labeling + Text Recognition
│   ├── AgeGenderEstimator.kt  # Wrapper TensorFlow Lite on-device
│   └── FaceAnalyzer.kt        # Koordinasi deteksi wajah -> fallback benda/OCR
└── ui/
    ├── theme/Theme.kt
    ├── components/
    │   ├── FaceOverlay.kt     # Bingkai sudut deteksi wajah
    │   └── ResultCard.kt      # Kartu hasil Wajah & Benda/Buku
    └── screens/
        └── CameraScanScreen.kt
```

## Cara Install Langsung di HP (Tanpa Android Studio)
Proyek ini sudah dilengkapi **GitHub Actions** ([`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml)) yang otomatis menjalankan unit test dan mem-build file **`app-debug.apk`** setiap ada perubahan di branch `main`.

1. Buka halaman **Releases** di browser HP Anda:
   https://github.com/joemurdox2026/whouare/releases
2. Unduh file **`app-debug.apk`** dari rilis terbaru (`latest-debug`).
3. Buka file APK tersebut di HP Android, lalu izinkan **"Install dari sumber tidak dikenal"** bila diminta.
4. Setelah terpasang, izinkan akses **Kamera** — aplikasi langsung bisa dipakai **100% offline** tanpa menyimpan data.

## Build Lokal (Opsional)
Jika ingin mem-build secara lokal (JDK 17, Android SDK 35, Gradle 8.8):
```bash
gradle testDebugUnitTest assembleDebug
```

> Catatan: Prediksi umur, jenis kelamin, mood, dan ekstraksi benda/teks bersifat perkiraan visual on-device dan tidak disimpan. Untuk mengenali tipe/varian kendaraan spesifik tanpa teks emblem yang terlihat, diperlukan model klasifikasi khusus `.tflite` tambahan.
