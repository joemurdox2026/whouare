# Model TensorFlow Lite (Opsional) untuk Estimasi Umur & Jenis Kelamin

Letakkan file model `.tflite` berikut di folder `app/src/main/assets/` agar aplikasi `who_u_are` dapat melakukan estimasi umur dan jenis kelamin secara **100% offline / on-device**:

1. `age_model.tflite`
   - Input tensor: `float32[1, 200, 200, 3]` (RGB wajah yang di-crop, dinormalisasi `0.0..1.0`)
   - Output tensor: `float32[1, 1]` (perkiraan umur dalam tahun, mis. `25.4`)

2. `gender_model.tflite`
   - Input tensor: `float32[1, 128, 128, 3]` (RGB wajah yang di-crop, dinormalisasi `0.0..1.0`)
   - Output tensor: `float32[1, 2]` (probabilitas `[Laki-laki, Perempuan]`)

Catatan:
- **Mood** sudah berjalan langsung menggunakan **Google ML Kit Face Detection** (model bundled offline) tanpa file tambahan.
- Jika file `age_model.tflite` / `gender_model.tflite` belum ada di folder ini, aplikasi tetap berjalan normal dan menampilkan status **"Model belum tersedia"** pada kartu Umur dan Jenis Kelamin (tidak menampilkan tebakan acak).
- Semua pemrosesan dilakukan murni di memori (RAM) dan **tidak pernah disimpan**.
