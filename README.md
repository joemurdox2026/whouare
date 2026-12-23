# whouare

Aplikasi Android berbasis **Kotlin + Jetpack Compose + CameraX** untuk memindai wajah, benda, atau kode **QRIS** secara **on-device / offline**:

1. **Tombol `Start`**: memulai pemindaian; begitu informasi berhasil didapat & terkunci, pemindaian **berhenti otomatis** sampai tombol **`Start`** ditekan kembali.
2. **Mode QRIS / QR** (otomatis diprioritaskan saat QR terlihat):
   - Ekstraksi detail EMVCo QRIS (**Merchant**, **Kota**, **NMID**, **Statis/Dinamis**, **Nominal**, **Penyedia**, **No. Tagihan**, **Terminal ID**, **Checksum CRC-16**).
   - Klasifikasi keamanan struktural: **Aman (Struktur Valid)**, **Perlu Waspada**, **Berbahaya** (CRC rusak / tautan phishing / `.apk`), atau **QR Non-QRIS**.
3. **Mode Wajah** (saat wajah terdeteksi):
   - **Umur** (median dari beberapa frame agar stabil)
   - **Jenis Kelamin** (voting mayoritas agar stabil)
   - **Mood** (voting mayoritas: Senang, Cukup Senang, Netral, Kurang Bersemangat, Mengantuk / Berkedip)
4. **Mode Benda & Teks** (otomatis aktif saat bukan QR/wajah):
   - **Kategori Benda** (Mobil, Sepeda Motor, Remote Kontrol, Buku, Buku Tulis, Laptop, dll.) melalui **ML Kit Image Labeling** offline
   - **Merek / Model Kendaraan** (contoh: *BYD Atto 1*, *Honda PCX*, *Yamaha NMAX*, dll.) & **Remote Kontrol TV/AC** melalui **ML Kit Text Recognition (OCR)** offline
   - **Detail Buku / Buku Tulis** (ekstraksi heuristik **Judul**, **Penulis**, dan **Penerbit** dari teks sampul/halaman)
5. **Tombol `Search` (khusus objek bukan manusia)**:
   - Hanya muncul saat objek non-manusia berhasil dipindai.
   - Mengambil ringkasan detail dari Wikipedia (ID/EN) atau membuka pencarian browser — **hanya mengirim teks nama objek**, tidak pernah mengirim foto atau data wajah.

## Privasi & Tanpa Penyimpanan Data
- **Pemindaian kamera & QRIS berjalan 100% offline** — izin `INTERNET` hanya dipakai saat pengguna menekan tombol **`Search`** untuk objek bukan manusia.
- **Tanpa penyimpanan lokal** — `android:allowBackup="false"`, tanpa database, tanpa SharedPreferences, dan tanpa menyimpan foto ke galeri.
- Semua frame kamera dianalisis murni di memori (RAM) lalu langsung ditutup/di-recycle.
- Hasil analisis hanya bersifat sementara di layar dan langsung dibersihkan saat menekan **`Start`** kembali atau keluar dari aplikasi.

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
Proyek ini sudah dilengkapi **GitHub Actions** ([`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml)) yang otomatis menjalankan unit test dan mem-build file **`whouare.apk`** (dan artifact **`whouare.zip`**) setiap ada perubahan di branch `main`.

1. Buka halaman **Releases** di browser HP Anda:
   https://github.com/joemurdox2026/whouare/releases
2. Unduh file **`whouare.apk`** dari rilis terbaru (`latest-debug`).
3. Buka file APK tersebut di HP Android, lalu izinkan **"Install dari sumber tidak dikenal"** bila diminta.
4. Setelah terpasang, izinkan akses **Kamera** — pemindaian wajah, benda, dan QRIS langsung berjalan **offline** tanpa menyimpan data.

## Build Lokal (Opsional)
Jika ingin mem-build secara lokal (JDK 17, Android SDK 35, Gradle 8.8):
```bash
gradle testDebugUnitTest assembleDebug
```

> Catatan: Prediksi umur, jenis kelamin, mood, dan ekstraksi benda/teks bersifat perkiraan visual on-device dan tidak disimpan. Untuk mengenali tipe/varian kendaraan spesifik tanpa teks emblem yang terlihat, diperlukan model klasifikasi khusus `.tflite` tambahan.
