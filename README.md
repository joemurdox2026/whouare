# who_u_are

Aplikasi Android berbasis **Kotlin + Jetpack Compose + CameraX** untuk menganalisis wajah secara **100% offline (on-device)** dengan output:
- **Umur** (estimasi rentang usia visual)
- **Jenis Kelamin** (estimasi visual)
- **Mood** (ekspresi wajah: Senang, Cukup Senang, Netral, Kurang Bersemangat, Mengantuk / Berkedip)

## Privasi & Tanpa Penyimpanan Data
- **Tanpa izin `INTERNET`** — tidak ada data atau gambar yang dikirim ke server/media sosial mana pun.
- **Tanpa penyimpanan lokal** — `android:allowBackup="false"`, tanpa database, tanpa SharedPreferences, dan tanpa menyimpan foto ke galeri.
- Semua frame kamera dianalisis murni di memori (RAM) lalu langsung ditutup/di-recycle.
- Hasil analisis hanya bersifat sementara di layar dan langsung hilang saat menekan tombol **Hapus Hasil**, menutup layar, atau keluar dari aplikasi.

## Status Model On-Device
| Fitur | Teknologi | Status Bawaan |
| :--- | :--- | :--- |
| **Deteksi Wajah & Mood** | Google ML Kit Face Detection (bundled offline) | Langsung aktif tanpa file tambahan |
| **Umur** | TensorFlow Lite (`app/src/main/assets/age_model.tflite`) | Opsional — otomatis aktif saat file model ditambahkan |
| **Jenis Kelamin** | TensorFlow Lite (`app/src/main/assets/gender_model.tflite`) | Opsional — otomatis aktif saat file model ditambahkan |

Lihat detail format input/output tensor pada [`app/src/main/assets/README_MODELS.md`](app/src/main/assets/README_MODELS.md).

## Struktur Proyek
```text
app/src/main/java/com/whouare/app/
├── MainActivity.kt
├── ml/
│   ├── AnalysisModels.kt      # Model data sementara (in-memory)
│   ├── MoodClassifier.kt      # Klasifikasi mood & formatter rentang umur
│   ├── AgeGenderEstimator.kt  # Wrapper TensorFlow Lite on-device
│   └── FaceAnalyzer.kt        # CameraX ImageAnalysis.Analyzer
└── ui/
    ├── theme/Theme.kt
    ├── components/
    │   ├── FaceOverlay.kt     # Bingkai sudut deteksi wajah
    │   └── ResultCard.kt      # Kartu hasil Umur, Jenis Kelamin, Mood
    └── screens/
        └── CameraScanScreen.kt
```

## Menjalankan & Build
1. Buka folder `whouare` di **Android Studio** (JDK 17, Android SDK 35).
2. Sinkronisasi Gradle dan jalankan di perangkat Android (API 24+).
3. Untuk build/test melalui terminal:
   ```bash
   gradle testDebugUnitTest
   gradle assembleDebug
   ```

> Catatan: Prediksi umur, jenis kelamin, dan mood bersifat perkiraan visual berbasis AI on-device dan bukan alat identifikasi identitas seseorang.
