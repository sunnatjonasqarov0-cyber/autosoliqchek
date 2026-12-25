# AutoSoliqChek (Android ilova)

Yandex Go, Fasten, Wildberries, bank ilovalari va SMS orqali kelgan `ofd.soliq.uz` / `ofd.uz` fiskal chek havolalarini avtomatik ushlab, **Soliq (`uz.soliq.mobile`)** ilovasiga uzatuvchi Android ilova.

## Tayyor APK olishning 2 usuli

### 1-usul: Android Studio o'rnatmasdan (GitHub Actions orqali 2 daqiqada)
1. GitHub.com da yangi (Private yoki Public) repozitoriy yarating.
2. Ushbu ZIP ichidagi barcha fayllarni (`.github/workflows/build-apk.yml` bilan birga) repozitoriyga yuklang.
3. GitHub da **Actions** bo'limiga kiring — **Build AutoSoliqChek APK** avtomatik ishga tushadi.
4. 1-2 daqiqadan so'ng pastki qismdagi **Artifacts** bo'limidan `AutoSoliqChek-APK` ni yuklab oling, ichidagi `app-debug.apk` ni telefoningizga o'rnating.

### 2-usul: Android Studio orqali (Kompyuterda)
1. ZIP arxivni oching.
2. Android Studio da **Open** orqali `AutoSoliqChek` papkasini tanlang.
3. Gradle sinxronlash tugagach, **Build -> Build Bundle(s) / APK(s) -> Build APK(s)** ni bosing.
4. Tayyor APK fayli `app/build/outputs/apk/debug/app-debug.apk` manzilida chiqadi.

## Telefonda sozlash
1. Ilovani o'rnatib oching.
2. Android 13+ bo'lsa: *Sozlamalar -> Ilovalar -> AutoSoliqChek -> yuqori o'ng 3 nuqta -> Cheklangan sozlamalarga ruxsat berish (Allow restricted settings)*.
3. Ilova ichidagi 1, 2 va 3-tugmalar orqali barcha ruxsatlarni `YOQILGAN` holatiga keltiring.
4. *Sozlamalar -> Ilovalar -> AutoSoliqChek -> Batareya -> Cheklovsiz (Unrestricted)* qilib qo'ying.
