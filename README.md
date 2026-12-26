# SIMUJI

SIMUJI menggunakan Vue 3 + Vite, Java Spring Boot, dan MySQL dari Laragon. UI mencakup beranda, login mahasiswa/dosen, ruang ujian, bank soal, sesi & token, dan rekap nilai.

## Persiapan

- Node.js 20 atau lebih baru
- Java 17 atau lebih baru dan Maven 3.6.3 atau lebih baru
- Laragon dengan MySQL aktif

Buat database kosong bernama `simuji` melalui phpMyAdmin atau HeidiSQL Laragon.

## Menjalankan frontend

```powershell
cd frontend
npm install
npm run dev
```

Frontend tersedia di `http://localhost:5173`. Request ke `/api` diteruskan ke backend di port `8080`.

## Menjalankan backend

Pastikan database `simuji` sudah dibuat dan MySQL Laragon berjalan.

```powershell
cd backend
mvn spring-boot:run
```

Saat backend pertama kali berjalan, `schema.sql` membuat tabel yang dibutuhkan. Backend juga menambahkan akun dosen demo dan tiga contoh soal jika bank soal akun tersebut masih kosong. Data lama yang belum memiliki pemilik dipindahkan ke akun dosen demo. Konfigurasi default memakai host `localhost`, port `3306`, user `root`, dan password kosong. Sesuaikan melalui environment variable `DB_URL`, `DB_USERNAME`, dan `DB_PASSWORD` jika konfigurasi Laragon berbeda.

Endpoint `GET http://localhost:8080/api/health` memeriksa API sekaligus koneksi database.

## Akun dan login

Pilih **Masuk Dosen** atau **Masuk Mahasiswa** di beranda. Pengguna baru dapat memilih **Daftar akun** dan mendaftar sebagai dosen atau mahasiswa. Username/NIM harus unik; kata sandi minimal 8 karakter. Setiap dosen hanya melihat dan mengelola bank soal serta sesi miliknya.

Akun dosen demo:

| Peran | Username | Kata sandi |
| --- | --- | --- |
| Dosen | `dosen@simuji.local` | `Demo123!` |

Tidak ada akun mahasiswa demo. Mahasiswa perlu mendaftar sendiri, lalu memasukkan token enam angka yang dibagikan dosen untuk bergabung ke sesi ujian. Mahasiswa dapat bergabung ke sesi dari dosen yang berbeda. Jawaban benar tidak dikirim ke halaman ujian mahasiswa.

Dosen mengatur durasi setiap sesi antara 1–300 menit (default 60 menit). Waktu mulai saat mahasiswa pertama kali masuk dengan token; jawaban tersimpan otomatis dan dikumpulkan ketika waktu habis. Durasi tidak dapat diubah setelah peserta mulai ujian.

Saat ujian, SIMUJI meminta mode layar penuh. Berpindah tab/minimize halaman ujian atau keluar dari layar penuh akan mengakhiri ujian dan mencatat pelanggaran pada sesi dosen. Catatan dapat dilihat lewat tombol **Pelanggaran** pada sesi. Pencatatan ini bergantung pada browser dan koneksi internet; SIMUJI tidak merekam layar, kamera, atau mikrofon dan tidak dapat mendeteksi kecurangan di luar halaman ujian.

## Endpoint utama

- `POST /api/auth/register` — daftar akun dosen atau mahasiswa
- `POST /api/auth/login` — masuk
- `GET /api/auth/me` — periksa sesi login
- `POST /api/auth/logout` — keluar
- `GET /api/questions` — daftar soal milik dosen yang masuk
- `GET /api/questions/{id}` — detail soal milik dosen yang masuk
- `POST /api/questions` — tambah soal ke bank soal dosen
- `PUT /api/questions/{id}` — ubah soal milik dosen
- `DELETE /api/questions/{id}` — hapus soal milik dosen yang belum dipakai sesi
- `GET /api/sessions` — daftar sesi milik dosen yang masuk
- `POST /api/sessions` — buat sesi dan token
- `PUT /api/sessions/{id}` — ubah sesi milik dosen
- `PATCH /api/sessions/{id}/status` — buka atau tutup sesi
- `DELETE /api/sessions/{id}` — hapus sesi milik dosen
- `POST /api/student/sessions/join` — mahasiswa bergabung dengan token sesi aktif
- `GET /api/student/sessions` — daftar sesi yang diikuti mahasiswa
- `GET /api/student/sessions/{id}/questions` — ambil soal setelah bergabung
- `PUT /api/student/sessions/{id}/answers/{questionId}` — simpan jawaban saat mahasiswa mengerjakan
- `POST /api/student/sessions/{id}/submit` — kirim jawaban ujian
- `POST /api/student/sessions/{id}/violations` — catat pelanggaran dan akhiri ujian peserta
- `GET /api/sessions/{id}/violations` — daftar pelanggaran untuk dosen pemilik sesi

Semua endpoint akun, soal, dan sesi selain health memerlukan sesi login yang sesuai peran. Dosen dapat memilih beberapa soal dari bank soalnya untuk satu sesi ujian; mahasiswa mengerjakan soal satu per satu, berpindah melalui navigasi nomor soal, lalu mengirim jawaban. Permintaan API lama yang mengirim `questionId` tunggal tetap didukung.

Catatan: halaman **Rekap nilai** masih belum terhubung ke perhitungan nilai. Jawaban dan pelanggaran tersimpan per sesi, tetapi hasil nilai belum ditampilkan di halaman tersebut.
