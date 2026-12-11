# Klik Torrent Engine
Pemutar torrent (mesin **TorrServer**) + pemutar video LibVLC + terjemah subtitle klik-kata **offline** (Google ML Kit).

## Yang baru di v6
- **Library video dihapus**: hanya pemutar dan fitur ketuk-kata yang tersisa.
- **Layar depan**: tempel magnet / link .torrent, tekan **Play**. Magnet dan file .torrent dari app lain juga langsung terbuka.
- **TorrServer** sebagai mesin. Menu titik tiga > **TorrServer**: install/update server, hapus server, pasang/hapus ffprobe.
- **Pengaturan TorrServer** (hanya 6): Cache size, Reader read ahead, Preload cache, Use disk for cache, Download rate limit, Upload rate limit. Tekan **Terapkan** untuk menyimpan ke server.
- **Playlist**: torrent berisi banyak file menampilkan daftar (PLAY ALL / CONTINUE, titik merah = pernah diputar). Selesai satu file lanjut ke berikutnya.
- **Kartu preload** (peers, seeds, kecepatan, ukuran, buffer). Tampil/sembunyi di panel Setting player > **Preload**.
- **Seek bar baru**: merah = bagian yang pernah diputar, titik = posisi, merah lebih terang di depan titik = buffer yang sudah terunduh. Posisinya dinaikkan.

## Yang baru di v6.1
- Nama **Klik Torrent Engine**, applicationId `com.gidic.kliktorrent` dan kunci tanda tangan baru (tidak bentrok dengan app lama).
- **Subtitle online** default lewat Stremio OpenSubtitles v3; bila tidak ketemu, lapis 2 `opensubtitles.strem.io/stremio/v1`; terakhir akun opensubtitles.com (opsional).
- **Server dan ffprobe disimpan permanen** di folder `KlikTorrentEngine` di penyimpanan: tidak hilang saat uninstall. Layar TorrServer punya **Cek data tersimpan** dan **Hapus data**.
- **Pengaturan cache**: bar penjelasan Rewind / Preload / Read Ahead.
- **Mulai putar** begitu Preload (mis. 2%) terisi, tanpa menunggu sisanya.
- **Info status** torrent di pojok player (nama, peers/seeds, down/up, size, bar cache berisi air). Sembunyi otomatis setelah preload; tampilkan lagi lewat Setting > Info status torrent (paling atas).

## Yang baru di v6.2
- **Ketukan di player** (debounce 300 ms): 1x = play/pause, 2x = mundur 1 subtitle, 3x = mundur 2, dst (status play/pause tetap). Ada riak lingkaran di titik sentuh. Cubit 2 jari tetap jalan.
- **Tool Download Manager** (menu titik tiga): maks 5 item, terbaru di atas, diproses dari bawah, 2 aktif sekaligus. Berjalan di latar (service + wake lock) dengan notifikasi progres MB/s atau KB/s. Tombol "Anti mati" untuk mengecualikan dari penghemat baterai.
- **Subtitle otomatis**: dari dalam video, lalu file di sebelahnya, lalu addon OpenSubtitles (Stremio) langsung dipasang; baru bila tidak ketemu, muncul pilihan manual.
- **Mesin torrent selalu hangat** selama app terbuka. Default cache 60 MB / read ahead 90% / preload 10%.
- Kecepatan di semua info memakai MB/s atau KB/s. Panel status punya baris progres preload beranimasi.
- Animasi halus pada kontrol player. Terjemahan tetap Inggris ke Indonesia.

## Yang baru di v6.3
- **Tool Download Manager** sekarang mengunduh **magnet torrent lewat TorrServer** (file dibaca dari stream server lalu disimpan ke `Download/KlikTorrentEngine`). Torrent berisi banyak file: pilih file yang mau diunduh. URL file biasa (http/https) tetap didukung.
- Legend bar cache di panel status diperbaiki: Rewind, Preload, Ahead tampil lengkap tanpa tumpang tindih.

## Cara pakai
1. Buka app > titik tiga > **TorrServer** > **Install / update server** (perlu internet, sekali saja).
2. Kembali ke depan, tempel magnet, tekan **Play**.

## Catatan teknis
- `targetSdk = 28` sengaja dipakai (sama seperti klien TorrServer resmi) supaya Android 10+ mengizinkan menjalankan binary server dari data app.
- Server berjalan di `127.0.0.1:8090`. APK hanya arm64-v8a.

## Build otomatis (GitHub)
1. Pasang `.github/workflows/blank.yml` di repo (manual sekali; workflow tidak bisa dipasang lewat ZIP).
2. Upload `KlikTorrentEngine.zip` ke root repo. Workflow mengekstrak ZIP, mengganti source lama, menghapus ZIP, lalu membuild.
3. APK ada di tab **Releases** (`KlikTorrentEngine.apk`) dan di Actions > Artifacts.

Tanda tangan memakai kunci tetap `app/kliktorrent.keystore`.

## Fitur bawaan sebelumnya (v3-v5)
- **Muncul di "Open with"**: KataKlik terdaftar sebagai pemutar video (file manager, browser, app lain). Menerima `content://`, `file://`, `http://`, `https://` dengan tipe video (MKV, MP4, WebM, HLS, dll) dan juga tautan tanpa tipe yang berakhiran ekstensi video.
- **External player untuk Stremio**: di Stremio > Settings > Player, pilih **Android chooser / let Android choose**, lalu pilih KataKlik (Just once dulu untuk uji). Stream (mis. `http://127.0.0.1:11470/...`) langsung masuk player tanpa lewat Home dan tanpa minta izin media.
- **Lanjut nonton**: posisi terakhir stream diingat per URL (tanpa query), posisi dari app pemanggil (`position`) dipakai bila ada.
- **Subtitle kiriman pemanggil** (`subs`) dipakai lebih dulu bila ada; kalau tidak ada, jalur biasa (srt senama, pilih file, cari online) tetap berlaku. Subtitle bawaan MKV/WebM juga dibaca dari stream (HTTP Range): daftar track dibaca dari awal file, teks dipindai bertahap maksimal sekitar 15 menit di depan posisi nonton dan berlanjut saat video berjalan. Loncat jauh ke depan = pemindaian menyusul dulu (mengunduh data sampai titik itu). Server harus mendukung Range.
- **Tombol Back** di player yang dibuka dari app lain: menutup KataKlik dan kembali ke app itu (Stremio), sambil mengirim posisi/durasi terakhir (`position`, `duration`).
- Versi: nama app, versionCode 5.

## Yang baru di v4
- **WebM sekarang bisa di-extract**: subtitle WebM memakai codec `D_WEBVTT/SUBTITLES` (bukan `S_TEXT/WEBVTT` seperti MKV), sebelumnya tidak dikenali. Sekarang WebVTT di WebM dan MKV sama-sama didukung, termasuk bintik hijau di thumbnail.
- **Sumber subtitle di player**: di panel Setting pilih **Subtitle luar** (.srt) atau **Bawaan video**. Mode Bawaan mematikan subtitle luar dan mengambil teks langsung dari track subtitle di dalam MKV/WebM untuk ketuk-kata. Bila ada beberapa bahasa, pilih track-nya di panel. Pilihan diingat per video.
- Subtitle bawaan dibaca bertahap di latar: baris muncul sambil file dipindai (bisa beberapa detik di file besar). Kalau loncat jauh ke depan sebelum pemindaian sampai, subtitle muncul setelah pemindaian menyusul.

## Yang baru di v3
- **Terjemahan offline Google ML Kit** (Inggris ke Indonesia) menggantikan kamus Gidic. Kode diambil dari Kamus 3.
  Unduh / hapus model di **titik 3 > Pengaturan > Terjemahan offline** (hanya Wi-Fi bisa dipilih).
- **Tombol Setting** di player (sebelah tombol `+`): overlay transparan dari samping berisi Buka subtitle, Posisi subtitle (panah atas/bawah),
  Ukuran (A- / A+), **Track audio** (muncul bila video punya 2 audio atau lebih), Dekode, Fit/Fill.
- **Extract Subtitle (MKV)** bawaan: video MKV yang punya subtitle di dalam file diberi **bintik hijau** di thumbnail.
  Di dalam folder ada tombol **Extract Subtitle** di kanan atas, membuka overlay manajemen extractor.
- **Filter durasi**: video di bawah 30 menit (bawaan) tidak ditampilkan; folder kosong ikut disembunyikan. Atur di Pengaturan (0 = matikan).
- **Tampilan folder dan video**: Grid atau Mendatar (nama penuh, tidak terpotong). Atur di Pengaturan.
- **Tahan** folder atau video = nama lengkap muncul seperti toast kecil.
- **Semua pengaturan permanen**: ukuran dan posisi subtitle, Fit/Fill, dekode, kecerahan, tampilan, filter, pilihan track audio per video.

## Build otomatis (GitHub)
1. Pastikan file `.github/workflows/build.yml` sudah ada di repo (tambahkan manual sekali; workflow tidak bisa dipasang lewat ZIP).
2. Upload `KataKlik-v4.zip` ke root repo. Workflow mengekstrak ZIP, mengganti source lama, menghapus ZIP, lalu membuild.
3. APK ada di tab **Releases** (`KataKlik-v4.apk`) dan di Actions > Artifacts.

APK hanya arm64-v8a. Tanda tangan memakai kunci tetap `app/kliktorrent.keystore`, jadi build berikutnya bisa menimpa app tanpa uninstall.

## Catatan
- Extract Subtitle menulis `.srt` di folder video, jadi butuh izin **akses semua file**.
- Subtitle gambar (PGS/VobSub) tidak bisa diekstrak; hanya subtitle teks (SRT/ASS/SSA/WebVTT di dalam MKV/WebM).
- Pindai bintik hijau hanya untuk file `.mkv` dan `.webm`.
- Subtitle online: OpenSubtitles (English), isi API key lewat tombol **Akun** di popup Cari online.
