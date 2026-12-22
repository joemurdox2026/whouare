# Model TensorFlow Lite (Sudah Terpasang)

File model `.tflite` untuk estimasi **Umur** dan **Jenis Kelamin** secara **100% offline / on-device** sudah dibundel di `app/src/main/assets/`:

1. `age_model.tflite` (~4.1 MB)
   - Sumber: `shubham0204/Age-Gender_Estimation_TF-Android` (`model_age_nonq.tflite`, **MIT License**, dilatih pada dataset UTKFace)
   - Input tensor: `float32[1, 200, 200, 3]` (RGB wajah yang di-crop dengan margin 15%, dinormalisasi `0.0..1.0`)
   - Output tensor: `float32[1, 1]` (nilai normalisasi `(0..1]`, dikali `116` untuk mendapatkan perkiraan umur dalam tahun)

2. `gender_model.tflite` (~2.6 MB)
   - Sumber: `shubham0204/Age-Gender_Estimation_TF-Android` (`model_gender_nonq.tflite`, **MIT License**, dilatih pada dataset UTKFace)
   - Input tensor: `float32[1, 128, 128, 3]` (RGB wajah yang di-crop dengan margin 15%, dinormalisasi `0.0..1.0`)
   - Output tensor: `float32[1, 2]` (probabilitas `[Laki-laki, Perempuan]`)

Catatan:
- **Mood**, **Deteksi Benda**, dan **OCR Teks/Buku/Remote/Kendaraan** berjalan langsung menggunakan **Google ML Kit** (model bundled offline).
- Semua pemrosesan dilakukan murni di memori (RAM) dan **tidak pernah disimpan**.
