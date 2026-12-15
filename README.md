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

Saat backend pertama kali berjalan, `schema.sql` membuat tabel `questions` dan `exam_sessions`, lalu menambahkan tiga contoh soal. Konfigurasi default memakai host `localhost`, port `3306`, user `root`, dan password kosong. Sesuaikan melalui environment variable `DB_URL`, `DB_USERNAME`, dan `DB_PASSWORD` jika konfigurasi Laragon berbeda.

Endpoint `GET http://localhost:8080/api/health` memeriksa API sekaligus koneksi database.

## Endpoint pengelolaan

- `GET /api/questions` — daftar soal
- `GET /api/questions/{id}` — detail soal
- `POST /api/questions` — tambah soal
- `PUT /api/questions/{id}` — ubah soal
- `DELETE /api/questions/{id}` — hapus soal
- `GET /api/sessions` — daftar sesi
- `POST /api/sessions` — buat sesi dan token
- `PUT /api/sessions/{id}` — ubah sesi
- `PATCH /api/sessions/{id}/status` — buka/tutup sesi
- `DELETE /api/sessions/{id}` — hapus sesi

Form login saat ini hanya demonstrasi tampilan dan belum melakukan autentikasi. Endpoint CRUD juga belum dilindungi autentikasi, jadi gunakan hanya untuk pengembangan lokal, bukan deployment publik.

## Login demo

Pilih **Masuk Mahasiswa** atau **Masuk Dosen** di beranda, lalu gunakan contoh berikut:


| Peran | Username / NIM | Password |
|---|---|---|
| Mahasiswa | `202401001` | `Demo123!` |
| Dosen | `admin@simuji.local` | `Demo123!` |

Akun tersebut hanya contoh untuk membuka tampilan dashboard demo. Form saat ini menerima teks apa pun yang tidak kosong; username dan password belum diverifikasi atau disimpan sebagai akun sungguhan.
