# TikTok Live Assistant

Starter aplikasi web untuk:
- Login lokal memakai username aplikasi (tanpa password pada versi awal).
- Menghubungkan ke LIVE berdasarkan username TikTok.
- Menyapa event penonton baru.
- Membacakan komentar dengan text-to-speech browser.
- Mengatur template sapaan, suara, dan kecepatan.

## Menjalankan di komputer

Butuh Node.js 20 atau lebih baru.

```bash
npm install
npm start
```

Buka http://localhost:3000

## Catatan penting
- Koneksi LIVE memakai `tiktok-live-connector`, library pihak ketiga yang tidak resmi dan dapat rusak bila protokol TikTok berubah.
- Backend harus berjalan di server Node.js; file HTML saja tidak bisa mengakses event LIVE.
- Login username saat ini hanya identitas lokal pada sesi/perangkat, bukan autentikasi aman. Untuk aplikasi publik, tambahkan database, password/OTP, HTTPS, dan pengelolaan sesi.
- Browser harus tetap terbuka agar text-to-speech berjalan. Suara yang tersedia tergantung perangkat/browser.
- Uji koneksi dengan LIVE publik yang sedang aktif. Tidak ada jaminan event penonton masuk dikirim untuk setiap akun/region.
- Jangan memasukkan password TikTok, cookie, atau token akun ke halaman web ini.
