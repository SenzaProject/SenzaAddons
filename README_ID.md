# Senza Addon's untuk TranSettings (XOS 16.3.0)

## Isi
- `src/` – kode Java (UI tanpa resource, jadi arsc tidak perlu diubah)
- `assets/senza_logo.png` – logo di header halaman
- `.github/workflows/build.yml` – build `classes5.dex` lewat GitHub Actions
- `manifest_snippet.xml`, `pref_snippet.xml`, `banner_hook.smali.txt` – patch manual

## Langkah
1. Push folder ini ke repo (Termux), jalankan Actions, unduh artifact `classes5.dex`.
2. MT Manager → buka TranSettings.apk:
   - Tambahkan `classes5.dex` ke root APK.
   - Tambahkan `assets/senza_logo.png` ke folder `assets/` APK.
   - Edit `AndroidManifest.xml`: tempel `manifest_snippet.xml` di dalam `<application>`.
   - Cari `device_name_preference` di XML layar Ponsel saya, tempel `pref_snippet.xml` tepat sesudahnya.
3. Simpan, tanda tangani ulang (sesuai tanda tangan ROM, karena sharedUserId system), pasang ke ROM.
4. Beri akses root ke Settings pada manajer root.

## Catatan jujur
- Belum dikompilasi dan diuji di perangkat. Lingkungan saya tidak punya android.jar dan alat APK. Hanya sintaks yang saya periksa. Build Actions akan menunjukkan kalau ada error.
- Node CPU/GPU berbeda tiap kernel. Jika tidak ditemukan, bagian itu menampilkan pesan, bukan crash.
- Driver grafis: mengatur ANGLE global dan renderer UI. Game yang memilih API sendiri tidak dipaksa.
- Thermal: menghentikan service thermal dan mematikan zona kernel. Proteksi hardware/baterai tetap ada. Ada dialog peringatan.
- Mode tidur menghentikan semua app pihak ketiga yang tidak di-whitelist (termasuk alarm/musik/chat). Atur whitelist dulu.
- OpenDNS belum pasti mendukung DNS-over-TLS. Jika tidak merespons, otomatis kembali ke Otomatis.
- Banner kustom butuh hook smali satu baris (lihat `banner_hook.smali.txt`). Kirim smali class kartu XOS, nanti saya tentukan titiknya.
