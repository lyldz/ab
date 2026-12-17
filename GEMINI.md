# Antigravity Proje Talimatları (ab)

- Her oturum başında ilk olarak `PROJE_REHBERI.md` (ve gerekirse `docs/DECISIONS.md`, `CLAUDE.md`) dosyasını oku ve projenin mevcut durumunu buradan öğren.
- Yeni bir özellik eklendiğinde, sürüm yükseltildiğinde veya mimari değiştiğinde `PROJE_REHBERI.md` dosyasını güncel tut.
- Compose, lifecycle, AGP ve Robolectric sürümlerini `gradle/libs.versions.toml`, Gradle sürümünü `gradle/wrapper/gradle-wrapper.properties` üzerinden birlikte uyumlu tut.
- Arayüzde sabit kodlanmış metin bırakma; her metni hem `res/values/strings.xml` hem `res/values-tr/strings.xml` içine ekle.
- Tüm su mutasyonlarını `AbApp` üzerinden geçir ki bildirim, widget ve QS Tile senkron kalsın; Room şeması değiştiğinde açık `Migration` yaz.
- Sürüm güncellerken `app/build.gradle.kts` (`appVersion`), `CHANGELOG.md` ve `fastlane/metadata/android/{en-US,tr-TR}/changelogs/<versionCode>.txt` dosyalarını birlikte güncelle.
