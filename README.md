# VeyrionWardrobe

Plugin wardrobe skin dan outfit untuk Veyrion Roleplay (Paper 1.21.1, Java 21, Maven, SQLite).
Pemain membuka wardrobe dengan klik kanan **Aether Mirror** (furniture ItemsAdder yang sudah ada).

## STATUS JUJUR (baca dulu)

| Hal | Status |
|---|---|
| Kode sumber lengkap | Ada |
| Build Maven / JAR | **BELUM dijalankan.** Sandbox pengembangan tidak punya akses Maven/Paper. Cek sintaks dengan `javac` lolos (satu-satunya error hanya simbol Paper/Bukkit yang tidak ada di sandbox). Jalankan GitHub Actions untuk build asli. |
| Pengujian di server | **Belum ada.** Semua poin checklist uji (trust, outfit setelah restart, HUD, dsb.) belum dibuktikan. |
| Refleksi tubuh penuh (ProtocolLib) | **Belum diuji.** Struktur packet ditulis dari pengetahuan ProtocolLib 5.x; contoh kode resmi tidak terbaca. Versi `5.3.0` di pom diasumsikan ada di `repo.dmulloy2.net`; jika build gagal di sini, ganti versinya. Kunci atribut scale (`generic.scale`) bisa diubah di config. |
| Item Aether Mirror | Dipakai apa adanya: `aether_mirror:aether_mirror`, dibaca dari `aether_mirror.yml` pada pack Anda. Tidak diubah. |
| API ItemsAdder | Memakai reflection pada kelas/method dari javadoc resmi (`CustomStack`, `CustomFurniture`, `FurniturePlacedEvent`, `FurnitureInteractEvent`, `FurnitureBreakEvent`). Belum dijalankan terhadap ItemsAdder sungguhan. |
| API BetterHud | **Tidak terverifikasi.** Nama method berasal dari dokumentasi pihak ketiga. Memakai reflection; jika tidak cocok, HUD mati dan action bar tetap jalan. Cek dengan `/wardrobe hudcheck`. |
| Konfigurasi HUD BetterHud | **Belum ada.** Format YAML BetterHud tidak bisa diverifikasi dari sandbox (wiki/GitHub tidak terjangkau), jadi tidak ditebak. Perlu contoh config bawaan dari server Anda. Aset PNG dan daftar variabel sudah ada: `betterhud-template/README.md`. |
| MineSkin | Kode belum diuji. Format respons/header autentikasi tidak terkonfirmasi penuh. |
| Referensi gambar HUD | File gambar referensi **tidak ikut terlampir** (hanya preview mirror). Aset dibuat dari spesifikasi teks (palet navy/emas/biru). Kualitasnya prosedural; ganti dengan ilustrasi tangan bila perlu. |

## Keterbatasan teknis

1. **Skin dari URL membutuhkan MineSkin.** Klien Minecraft hanya menerima tekstur dari domain Mojang.
   Jadi URL bebas harus ditandatangani lewat https://mineskin.org. Isi `skin.mineskin.api-key`.
   Tanpa key, URL tetap divalidasi tetapi tidak bisa dipratinjau/diterapkan.
2. **Refleksi tubuh penuh memakai ProtocolLib** (pemain palsu berbasis packet, hanya dikirim ke pemain yang
   membuka wardrobe; Classic/Slim ikut terlihat karena ditentukan tekstur MineSkin). Batasan:
   - Mode default `full-body-front`: figur diperkecil (atribut `scale`, default 0.55) dan diletakkan tepat di depan
     kaca, karena model cermin opak sehingga pantulan geometris di belakang kaca tertutup. Mode
     `full-body-behind` (ukuran asli, posisi pantulan) hanya terlihat jika kaca pada model Anda transparan.
   - Figur tidak dibalik kiri-kanan, dan bukan refleksi 3D sungguhan (bukan render ulang dunia).
   - Pemain dibekukan; yang bergerak di pantulan hanya kepala (mengikuti arah pandang). Jika packet gagal,
     otomatis jatuh ke kepala 3D.
3. **Kamera tidak diubah.** Paper tidak punya API kamera. Pemain dipindah ke depan cermin dan menghadapnya.
4. **BetterHud hanya renderer.** Interaksi lewat: scroll mouse (pindah pilihan), klik kiri (pilih),
   tombol F (kembali), chat (URL/nama), dan perintah `/wardrobe`.
5. **Arah depan cermin diasumsikan** (utara saat yaw 0). Kalibrasi lewat `mirror.front-yaw-offset`,
   `mirror.reflection.*` di config.yml.
6. DNS rebinding tidak dapat dicegah sepenuhnya oleh HttpClient standar; risikonya kecil karena unduhan hanya
   divalidasi sebagai PNG kecil dan tidak dikembalikan ke pemain.

## Instalasi
1. Build: `mvn clean package` atau ambil artifact `VeyrionWardrobe.jar` dari GitHub Actions.
2. Pasang ItemsAdder dan BetterHud di server, lalu taruh JAR ini di `plugins/`.
3. Pastikan pack Aether Mirror (`itemsadder-content/contents/aether_mirror`, salinan tidak berubah dari file
   Anda) sudah ada di `plugins/ItemsAdder/contents/`, lalu `/iazip`.
4. Start server. `config.yml`, `messages.yml`, dan `veyrionwardrobe.db` dibuat otomatis.
5. Isi `skin.mineskin.api-key`, lalu `/wardrobe reload`.

Dependency server: Paper 1.21.1, ItemsAdder, BetterHud, ProtocolLib (semuanya `depend`). SQLite memakai driver
`org.sqlite.JDBC` bawaan Paper.

## Resource pack
Plugin tidak membuat resource pack sendiri. Aether Mirror memakai resource pack ItemsAdder yang ada.
Aset HUD (`assets/png`) didaftarkan di BetterHud. Biarkan hanya satu sumber pack yang dikirim ke klien
(umumnya ItemsAdder) dan aktifkan merge pack BetterHud-ItemsAdder sesuai dokumentasi masing-masing; ini belum diuji.

## Menggunakan Aether Mirror
1. Admin: `/wardrobe give <player>` memberi item asli ItemsAdder.
2. Pemain meletakkan mirror: otomatis terdaftar dengan pemilik = penaruh.
3. Mirror lama (ditaruh sebelum plugin): admin klik kanan untuk mendaftarkan (`mirror.auto-register-existing`).
4. Klik kanan mirror (pemilik, trusted, atau admin) membuka wardrobe. Pemain dipindah ke depan cermin dan dibekukan.
5. Kontrol: scroll = pindah, klik kiri = pilih, F = kembali. Pilih TUTUP untuk keluar.
6. Hanya pemilik/admin yang bisa menghancurkan mirror.

## Menu wardrobe
Halaman utama: **SKIN**, **OUTFIT COLLECTION**, lalu bar aksi **PREVIEW / TERAPKAN / SIMPAN / TUTUP**.
- **SKIN** (panel upload): input URL (ketik di chat, atau `/wardrobe url <url>`), pilih CLASSIC/SLIM,
  **VALIDASI** (unduh + cek tekstur saja), **UPLOAD** (proses lewat MineSkin, siap dipratinjau), **BATAL**.
  URL harus PNG langsung HTTPS, 64x64 atau 64x32. Contoh: `https://i.imgur.com/xxxxx.png`. URL panjang ditampilkan ringkas.
- **PREVIEW** memproses skin lalu menampilkannya di kepala refleksi. **TERAPKAN** memakai skin ke pemain
  (tersimpan, dipulihkan saat join). **SIMPAN** menyimpan skin yang sudah diproses sebagai outfit (ketik nama).
- **OUTFIT COLLECTION**: 4 outfit per halaman + SEBELUMNYA/SELANJUTNYA. Pilih satu outfit untuk
  PRATINJAU / GUNAKAN / GANTI NAMA / HAPUS (pilih HAPUS dua kali dalam 5 detik).
- Batas outfit: `outfit.max-per-player` (default 10).
- Kontrol: scroll = pindah, klik kiri = pilih, F = kembali. Tombol di HUD = entri yang sama dengan menu ini,
  jadi tidak ada tombol visual tanpa fungsi.

## Perintah
| Perintah | Siapa |
|---|---|
| `/wardrobe give <player> [jumlah]` | admin |
| `/wardrobe remove [idMirror]` | admin |
| `/wardrobe reload` | admin |
| `/wardrobe list [halaman]` | admin |
| `/wardrobe hudcheck` | admin |
| `/wardrobe trust <player> [idMirror]` | pemilik mirror / admin |
| `/wardrobe untrust <player> [idMirror]` | pemilik mirror / admin |
| `/wardrobe trustlist [idMirror]` | pemilik mirror / admin |
| `/wardrobe url|model|validate|preview|apply|save|outfits|use|rename|delete|close ...` | pemain dengan `veyrionwardrobe.use` (butuh sesi terbuka, kecuali `outfits`) |

Tanpa idMirror, dipakai mirror sesi saat ini, atau mirror terdekat (`mirror.nearest-range`). Alias: `/wd`.

## Permission
| Permission | Default | Fungsi |
|---|---|---|
| `veyrionwardrobe.admin` | op | semua pengelolaan mirror |
| `veyrionwardrobe.use` | semua | memakai mirror dan perintah pemain |
| `veyrionwardrobe.bypass.cooldown` | op | lewati cooldown skin |

Semua izin diperiksa di backend (command dan event), bukan di UI.

## Database (SQLite, async, prepared statement, migrasi)
Tabel: `mirrors`, `mirror_trusted`, `outfits`, `player_skin`, `skin_cache`, `schema_version`. Semua operasi lewat
satu thread DB khusus. Mirror dimuat saat start; perubahan ditulis async.

## Keamanan
HTTPS wajib, tanpa kredensial di URL, tolak localhost/private/link-local/CGNAT, validasi ulang setiap
redirect (maks 3), batas ukuran (256 KB), timeout 40 dtk, cek header PNG dan dimensi sebelum dekode,
validasi area wajah/badan/kaki, batas proses paralel (2), cooldown 20 dtk, cache memori + SQLite (TTL 7 hari).

## Struktur
`command/` perintah | `listener/` event furniture dan sesi | `itemsadder/` jembatan ItemsAdder | `hud/` BetterHud |
`session/` UI, kontrol, refleksi | `mirror/` registri | `skin/` unduh, validasi, MineSkin, cache | `outfit/` |
`database/` | `config/` | `util/`.

## Checklist uji yang masih harus Anda jalankan
Build; muat plugin tanpa error; `/wardrobe give` oleh non-admin ditolak; taruh mirror dan cek terdaftar;
kalibrasi arah depan; trust/untrust; simpan outfit lalu restart; URL imgur valid dan tolak halaman album;
`/wardrobe hudcheck`; HUD tampil; tidak ada konflik resource pack.
