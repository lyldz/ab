# Antigravity Proje Talimatları (ab)

- Her oturum başında ilk olarak `PROJE_REHBERI.md` (ve gerekirse `docs/DECISIONS.md`, `CLAUDE.md`) dosyasını oku ve projenin mevcut durumunu buradan öğren.
- Yeni bir özellik eklendiğinde, sürüm yükseltildiğinde veya mimari değiştiğinde `PROJE_REHBERI.md` dosyasını güncel tut.
- Sıfır izleme ilkesini koru: Google Play Services, Firebase, reklam, analitik veya hesap sistemi ekleme.
- `lifecycle = 2.7.0` sürümünü Compose BOM `2024.06.00` ile uyumlu kalması için yükseltme; `USE_EXACT_ALARM` iznini kesinlikle kullanma.
- Arayüzde sabit kodlanmış metin bırakma; her metni hem `res/values/strings.xml` hem `res/values-tr/strings.xml` içine ekle.
- Tüm su mutasyonlarını `AbApp` üzerinden geçir ki bildirim, widget ve QS Tile senkron kalsın; Room şeması değiştiğinde açık `Migration` yaz.
- Sürüm güncellerken `app/build.gradle.kts` (`appVersion`), `CHANGELOG.md` ve `fastlane/metadata/android/{en-US,tr-TR}/changelogs/<versionCode>.txt` dosyalarını birlikte güncelle.
