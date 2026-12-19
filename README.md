# Aland 2.0 (Dynamic Island untuk Android)

## Cara build APK
- Android Studio: File > Open folder ini, tunggu sync, lalu Build > Build APK(s).
- Tanpa PC: upload isi folder ini ke GitHub (branch main), buka tab Actions > "Build APK" > Run workflow, lalu unduh artifact Aland-debug-apk.
- Terminal (Gradle 8.7 + JDK 17): `gradle assembleDebug` -> app/build/outputs/apk/debug/app-debug.apk

## Setelah install
1. Beri izin "tampil di atas aplikasi lain".
2. Beri akses notifikasi (musik, notifikasi, panggilan).
3. (Opsional) izinkan jawab/tolak panggilan.
4. Nyalakan "Aktifkan Island".
