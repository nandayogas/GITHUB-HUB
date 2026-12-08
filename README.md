# GITHUB HUB

Aplikasi Android (Kotlin, Jetpack Compose, MVVM) untuk mengelola akun GitHub, repository,
dan mengunggah project langsung dari penyimpanan perangkat.

Minimum Android 8.0 (API 26). Tidak perlu Android Studio untuk membangun APK: build dilakukan
oleh GitHub Actions setiap kali ada `git push`.

---

## Status Pengembangan

| Langkah | Isi | Status |
|---|---|---|
| 1 | Kerangka project, tema dark + aksen pink, navigasi bawah 5 menu, workflow build APK | Selesai |
| 2 | Login GitHub dengan Device Flow, token tersimpan terenkripsi (Android Keystore) | Selesai |
| 3 | Daftar repository asli dari GitHub REST API (tab Repos) | Selesai |
| 4 | Aset HD: ikon launcher, logo splash, ikon navigasi, maskot | Selesai |
| 5 | Dashboard (Home): profil, statistik, repo terbaru, aktivitas, New Repository | Selesai |
| 6 | Upload Project: folder atau ZIP ke repository lewat Git Data API, satu commit, retry per file | Selesai |
| 7 | Repository Explorer: buka folder, buat file/folder, edit teks, hapus dengan konfirmasi, unduh | Selesai |
| 8 | Commit History, tab Commits dan Branches di detail repository | Selesai |
| 9 | Hapus repository, edit deskripsi, Public/Private, halaman profil GitHub, tombol Upload di Dashboard | Selesai |
| 10 | Tab Activity, Settings (pengaturan upload, notifikasi, logout, info aplikasi). Tema terang ditunda ke langkah 12 | Selesai |
| 11 | Upload di background (WorkManager), hapus folder dengan konfirmasi, dukungan Git LFS | Selesai |
| 12 | Pemolesan tampilan (termasuk tema terang), tinjauan error, dokumentasi rilis | Selesai |

Versi saat ini: `0.12.0` (versionCode 12).

---

## Fitur yang Sudah Berjalan

- **Login GitHub (Device Flow)**: app menampilkan kode, pengguna memasukkannya di
  `github.com/login/device`. Tidak ada client secret di dalam app. Scope yang diminta:
  `repo`, `read:user`, dan `delete_repo` (untuk menghapus repository).
- **Token tersimpan terenkripsi** memakai `EncryptedSharedPreferences` (kunci dari Android Keystore).
  Token tidak pernah ditulis ke log. Token yang tidak valid (401) otomatis dihapus.
- **Riwayat commit**: tab Commits di detail repo menampilkan pesan, author, tanggal, dan hash. Ketuk satu commit untuk melihat daftar file yang berubah beserta jumlah baris (+/-).\n- **Branches**: tab Branches untuk memilih branch aktif yang dipakai di tab Files dan Commits.\n- **Activity**: daftar aktivitas GitHub kamu (sampai 50 item), dengan tombol refresh.\n- **Settings**: pesan commit default untuk upload, notifikasi upload (aktif setelah langkah 11), logout dengan konfirmasi, dan info versi aplikasi.\n- **Navigasi**: menu hamburger (drawer) di header, dan tombol upload di tengah bawah.
- **Repository**: daftar semua repo yang bisa diakses akun, dengan badge Public/Private,
  branch default, bintang, dan tanggal update. Bisa dibuat lewat dialog New Repository.
- **Repository**: di detail repo, menu titik tiga berisi Edit deskripsi, Ubah Public/Private, dan Hapus repository (dengan konfirmasi mengetik nama repo).
- **Profil**: halaman profil GitHub lengkap (repo publik, followers, following, perusahaan, lokasi, website), dibuka dari Dashboard.
- **Dashboard**: avatar, nama, username, bio, jumlah repository, jumlah commit yang kamu tulis,
  followers, following, repo terbaru, dan aktivitas terbaru.
- **Upload Project**: pilih folder (dengan subfolder) atau ZIP. ZIP bisa diekstrak lalu diunggah
  isinya, atau dikirim sebagai satu file. Struktur folder dipertahankan. Semua file dikirim
  sebagai satu commit lewat Git Data API. Commit hanya dibuat jika semua file berhasil.
  - Tidak pernah menghapus file di repository.
  - File yang namanya sama dengan file di repository dilewati, kecuali pengguna mengaktifkan
    "Timpa file yang sudah ada" dan mengonfirmasinya.
  - Retry per file (3 kali dengan jeda), dan tombol "Coba lagi yang gagal" yang hanya mengirim file yang belum berhasil.
- **Repository Explorer**: jelajahi folder dengan breadcrumb, ganti branch, buka dan edit file teks
  (commit baru setiap simpan, dengan deteksi konflik), buat file dan folder, hapus file dengan
  konfirmasi, unduh file ke penyimpanan perangkat.

Folder dan file yang otomatis diabaikan saat upload: `.git`, `.godot`, `.gradle`, `.idea`,
`.DS_Store`, `Thumbs.db`, `desktop.ini`.

---

## Batasan yang Diketahui

- **File di atas 2 GB** tidak bisa diunggah (batas Git LFS GitHub).
- **File LFS belum bisa diunduh asli dari Explorer.** Explorer masih membaca pointer LFS sebagai teks. Unduhan LFS akan ditambahkan di langkah berikutnya.
- **Kuota LFS akun gratis** 1 GB penyimpanan dan 1 GB bandwidth per bulan. Upload yang melewati kuota akan gagal dengan pesan kuota habis.
- **Izin notifikasi** (Android 13 ke atas) harus diberikan lewat pengaturan Android. Tanpa izin ini, upload tetap berjalan tetapi tidak menampilkan notifikasi.
- **Upload dibatalkan** hanya dengan menutup app dari pengaturan Android. Tombol batal belum tersedia.
- **Repository lebih dari sekitar 100 ribu file** tidak bisa dibaca penuh oleh GitHub API. Upload
  dibatalkan dengan pesan, supaya tidak ada file yang tertimpa tanpa sepengetahuan pengguna.
- **Tombol logout** masih sementara. Untuk keluar, hapus data app lewat Pengaturan Android. Tombol
  logout resmi akan ada di Settings (langkah 10).

---

## Struktur Kode

```
app/src/main/java/com/githubhub/app/
├── MainActivity.kt              # Gerbang login, lalu navigasi utama
├── data/                        # Akses GitHub API (tanpa UI)
│   ├── GitHubConfig.kt          # Client ID OAuth App (publik)
│   ├── GitHubHttp.kt            # Helper HTTP tunggal, penanganan error
│   ├── GitHubAuthApi.kt         # Device Flow, profil pengguna
│   ├── GitHubRepoApi.kt         # Daftar, detail, dan pembuatan repository
│   ├── GitHubActivityApi.kt     # Commit count dan aktivitas
│   ├── GitHubGitApi.kt          # Git Data API: blob, tree, commit, ref
│   ├── GitHubContentsApi.kt     # Contents API: baca, buat, ubah, hapus file
│   ├── UploadScanner.kt         # Membaca folder, ZIP, dan file tunggal
│   └── TokenStore.kt            # Penyimpanan token terenkripsi
└── ui/
    ├── theme/                   # Warna dan tema dark
    ├── navigation/AppNav.kt     # Bottom bar 5 menu dan rute
    ├── auth/                    # Layar login
    ├── home/                    # Dashboard
    ├── repos/                   # Daftar repository, dialog repo baru
    ├── upload/                  # Upload Project
    └── explorer/                # Detail repo, explorer, editor file
```

---

## Aset Desain

Aset diambil dari dua paket: `GITHUB_HUB_ASSETS` (sheet referensi) dan `GITHUB_HUB_HD_ASSETS`
(potongan HD). Karena sumbernya sheet berlatar pink, sebagian potongan perlu dicek ulang saat
dipakai.

**Sudah dipakai di app:**

| Resource | Dipakai di |
|---|---|
| `mipmap-*/ic_launcher.png`, `ic_launcher_round.png` | Ikon launcher (dari app icon 512 px) |
| `drawable-nodpi/github_hub_splash_logo.png` | Logo di layar login |
| `drawable-nodpi/ic_home.png`, `ic_folder.png`, `ic_upload.png`, `ic_history.png`, `ic_settings.png` | Ikon bottom bar |
| `drawable-nodpi/mascot_laptop.png` | Empty state tab Repos |

**Belum dipakai** (tersedia di paket HD, akan dipakai di langkah berikutnya):

- `04_ACTION_ICONS`: ikon aksi (edit, hapus, bagikan, salin, refresh, dll.)
- `05_STATUS_ICONS`: badge status, termasuk Public/Private
- `06_FILE_ICONS`: ikon tipe file. Versi di paket ini masih berupa huruf sederhana, jadi belum dipakai.
- `07_BUTTONS`, `08_UI_COMPONENTS`: komponen UI
- `09_MASCOT`, `10_BACKGROUNDS`, `11_DECORATIONS`, `12_DIALOGS`: dekorasi dan ilustrasi

Teks yang ada di gambar sketsa (misalnya "CHAOS-ARENA", angka statistik, atau "Updated 2h ago")
hanya contoh visual. Semua data di app berasal dari GitHub API.

---

## Build dan Install (Tanpa Android Studio)

1. Di Termux, pasang git: `pkg install git`
2. Masuk ke folder repo, lalu commit dan push:
   ```bash
   cd ~/GITHUB-HUB
   git add .
   git commit -m "pesan commit"
   git push
   ```
3. Buka tab **Actions** di GitHub dan tunggu job **Build APK** selesai (hijau).
4. Unduh artifact `app-debug` dari halaman run tersebut, lalu pasang APK-nya.
   Android akan meminta izin "Install unknown apps" untuk browser atau file manager yang dipakai.

Artifact di tab Actions hanya bisa diunduh oleh orang yang punya akses ke repo. Untuk membagikan
APK ke orang lain, buat GitHub Release (lihat bagian berikut).

### Membuat Release untuk dibagikan

Release dibuat otomatis saat tag versi di-push. Workflow `release.yml` membangun APK dan mengunggahnya ke halaman Release:

```bash
git tag v0.12.0
git push origin v0.12.0
```

Cara manual, kalau workflow tidak dipakai:

1. Buka repo, lalu **Releases** → **Draft a new release**.
2. Isi tag, misalnya `v0.11.0`.
3. Unggah file `app-debug.apk` yang sudah diunduh dari Actions.
4. Publish. Link Release bisa dibagikan ke pengguna.

### Menyiapkan OAuth App (sekali saja)

1. GitHub → Settings → Developer settings → OAuth Apps → New OAuth App.
2. Isi Homepage URL dengan repo ini dan Callback URL dengan URL apa pun (Device Flow tidak memakainya).
3. Centang **Enable Device Flow**, lalu salin Client ID ke `GitHubConfig.kt`.
   Client ID bersifat publik. Jangan pernah menaruh client secret di kode.

Semua pengguna memakai OAuth App yang sama, dan masing-masing login dengan akun GitHub-nya sendiri.

---

## Keamanan

- Token disimpan di `EncryptedSharedPreferences`, dan kuncinya dikelola Android Keystore.
- Token tidak pernah ditulis ke log.
- Scope OAuth dibatasi ke `repo`, `read:user`, dan `delete_repo`.
- Menghapus repository hanya bisa dilakukan setelah konfirmasi dengan mengetik nama repository.
- Token dari login lama tidak punya izin `delete_repo`. Jika menghapus repository gagal dengan pesan izin, hapus data app lalu login ulang.
- Tidak ada Personal Access Token atau client secret di dalam kode.
- Tindakan yang merusak (hapus file, timpa file) meminta konfirmasi.
