# Takik

Takik mengubah area di sekitar kamera depan HP Android menjadi tombol pintasan. Ketuk, tekan lama, atau geser di situ untuk menyalakan senter, mengambil screenshot, membuka aplikasi, dan lainnya. Takik tidak mengubah tampilan status bar.

**[Unduh APK terbaru](https://github.com/thurzen/takik/releases/latest)** (Android 10 ke atas)

| Menu pintasan | Pengaturan gestur | Pengaturan isi menu |
|---|---|---|
| <img src="docs/menu.png" width="240" alt="Menu delapan pintasan terbuka di bawah kamera"> | <img src="docs/gestur.png" width="240" alt="Daftar gestur beserta aksinya"> | <img src="docs/isi-menu.png" width="240" alt="Daftar pintasan yang tampil di menu"> |

> Takik baru diuji di emulator Android 14. Kalau ada yang tidak jalan di HP-mu, [laporkan di sini](https://github.com/thurzen/takik/issues) dengan menyebut tipe HP dan versi Android-nya.

## Gestur dan aksi

Semua aksi bisa diganti.

| Gestur | Aksi awal |
|---|---|
| Ketuk sekali | Menu pintasan |
| Ketuk dua kali | Senter |
| Tekan lama | Screenshot |
| Geser ke bawah | Panel notifikasi |
| Geser ke kiri, kanan, atau atas | Kosong |

Aksi yang tersedia: menu pintasan, screenshot, senter, kunci layar, menu daya, rekam suara, kamera foto, kamera video, panel notifikasi, pengaturan cepat, aplikasi terbaru, putar/jeda media, mode getar, dan buka aplikasi pilihanmu.

Menu pintasan memuat sampai 12 aksi atau aplikasi. Posisi area sentuh mengikuti kamera dan bisa diatur manual.

## Pill (opsional, mati secara bawaan)

Notifikasi dengan balas langsung, riwayat, kontrol musik, tombol telepon dari notifikasi panggilan, status charging, dan panel Glance.
Butuh **Akses notifikasi**, yang membuat Takik bisa membaca isi notifikasi termasuk kode OTP. Isinya hanya disimpan di memori.
Glance meminta izin kalender dan aktivitas fisik kalau kamu menekan tombolnya.

## Cara memasang

1. Unduh APK dari [halaman rilis](https://github.com/thurzen/takik/releases/latest), lalu pasang. Android mungkin meminta izin memasang aplikasi dari browser.
2. Buka Takik, ketuk **Buka pengaturan Aksesibilitas**, lalu nyalakan Takik.
3. Kalau muncul **Setelan terbatas** (Android 13 ke atas), buka info aplikasi Takik, ketuk titik tiga di kanan atas, pilih **Izinkan setelan terbatas**, lalu ulangi langkah 2.

## Izin yang dipakai

| Izin | Gunanya |
|---|---|
| Aksesibilitas | Menangkap sentuhan di sekitar kamera dan menjalankan aksi sistem seperti screenshot dan kunci layar |
| Mikrofon | Merekam suara. Baru diminta saat kamu pertama kali merekam |
| Notifikasi | Menampilkan tombol berhenti selama merekam |
| Getar | Getaran singkat saat gestur dikenali |

Aksesibilitas adalah izin yang sensitif, jadi Takik membatasinya: layanannya [tidak meminta akses ke isi layar dan tidak menerima kejadian dari aplikasi lain](app/src/main/res/xml/notch_service.xml). Takik punya izin internet hanya untuk [mencari lirik](app/src/main/java/id/takik/app/Lyrics.java): selama panel lirik dibuka, judul, artis, dan durasi lagu dikirim ke [lrclib.net](https://lrclib.net). Tidak ada data lain yang dikirim.

## Kalau ada masalah

- **Takik berhenti sendiri:** atur baterai Takik ke "Tanpa batasan" di info aplikasi. Di Xiaomi dan Poco, nyalakan juga "Mulai otomatis".
- **Aplikasi tidak mau terbuka di Xiaomi atau Poco:** izinkan "Tampilkan jendela pop-up saat berjalan di latar belakang" di info aplikasi Takik.
- **Gestur susah terbaca:** perbesar lebar atau tinggi di bagian "Area sentuh".
- **Panel notifikasi kadang tidak terbuka saat digeser ke bawah:** Android ikut menangani geseran dari tepi atas. Coba geser dengan kecepatan sedang, atau pasang aksinya di gestur lain.
- **Gestur tidak jalan di layar kunci:** nyalakan "Aktif di layar kunci" di bagian "Lainnya".
- **Gestur tidak jalan saat layar mendatar:** memang begitu, supaya tidak mengganggu game dan video.

## Build sendiri

Perlu JDK 17 dan Android SDK 34.

```
./gradlew assembleRelease
```

Hasilnya ada di `app/build/outputs/apk/release/`. Build ini memakai kunci debug di komputermu, jadi tidak bisa dipasang di atas APK dari halaman rilis. Takik ditulis dengan Java tanpa pustaka tambahan.

## Lisensi

[MIT](LICENSE). Bebas dipakai, diubah, dan disebarkan selama pemberitahuan hak ciptanya ikut disertakan.
