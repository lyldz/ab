# ab — Proje Rehberi & Mimari Dokümantasyonu

> **Son Güncelleme:** 2026-12-15 • **Aktif Sürüm:** `v0.5.5` (`versionCode = 505`) · **Ana Dal:** `main` · **Lisans:** `GPL-3.0-or-later`

## GitHub Durumu (2026-12-15 doğrulandı)

- `main`: [`27a48b4`](https://github.com/lyldz/ab/commit/27a48b47e3dc6f56ba73d2a2af57df3cf0aea7ae); uygulama sürümü `0.5.5` (`versionCode 505`).
- Son yayımlanan sürüm: [`v0.5.5`](https://github.com/lyldz/ab/releases/tag/v0.5.5), 2026-12-13.
- Son `main` CI: [run #249](https://github.com/lyldz/ab/actions/runs/49157959710), başarılı; release workflow da [başarıyla tamamlandı](https://github.com/lyldz/ab/actions/runs/49157984598).
- Açık PR'ler: [#59 Robolectric](https://github.com/lyldz/ab/pull/59), [#60 AGP](https://github.com/lyldz/ab/pull/60) ve [#62 Compose BOM](https://github.com/lyldz/ab/pull/62) CI başarısız; [#61 Gradle Wrapper](https://github.com/lyldz/ab/pull/61) CI başarılı ve birleştirilebilir durumda. [#39 KSP](https://github.com/lyldz/ab/pull/39) artık birleştirilmiş; açık PR değildir.

---

## 1. Proje Ne Yapar? (Gerçek Mimari & Çalışma Mantığı)

**ab**, tamamen çevrimdışı öncelikli, reklamsız, hesapsız ve izlemesiz (sıfır Google Play Services / Firebase / analitik) bir **Native Android (Kotlin / Jetpack Compose)** akıllı su takip uygulamasıdır.

### Temel Çalışma Mantığı
1. **Tek Veri Giriş Hattı (`AbApp.kt`):** Uygulama yaşam döngüsü boyunca manuel bağımlılık enjeksiyonu (Hilt yok) ile `appScope`, `AbRepository` (Room v3 + DataStore) ve `Reminders` örneklerini tutar. Tüm su ekleme/silme/düzenleme/geri alma ve yedek içe aktarma işlemleri `AbApp` üzerinden geçer; her değişiklik sonrası `afterChange()` otomatik olarak `reminders.reschedule()` ve `reminders.refreshNotification()` çağırarak arayüz, bildirim, Glance widget ve Hızlı Ayarlar karesini (Quick Settings Tile) senkron tutar.
2. **Saf Hidrasyon Motoru (`core/Hydration.kt` & `data/SettingsStore.kt`):**
   - Günlük hedef: `goalOverrideMl` (500–8000 ml) tanımlıysa doğrudan kullanılır; değilse `max(minGoalMl, mlPerKg * weightKg) + activityExtra + tempExtra(today)` (varsayılan `minGoalMl = 1500`, `mlPerKg = 25`, aktivite `0/+250/+500`, sıcaklık eklemesi yalnızca `tempDay == today` iken `<=20°C: 0`, `21–25: +250`, `26–30: +500`, `31–35: +750`, `>35: +1000`).
   - **Sabit Günlük Aralık, Dinamik Miktar:** `reminderIntervalMin()` özel aralık (`15–240 dk`) verilmişse onu, yoksa `baseIntervalMin(windowStartMin, windowEndMin, cupMl, planGoalMl)` sonucunu kullanır (hava durumu eki aralığı sıklaştırmaz). Geri kalındığında bildirim yağmuru yapmaz; `nextPlan` önerilen bardak miktarını `50 ml` adımlarla (`100–500 ml`) artırır.
   - Rutin penceresi `uyanış -> yatış - stopBeforeBedMin` (varsayılan 120 dk; 06:30–20:00), tempo (`pace`) pencere boyunca doğrusal beklenene göre `±paceToleranceMl` (varsayılan ±50 ml) hesaplanır.
3. **Kalıcı Depolama & Yedekleme:**
   - **Room v3 (`data/Db.kt`):** `intake(id, atMs, ml, source)` (`APP=0, NOTIFICATION=1, WIDGET=2, TILE=3`) ve tarihsel istatistikler için `day_goal(day, goalMl)` tabloları. Açık `MIGRATION_1_2` ve `MIGRATION_2_3` tanımlıdır (`exportSchema = true`, şema `app/schemas`).
   - **DataStore (`data/SettingsStore.kt`):** `sanitized()` ile sınır denetimli 35+ ayar alanı ve geçmişi koruyan `resetToDefaults`.
   - **JSON Yedekleme (`data/Backup.kt`):** SAF dosya seçiciyle `ab-backup` v1 dışa/içe aktarım (`atMs+ml` tekrarsız birleştirme + ayar ve dil eşitleme).
4. **Alarm, Bildirim, Hava Durumu, Widget & Güncelleyici:**
   - `Reminders.kt`: Tek hatırlatma alarmı (`reqCode 0`) + sabah hava durumu alarmı (`reqCode 1`). İsteğe bağlı `SCHEDULE_EXACT_ALARM` izni varsa ve `preferExactAlarm` açıksa `setExactAndAllowWhileIdle`, aksi hâlde `setAndAllowWhileIdle` kullanır (`+5 sn` alt sınırı). Xiaomi/MIUI uyumu için hatırlatma anında sessiz durum bildirimini kapatıp yeni sesli uyarı açar.
   - `WeatherApi.kt` + `Loc.kt`: Günde bir kez Open-Meteo üzerinden maksimum sıcaklık çeker (yaklaşık `~11 km` yuvarlanmış konum veya manuel şehir arama).
   - `AbWidget.kt` (Jetpack Glance), `AbTileService.kt` (Hızlı Ayarlar Karesi) ve `Updater.kt` (GitHub Releases manuel kontrol, sıkı repo URL denetimi, `.sha256` ve APK imza doğrulaması sonrası `FileProvider` kurulumu).
5. **Arayüz & Tema:** Derin Gece Laciverti & Elektrik Turkuazı (Palette 2, OLED siyah koyu + açık + sistem teması), gömülü Plus Jakarta Sans yazı tipi, 4 sekmeli alt menü (`HomeScreen`, `StatsScreen`, `HistoryScreen`, `SettingsScreen`), `ProfileScreen`, 5 adımlı `OnboardingScreen`, çift katmanlı dalgalı `WaterOrb` (eklenen/silinen ml miktarına göre `0.55x–2.6x` ölçeklenen, `520 ms` uçuş süreli parabolik ekleme/geri alma damlaları için Ayarlar'da canlı önizleme kutusuyla seçilebilen birbirinden belirgin 3 organik stil — `Küre` yarı saydam büyük cam küre + eş merkezli dalga halkası / `Kuyruk` Bezier eğrisini izleyen uzun kavisli su şeridi + yönlü sıçrama / varsayılan `Serpinti` genişçe açılan 5–7 damlacık + 7–8 boncuklu taç sıçraması — hacimle orantılı çarpma/çekilme çalkantısı, Bugünkü Zaman Çizelgesi'ndeki en son dolu daireye tek dokunuşla geri alma ve o daireye uçan tersine damla, su dalgasıyla maskelenen çift renkli orta metin, %100 hedef dış parlaması ve akıcı sayaç geçişi), uygulama içi TR/EN dil seçimi (`AppLocale.kt`) ve `ml` / `fl oz` birim desteği. Ana ekrandaki aylık takvim kalıcı günlük kayıtlardan toplamları, hedefe ulaşma rozetlerini, seçili günün kayıtlarını ve aylık özeti gösterir; hedef durumu günlük hedef anlık görüntülerine dayanır, günlük ortalama kayıtsız günleri sıfır sayarak geçen takvim günlerine bölünür.

---

## 2. Klasör ve Dosya Yapısı

### A. Android Uygulaması (`app/src/main/`)
| Dosya / Klasör | Görev |
|---|---|
| `app/build.gradle.kts` & `gradle/libs.versions.toml` | Tek kaynak `appVersion` / `versionCode`, R8 + kaynak küçültme (`isMinifyEnabled = true`, `isShrinkResources = true`), bağımlılık sürümleri ve CI `*SmokeTest` kapısı. |
| `AndroidManifest.xml` | `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, `POST_NOTIFICATIONS`, isteğe bağlı `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES` izinleri, `FileProvider`, alıcılar, Glance widget ve `AbTileService`. |
| `AbApp.kt` & `MainActivity.kt` | Manuel DI kökü, tek veri mutasyon hattı, edge-to-edge ekran, tema/dil sarmalayıcısı ve 4 sekmeli ana kabuk. |
| `core/{Hydration,Day,Stats,Version}.kt` | Saf test edilebilir çekirdek mantık: hedef/plan/tempo formülleri, yaz saati uyumlu gün sınırları, seri/grafik istatistikleri, sürüm kod adları. |
| `data/{Db,SettingsStore,AbRepository,Backup,WeatherApi,Loc,Updater}.kt` | Room v3 + migrasyonlar, DataStore ayarları, tek depo katmanı, JSON yedekleme, Open-Meteo istemcisi, `LocationManager` yardımcısı ve imzalı GitHub APK güncelleyici. |
| `notify/{Notifier,Reminders,Receivers}.kt` | Bildirim kanalları (`reminders`, `goal_updates`), AlarmManager planlayıcı, `ReminderReceiver` ve `SystemEventsReceiver` (`BOOT_COMPLETED`, `DATE_CHANGED`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`). |
| `widget/AbWidget.kt` & `tile/AbTileService.kt` | Jetpack Glance ana ekran widget'ı ve Hızlı Ayarlar karesi. |
| `ui/*` & `ui/theme/Theme.kt` | Compose ekranları (`Home`, `Stats`, `History`, `Settings`, `Profile`, `Onboarding`), `WaterOrb` / `Vessels`, `MainViewModel`, `Format`, `AppLocale` ve Palette 2 tema token'ları. |
| `res/values/` & `res/values-tr/` | Eksiksiz İngilizce ve Türkçe metin kaynakları (sıfır sabit kodlanmış UI metni). |

### B. Testler, Dokümanlar & CI/CD
| Dosya / Klasör | Görev |
|---|---|
| `app/src/test/java/com/lyldz/ab/` | 15 test sınıfı (`HydrationTest`, `DayTest`, `StatsTest`, `VersionTest`, `MigrationTest`, `CupDialogSmokeTest`, `AbRepositoryTest`, `BackupTest`, `SettingsStoreTest`, `UpdaterTest`, `WeatherApiTest`, `NotifyAndOfflineTest`, `FormatTest`, `SmokeTest`, `ScreenshotSmokeTest`). |
| `docs/{SPEC,DECISIONS,ARCHITECTURE,TODO}.md`, `ab.md`, `CHANGELOG.md`, `CLAUDE.md` | Teknik şartname, mimari kararlar, görev listesi, sürüm geçmişi ve oturum notları. |
| `fastlane/metadata/android/{en-US,tr-TR}/` | Mağaza metinleri ve `versionCode` bazlı sürüm notları. |
| `.github/workflows/ci.yml` | `main` push ve PR'larda `CI=true` ile `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` çalıştırır, debug APK ve ekran görüntülerini artifact olarak yükler. |
| `.github/workflows/release.yml` | `v*` etiketinde `KEYSTORE_BASE64` ile imzalı release APK derler, `.sha256` üretir ve GitHub Release oluşturur. |

---

## 3. Tamamlanan Özellikler & Yapılacak İşler

### Tamamlananlar
- [x] Sabit aralıklı / dinamik miktarlı akıllı su hatırlatma motoru ve 5 adımlı kurulum sihirbazı.
- [x] Çift katmanlı dalga animasyonlu `WaterOrb`, `ProfileScreen`, 6 kategorili / 19 dinamik kontrollü `SettingsScreen` ve varsayılanlara sıfırlama.
- [x] Geçmiş gün su girişi ve ana ekranda aylık takvim (günlük miktar/hedef durumu, seçili gün kayıtları ve aylık özet), uygulama içi TR/EN dil seçimi ve `ml` / `fl oz` birim desteği.
- [x] Jetpack Glance widget, Hızlı Ayarlar karesi (QS Tile), isteğe bağlı `SCHEDULE_EXACT_ALARM` ve test bildirimi.
- [x] Open-Meteo hava durumu entegrasyonu, SAF tabanlı JSON yedekleme/geri yükleme ve `.sha256` + imza doğrulamalı GitHub güncelleyici.
- [x] 14 birim, Robolectric ve ekran görüntüsü duman testi paketi.

### Yarım Kalan / Yapılacak İşler
- [ ] **Gerçek Cihaz Doğrulaması:** MIUI/Samsung cihazlarda Doze/alarm zamanlaması ve mevcut kurulumlarda Room v1→v2→v3 geçişinin fiziksel cihazda doğrulanması.
- [ ] **Erişilebilirlik Denetimi:** TalkBack ve büyük yazı tipi ölçeklerinde tüm ekranların test edilmesi.
- [ ] **Room Şema & Kalite Otomasyonu:** CI'a `ktlint`/`detekt` eklenmesi.
- [ ] **SDK & Mağaza Hazırlığı:** `targetSdk 35/36` + AGP 9 geçişi ve Play Store / F-Droid yayın hazırlıkları.

---

## 4. İleride Eklenecek Özellikler (Roadmap)
1. **v0.4.0 · Pınar (tamamlandı):** İsteğe bağlı içecek türleri (`v0.4.0` yayını, PR #83). Hidrasyon katsayısı uygulanmaz; yeni özellik fikirleri için kararlar `docs/DECISIONS.md`'ye kaydedilmelidir.
1b. **Su Kilidi 2/3 (özellik dalında):** Tam ekran "Su zamanı" uyarısı (`ui/LockActivity`, `water_lock` kanalı, `SOURCE_LOCK = 4`), Ayarlar'da mod/izin sihirbazı (`ui/LockSetupSection`) ve görüşme sırasında harcamadan yeniden planlama (`Reminders.onLockFire`). Yalnızca yumuşak kademe.
1c. **Su Kilidi 3/3 (özellik dalında):** Sert kilit modu `LockMode.OVERLAY`: `notify/LockOverlayService` (`specialUse` ön plan hizmeti, `TYPE_APPLICATION_OVERLAY`), ekran kapalı/cihaz kilitli/arama/beyaz liste (`core/LockSuppression`, `data/ForegroundApp`, kullanım erişimi) durumlarında harcamadan 5 dk sonra yeniden deneme; hizmet ya da katman başlamazsa FULLSCREEN'e düşer. Acil arama (`tel:112`), bugünlük kapat, uygulamayı aç ve otomatik bırakma her durumda vardır. Beyaz liste `SettingsStore`/`Backup` içinde tutulur.
2. **Akıllı Geri Çekilme:** Göz ardı edilen bildirimlerde otomatik sıklık azaltma.
3. **Ekosistem:** Health Connect ve Wear OS entegrasyonu (sıfır izleme ilkesinden ödün vermeden).

---

## 5. Dikkat Edilmesi Gereken Teknik Kısıtlar
- **Sıfır İzleme:** Google Play Services, Firebase, reklam, analitik veya kullanıcı hesabı kesinlikle eklenmemelidir.
- **Bağımlılık Kilidi:** `lifecycle = 2.7.0` sürümü Compose BOM `2024.06.00` ile kilitlidir (`2.8.0` açılışta çöker).
- **Alarm İzni Kuralı:** `SCHEDULE_EXACT_ALARM` isteğe bağlıdır; `USE_EXACT_ALARM` **asla** kullanılmamalıdır.
- **Sabit Metin Yasağı:** Tüm kullanıcı metinleri hem `res/values/strings.xml` hem `res/values-tr/strings.xml` içine eklenmeli, kesme işaretleri `\'` ile kaçırılmalı, Türkçe büyük/küçük harf dönüşümlerinde `Locale("tr")` kullanılmalıdır.
- **Şema & Formül Disiplini:** `AbDb` değişikliklerinde açık Room migrasyonu yazılmalı; `docs/SPEC.md` içindeki hedef/hatırlatma formüllerinden sapma olacaksa önce `docs/DECISIONS.md` güncellenmelidir.
- **Sürüm & Düşük RAM:** Tek seferde yalnızca bir `./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1g` çalıştırılmalı; sürüm çıkışında `app/build.gradle.kts` (`appVersion`), `CHANGELOG.md` ve `fastlane/.../changelogs/<versionCode>.txt` (TR+EN) birlikte güncellenmelidir. Keystore dosyaları asla commit edilmemelidir.
