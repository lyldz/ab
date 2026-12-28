# Değişiklik günlüğü

[Keep a Changelog](https://keepachangelog.com/tr/1.1.0/) biçimi, [SemVer](https://semver.org/lang/tr/) sürümleme.

## [Unreleased]

## [0.6.5] - 2026-12-28

### Fixed

- Uygulama içi güncelleyicinin her denetimde başarısız olması düzeltildi: istek başlıkları artık bağlantı açılmadan önce, her yönlendirme adımında uygulanır.
- **Tek seferlik elle kurulum:** `v0.6.2`–`v0.6.4` sürümleri bu güncellemeyi uygulama içinden alamaz. `v0.6.5` APK'sını GitHub sürüm sayfasından indirip mevcut uygulamanın üzerine kurun (kaldırmayın, verileriniz korunur).

## [0.6.4] - 2026-12-28

### Changed

- Android 16 (API 36+) canlı durum bildiriminde gelecekte planlı bir içme uyarısı varken yüzde yerine bir sonraki içme uyarısına canlı geri sayım kronometresi gösterilir; su ekleme, ayar değişikliği ve sabah rutin yenilemesinde süre anında güncellenir.
- Günlük hedefe/üst sınıra ulaşıldığında, aktif pencere bittiğinde veya gecikmiş/kapalı hatırlatma durumunda negatif sayaç oluşmaması için güvenli şekilde mevcut yüzde (`%XX`) kısa çipine geri dönülür.
- **HyperOS 3 ipucu:** Geri sayımın sol üst durum çubuğu hapında görünmesi için uygulama bildirim ayarlarında **Xiaomi HyperIsland** kapalı, **Canlı güncellemeler** açık olmalıdır.

## [0.6.3] - 2026-12-28

### Added

- Android 16 (API 36+) Canlı Güncellemeler ve Xiaomi HyperIsland desteği eklendi: `POST_PROMOTED_NOTIFICATIONS` izni, `targetSdk = 36`, 3 parçalı Palette 2 `Notification.ProgressStyle` ilerleme çubuğu, kısa yüzde çipi (`%50` / `50%`) ve mevcut 3 hızlı eylem korundu.
- Sessiz canlı durum bildirimi için ayrı `status_live` kanalı (`IMPORTANCE_LOW`, ses/titreşim/rozet kapalı) eklendi; zamanlı hatırlatmaların `reminders` kanalı ve ses/titreşim davranışı korundu.

### Changed

- Zamanlı hatırlatmadan su eklendiğinde bildirim canlı durum görünümüne geri döner; yeniden başlatma ve güncelleme sonrasında canlı durum bildirimi otomatik tazelenir. API 36 öncesi cihazlarda mevcut `NotificationCompat` yoluna güvenli geri dönüş sağlanır.

## [0.6.2] - 2026-12-28

### Security

- Uygulama içi güncelleme indirmelerinde adres, alan adı ve yönlendirme doğrulaması sıkılaştırıldı; SHA-256 özeti zorunlu ve APK imzası doğrulamalı kurulum korundu.
- AndroidManifest'te açık metin trafiği (`usesCleartextTraffic=false`) ve otomatik yedekleme (`fullBackupContent=false`) açıkça kapatıldı.
- Yedek içe aktarmada içe alınacak kayıt ve hedef sayısına üst sınır eklendi.

## [0.6.1] - 2026-12-24

### Fixed

- Widget, varsayılan bardakla birlikte üç farklı hızlı ekleme miktarını da gösterir. Dört miktar olduğunda Özel düğmesi ikinci satıra geçer.

## [0.6.0] - 2026-12-23

### Added

- Geçmiş takvimi aylık özeti ve seçili günün kayıtlarını gösterir.

### Fixed

- Yaz saati ve saat dilimi geçişlerinde kayıt saatleri, günlük toplamlar ve alarm planı yerel saate göre hesaplanır.
- Sessiz durum bildirimi kapalıyken zamanlı hatırlatmalar bildirim çekmecesinde kalır.
- Su ekleme sonrası geri alma yalnızca başarıyla eklenen kaydı siler.
- Konum değiştiğinde eski konumdan gelen sıcaklık yanıtı yeni hedefe uygulanmaz.
- Silinen kayıt geri alınırken günlük sınır kontrol edilir. Yedekten yüklenen kayıtlar ve hedefler tek Room işlemiyle uygulanır.
- Yedek boyut sınırı dosya okunurken uygulanır. İndirilen APK'nın paket kimliği, imzası ve sürüm kodu kurulumdan önce doğrulanır.

### Changed

- Uygulama kayıtlarının ve ayarlarının taşınması için kullanıcı tarafından başlatılan JSON yedeği kullanılır.

## [0.5.6] - 2026-12-17
### Added
- `WaterOrb` boş (%0) halde de küre dibinde ince, dalgalanan bir taban su tabakası gösterir; ekrandaki `0%` ve `0 ml` metinleri değişmez.
- Sensör kullanmadan, zaman bazlı yavaş sarkaç sallanması: su yüzeyi, parıltı çizgisi ve çift renkli orta metin maskesi aynı eğimle hizalı kalır; "Sürekli su dalgası" kapatılınca yumuşakça durur.
### Changed
- Lint düzeltmesi: composable'larda yerel ayar `LocalConfiguration`'dan, kaynak metinleri `LocalResources`'tan okunur (`NonObservableLocale`, `LocalContextGetResourceValueCall`).
- `docs/design/icon/svg/*` dosyaları (README logosu dahil) eski damla-A çiziminden güncel Konsept A damla-ligatür `ab` çizimine taşındı; `docs/design/icon/README.md` yeni konsepti anlatır.

## [0.5.5] - 2026-12-13
### Added
- Ayarlar ekranındaki **Damla efekti stili** seçicisinin hemen altına kompakt (`92dp`) canlı önizleme kutusu eklendi: stil çipi değiştiğinde seçili uçuş + çarpma animasyonunu otomatik oynatır ve dokununca tekrar eder.
### Changed
- Uçan damla süresi (`310 ms` → `520 ms`) gözle net okunacak şekilde uzatıldı; ml tabanlı hacim ölçeklemesi (`200 ml = 1.0x`, `400 ml = 2.0x`) korundu.
- 3 damla stili cihazda birbirinden açıkça ayrılacak şekilde yenilendi: **Küre** (izsiz, `14dp` tek büyük yarı saydam cam küre + çarpmada boncuksuz eş merkezli dalga halkası), **Kuyruk** (Bezier eğrisini izleyen `58dp` kavisli ve incelen su şeridi + `7dp` ince baş + yönlü sıçrama) ve **Serpinti** (`55–80dp` yelpazede kademeli ulaşan 5–7 damlacık + 7–8 boncuklu zengin taç sıçraması).

## [0.5.4] - 2026-12-13
### Added
- Eski sivri uçlu uçan damla yerine 3 yeni organik su damlası stili: **Küre** (cam su küresi + squash & stretch + 2 inci kabarcık), **Kuyruk** (gerçek fizik yönünde dolgun yuvarlak gövde önde, şeffaflaşan yumuşak kuyruk arkada + 2 boncuk) ve varsayılan **Serpinti** (merkez ana damla + miktara göre 3–6 uydu damlacık).
- Su yüzeyine çarpma anında yukarı/yana sıçrayıp yerçekimiyle sönümlenen çarpma sıçrama boncukları (3 stilde de; Serpinti'de daha zengin).
- Ayarlar ekranında **Dolum çalkantısı** altına 3 seçenekli **Damla efekti stili** seçicisi (`SettingsStore` ve JSON yedekleme uyumlu).
### Changed
- Hem su ekleme hem de Bugünkü Zaman Çizelgesi'nden geri alma (undo) uçan damlaları seçili stile ve hacim ölçeklemesine (`200 ml = 1.0x`, `400 ml = 2.0x`) göre çizilir.

## [0.5.3] - 2026-12-13
### Added
- Eklenen ve geri alınan su miktarına (ml) göre ölçeklenen uçan damla boyutu ve çarpma/çekilme çalkantısı (`200 ml = 1.0x`, `400 ml = 2.0x`, `0.55x–2.6x` aralığı).
- Ana ekrandaki "Bugünkü Zaman Çizelgesi" kartında en son dolu daireye tek dokunuşla geri alma (ince vurgu halkası, hafif dokunsal geri bildirim, uzun basınca düzenleme).
### Changed
- Geri alma tersine damlası kırpılmayan üst katmana taşındı: `WaterOrb` su yüzeyinden miktara göre ölçeklenerek kopar, parabolik yayla doğrudan dokunulan zaman çizelgesi dairesine uçar ve su yüzeyinde çekilme dalgası oluşturur.
- Üstteki geçici geri-al hapının varsayılan görünme süresi `1.8 sn` → `3.6 sn` olarak güncellendi.

## [0.5.2] - 2026-12-13
### Added
- Su eklemede düğmeden `WaterOrb` su yüzeyine parabolik (Quadratic Bezier) yayla uçan turkuaz damla ve çarpma anında senkron seviye/çalkantı yükselişi (`motionWater` ayarına duyarlı).
- Geri alma (Undo) ve bugünkü kaydı silme işlemlerinde su yüzeyi kenarından kopup soluklaşan damlacık efekti.
- %100 hedefe ulaşıldığında `WaterOrb` çevresinde yumuşak dış parlama (radial glow) ve akıcı sayaç geçişi.
### Changed
- `WaterOrb` ortasındaki opak hap arka planı kaldırılarak su dalgasıyla maskelenen çift renkli (su üstü koyu/açık, su içi yüksek kontrastlı beyaz) orta metin yapısına geçildi.

## [0.5.1] - 2026-12-12
### Changed
- v0.5.1 sürüm meta verileri ve mağaza sürüm notları güncellendi.

## [0.5.0] - 2026-12-12
### Added
- Ana ekrana entegre aylık takvim: gün toplamları, erişilebilir hedef rozeti, seçili günün kayıtları ve aylık toplam/hedef günü/ortalama özeti (günlük ortalama kayıtsız günleri sıfır sayar).
### Changed
- Ana gezinme üç ana hedefe sadeleşti: Geçmiş/Grafikler, Bugün ve Ayarlar. Dar ekranlarda üç öğeli alt gezinme, geniş ekranlarda solda 1 birim Geçmiş/Grafikler, ortada 2 birim Bugün ve sağda 1 birim Ayarlar görünümü kullanılır.
- Today ekranındaki ay takvimi kaldırılarak geçmiş ve aylık kayıtlar sol Geçmiş/Grafikler alanına taşındı.

## [0.4.0] - 2026-12-12
### Added
- İsteğe bağlı içecek türleri (#67): Ayarlar’dan açıldığında su, çay, kahve ve maden suyu bardak/düzenleme akışlarında seçilebilir.
### Changed
- Room veritabanı v4’e yükseltildi; mevcut `intake` kayıtları varsayılan olarak su türünde korunur.

## [0.3.14] - 2026-12-10
### Added
- Ana ekran üst çubuğunda logonun yanında sönük `vX.Y.Z` sürüm etiketi (#69).

## [0.3.13] - 2026-12-10
### Fixed
- Bardak diyaloğu yatay modda, büyük yazı boyutunda ve klavye açıkken artık kaydırılıyor (denetim B-07).
### Removed
- Kullanılmayan kod: `core/Slosh.kt`, `QUICK_VESSEL_ML`, `coerceIntakeMl`, `ozToMl`, `IntakeDao.lastId()` ve yalnız onları sınayan testler (B-10).
### Changed
- Room şeması artık `app/schemas` altına dışa aktarılıyor; veritabanı sürümü (v3) ve migration'lar aynı (B-11).
### Tests
- `CupDialogSmokeTest`: alçak alan + %200 yazıda kaydırma, ön ayar kaydetme/seçme/uzun basarak silme.
- `MigrationTest`: v1 veritabanından 1→2→3 geçişi.


## [0.3.12] - 2026-12-09
### Changed
- Ayarlar ekranı 5 gruba yeniden düzenlendi (#73): **Hedef ve gün düzeni** (Profil ve hedef kısayolu, kalkış/yatış, bugünkü üst sınır bilgisi, katlanır Gelişmiş), **Bildirimler**, **Bardak ve kısayollar**, **Görünüm ve su efektleri**, katlanır **Veri ve uygulama**. Yalnız yerleşim ve başlıklar değişti; ayar alanları, varsayılanlar ve yedek biçimi aynı.
### Added
- Günlük toplam suya üst sınır (#72): sınır = min(o günün hedefi × 2, 8000 ml). Sınıra ulaşınca ekleme tamamen engellenir ve "Günlük sınıra ulaştın (X L)" uyarısı çıkar (kısmi ekleme yok). Ana ekran, geçmiş (o günün hedefiyle), widget, Hızlı Ayarlar kutucuğu, bildirim aksiyonu ve kayıt düzenleme aynı tek denetimden geçer; sınırdayken ana ekle düğmesi sönük görünür.
- 5 yeni gelişmiş ayar (Ayarlar > Hedef ve istatistik, gelişmiş): en az ve en çok hatırlatma miktarı, ipucu gösterim sayısı, ağ zaman aşımı ve arka plan hava denetimi sınırı. Varsayılanlar eski sabit değerlerle aynıdır (100 ml, 500 ml, 3, 10 sn, 6 sn); yedek dışa/içe aktarma ve sıfırlama bu ayarları da kapsar. Eski yedekler bozulmadan yüklenir.
### Fixed
- Su efekti anahtarları (#71): "Sürekli su dalgası" kapalıyken yüzey artık düz ve durgun (dalga genliği yumuşakça sıfırlanır); "Taşma efekti" kapalıyken halka ve zerrecikler hiç çizilmez; "Dolum çalkantısı" etiketi (eski: telefonun eğimi) gerçek davranışı anlatır.
- Tam uygulama denetimi (`docs/AUDIT_RAPORU.md`): boş `AlarmManager` çökmesi, Ayarlar'da hızlı ardışık değişikliklerin geri alınması, en az/en çok hatırlatma tutarsızlığı, fl oz birim tutarsızlıkları, dar ekranda taşan çip/buton satırları, çift dokunma, güncelleme kurulum hatası, küçük dokunma hedefleri. Bardak diyaloğu iç kaydırması açık kaldı (B-07).
### Tests
- `HydrationTest` / `AbRepositoryTest`: üst sınır hesabı (2×hedef > 8000 durumu, sınırın tam üstü/altı), sınırda ekleme reddi, geçmiş gün, düzenlemeyle aşma reddi.
- `WaterEffectsTest`: dalga genliği ve taşma çizim mantığı.
- `AuditSmokeTest`: yeni ayar grupları, katlanır Gelişmiş/Veri ve uygulama ve Profil kısayolu.
- `SettingsAllKeysTest`: her ayar alanı için varsayılan, uç değer, yedek gidiş-dönüşü ve eski davranış korunumu; alan sayısı koruması.

## [0.3.11] - 2026-11-25 · Testi
### Added
- 19 yeni dinamik ayar ve aç/kapa anahtarı (sessiz durum bildirimi, sabah hava durumu bildirimi, tam zamanında alarm tercihi, özel hatırlatma aralığı, yatıştan önce durma süresi, bildirim 2. hızlı düğme, widget hızlı ekleme miktarları, Hızlı Ayarlar onay mesajı, su dalgalanma/sürekli dalga/taşma efekti, keşif ipuçları, geri-al süresi, kilo başına ml katsayısı, minimum otomatik hedef, yüksek hedef uyarı eşiği, tempo toleransı, varsayılan grafik dönemi, geçmiş gün sayısı ve seri hesaplama penceresi).
- Ayarlar ekranı mantıksal 6 kategori altında toplandı, her ayara açıklayıcı alt metin eklendi ve **Varsayılanlara Sıfırla** (su geçmişini koruyarak) özelliği entegre edildi.
### Fixed
- `motion_water` anahtarı kullanıcı arayüzünde görünür ve reaktif hale getirildi.
- `fl oz` birim seçimi artık bildirim, widget, Hızlı Ayarlar kutucuğu ve ana ekran etiketlerinin tamamında tutarlı uygulanır.
- `cupMl` doğrulama aralığı (`50..2000` ml) tüm katmanlarda eşitlendi; yedekten geri yüklemede dil senkronizasyonu düzeltildi.

## [0.3.10] - 2026-11-22 · Testi
### Changed
- Uygulama logosu (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) ve ana ekran sol üst logosu (`ic_wordmark.xml`, `ic_wordmark_light.xml`), Konsept A tasarımına birebir uyacak şekilde `a` harfinin `b` altına doğru kıvrılan akışkan kuyruğu, dengeli `b` gövdesi ve ortalanmış su damlasıyla yenilendi.
- Gradle wrapper `8.11.1` → `8.14.3` sürümüne güncellendi.

## [0.3.9] - 2026-11-22 · Testi
### Added
- Ana ekran sağ üstte yeni **Profil ve hedef** ekranı (`ProfileScreen`): ad, kilo, hareket düzeyi, otomatik/elle günlük su hedefi ve konum/hava durumu ayarları artık doğrudan buradan yönetilir (isim girilmişse baş harf rozeti, yoksa minimalist kişi ikonu).
### Changed
- Ana ekran sol üstteki eski serif `Āb` logosu, yeni Konsept A geometrik `ab` ligatürüyle (açık temada derin gece laciverti + elektrik turkuaz damla, karanlık temada elektrik turkuaz gradyan) güncellendi.
- Ayarlar ekranından profil/hedef/konum bölümü çıkarılarak uygulama düzeni, hatırlatmalar, görünüm, veri ve hakkında ayarlarına odaklanan 4 sade gruba indirildi.

## [0.3.8] - 2026-11-22 · Testi
### Changed
- Yeni uygulama logosu (Konsept A): derin gece laciverti (`#0B253A`) üzerinde `b` içinde negatif alan su damlası barındıran geometrik elektrik turkuaz `ab` ligatürü (Android 13+ monokrom temalı ikon dahil).
- Yeni siyah-beyaz 24 dp bildirim ve Hızlı Ayarlar simgesi (İkon 4): dolu su damlası içinde kalın, durum çubuğunda net okunan geometrik `b` negatif alanı.
- Renk paleti **Derin Gece & Elektrik Turkuaz** (Palet 2) olarak güncellendi (`Theme.kt` ve `AbWidget.kt`).
- Açık temada `WaterOrb` hedef aşımı taşma halkası ve 8 adet 4 katmanlı cam su zerreciği (gölge + gradyan + ince kenarlık + beyaz parıltı) yüksek kontrastla görünür hale getirildi.

## [0.3.7] - 2026-11-22 · Testi
### Added
- Android Hızlı Ayarlar kutucuğu (Quick Settings Tile): uygulamayı açmadan bildirim çekmecesinden tek dokunuşla su ekleme ve alt başlıkta günlük ilerleme.
- Özel kap ön ayarları (`CupDialog` içinde 50–2000 ml özel ölçü kaydetme / uzun basarak kaldırma) ve `ml` / `fl oz` birim desteği (*Ayarlar → Görünüm*).
- Opsiyonel tam zamanında alarmlar (`SCHEDULE_EXACT_ALARM`) durum satırı ve tek dokunuşla "Test bildirimi gönder" düğmesi.
### Fixed
- Hatırlatma vakti geldiğinde önceki sessiz durum bildirimi kaldırılıp yeni hatırlatma taze ses/titreşimle gönderilir (Android/Xiaomi'de sessiz güncelleme yutulması giderildi).
- İzin açıksa `setExactAndAllowWhileIdle` kullanılır ve geçmiş zamana alarm kurulması engellenir (`+5 sn` alt sınır).

## [0.3.6] - 2026-11-21 · Testi
### Added
- Geçmiş güne kayıt ekleme (U-04): Geçmiş ekranında "+ Geçmişe ekle" ve gün kartına dokunarak son 7 gün içindeki unutulan su kayıtlarını miktar ve saatle ekleyebilme.
- Uygulama içi dil seçimi: *Ayarlar → Görünüm* altından Sistem / Türkçe / English seçimi (ek bağımlılık olmadan).
- Uygulama içi hatırlatma aç/kapat anahtarı (*Ayarlar → Gün düzeni ve hatırlatmalar*).
- Pil optimizasyonu durum rozeti (*Kısıtsız* / *Kısıtlı*).
### Changed
- Ana ekran sadeleştirildi (Seçenek A): Ortadaki 3 hızlı ekleme kutusu kaldırılıp altta tek bir bölünmüş ana düğme (`+ Su Ekle` | tek dokunuşla bardak/şişe seçici) eklendi; `WaterOrb` büyüyüp ferahladı.
- Ayarlar menüsü 9 karttan 5 sade gruba indirildi (Hava & Konum birleşti, kalkış/yatış için `TimePicker` eklendi, *Veri ve yedekleme* ile *Uygulama ve hakkında* katlanabilir yapıldı, tekrarlı bardak stepperi ve çift sürüm satırı kaldırıldı).
### Fixed
- Başlangıç (Onboarding) özet ekranına tıbbi uyarı notu eklendi, izin ekranına `ON_RESUME` yenilemesi ve konum izni reddi mesaj ayrımı getirildi, bardak ön ayarları `200 / 250 / 330 / 500 ml` olarak hizalandı.

## [0.3.5] - 2026-11-21 · Testi
### Changed
- Ana ekran dikey yerleşimi sıkılaştırıldı: "+ Su Ekle" düğmesi artık kaydırmaya gerek kalmadan tek ekrana tam sığıyor.
- Günlük hedef aşıldığında kabın dışına dalgalı su taşması ve dışa süzülen damlacık efekti eklendi; yüzde gerçek oranı (`%112` gibi) ve `Taşan: +X ml` bilgisini gösterir.
- İvmeölçerle sallanma efekti kaldırıldı; yerine pil dostu sakin çift katmanlı dalga ve su eklenince kısa, zarif bir dolum dalgalanması eklendi.
- Alt düğmeleri kapatan büyük beyaz Snackbar yerine, üstte açılıp 1,8 saniyede kaybolan temaya uyumlu ince "eklendi · Geri al" hapı eklendi.

## [0.3.4] - 2026-11-21 · Testi
### Added
- Ana ekrana tek dokunuşla hızlı bardak/şişe ekleme çipleri (`200 ml`, `330 ml`, `500 ml`, geri al snackbar'ı ile entegre) eklendi.
- Gece yarısı gün değişiminde alarmları ve widget'ı çevrimdışı yeniden kuran `ACTION_DATE_CHANGED` sistem alıcısı eklendi.
- Veri katmanı, gece yarısı geçişi, geri alma (undo) ve çevrimdışı/bildirim akışları için yeni birim testleri (`AbRepositoryTest`, `NotifyAndOfflineTest`) eklendi.
### Changed
- Açık turkuaz ve mavi tonlarında tema kontrastı, `WaterOrb` dalga derinliği/yüzey parıltısı ve tüm etkileşimli öğelerde minimum `48 dp` dokunma alanları ile erişilebilirlik açıklamaları iyileştirildi.
- Kullanılmayan eski `WaterPitcher` kodu temizlendi; `StatsScreen` kartları tema çizgisiyle uyumlu hale getirildi.
### Fixed
- Geri al (`undoLast`) artık yalnızca bugünün son kaydını siler (gece yarısından sonra dünün kaydını yanlışlıkla silmez).
- Uygulamaya arka plandan dönünce tarih/saat anında yenilenir; widget "Özel" düğmesi ve bildirim tıklaması tekil aktivite (`onNewIntent`) ile doğru pencereyi açar.
- Bildirim çanı üzerindeki nokta yalnızca bildirim izni eksikse görünür; izin yeni verildiğinde durum bildirimi anında güncellenir.
- Zaman çizelgesinde tek düğüm varken boşluğa çizilen yatay çizgi, ayarlarda 500 ms dolmadan sekme değiştirince değişiklik kaybolması ve saat biçimlendirme sınır durumları düzeltildi.

## [0.3.3] - 2026-11-13 · Testi
### Fixed
- Ayarlardaki değişiklikler artık kendiliğinden kaydediliyor (yarım saniye sonra, kaydet düğmesi yok). Eskiden sayfanın en altındaki "Kaydet"e basmadan sekme değiştirince anahtarlar (örn. su hareketi) kaybolup "işe yaramıyor" gibi görünüyordu. Geçersiz alan (örn. kilo) kaydedilmez, kırmızı kalır.
- Telefonu baş aşağı çevirince su 60°'de takılıp kalıyordu (eğim üst sınırı vardı, ±180°'de açı da zıplıyordu): artık tam tur dönüyor, su baş aşağıda da yer çekimini izliyor (ekranın üst tarafında toplanıyor), sınırdan en kısa yoldan geçiyor; telefon yüz yukarıyken son açı korunuyor.

## [0.3.2] - 2026-11-13 · Testi
### Changed
- Ana ekran sadeleşti: alttaki Bardak/Kupa/Şişe/Özel kartları kaldırıldı (miktar seçmek için "+ Su Ekle"ye uzun basılır), gösterge büyüdü. Uzun basmayı keşfettirmek için ilk 3 açılışta 5 saniyelik oklu geçici ipucu çıkar, bir kez uzun basınca bir daha çıkmaz.
- Su hareketi: el titremesini süzen filtre, yan ivmeyle yüzeyin gidip gelmesi (yaylı sönüm), eğim üst sınırı 60°; sensör oyun hızında (yalnızca Bugün sekmesi açıkken) dinlenir. Eğim ve yay mantığı birim testli.
- Gösterge büyüdü (su dairesi daha geniş, dalgalar belirgin). Su telefonun ivmeölçeriyle eğime göre yatay kalır ve sallayınca dalgalanır (Ayarlar > Görünüm'den kapatılır; izin gerekmez, yalnızca ekran açıkken dinler).
### Fixed
- "+ Su Ekle" düğmesine uzun basınca açılan bardak menüsünde bir ölçü seçince (ya da özel miktar yazınca) miktar hemen eklenir ve varsayılan bardak olur; eskiden seçtikten sonra düğmeye bir kez daha basmak gerekiyordu.

## [0.3.1] - 2026-11-13 · Testi
### Added
- Yedek: Ayarlar > Yedek ile kayıtlar, günlük hedefler ve ayarlar tek JSON dosyasına yazılır ya da dosyadan geri yüklenir (dosya seçici, izin gerekmez, hiçbir yere gönderilmez). Geri yükleme kayıtları ekler (aynı an+miktar yeniden eklenmez), ayarları yedektekilerle değiştirir.
### Changed
- Kurulum sihirbazı yenilendi (5 adım): karşılama, kilo ve hareket (hazır kilo düğmeleri, 3 hareket kartı), gün düzeni (kalkış/yatış saat seçici + bardak boyutu), izinler (bildirim, konum + bugünün sıcaklığı sonucu, şehir arama, pil notu), sana özel hedef özeti (kırılım ve hatırlatma sıklığı). Adımlar arası geçiş animasyonu, ilerleme noktaları.
- Ayarlar gruplandı: Profil, Günlük hedef, Gün düzeni, Hava ve konum, Görünüm, İzinler ve bildirimler (izin durumu + sistem ayarına kısayol + pil rehberi), Yedek, Güncelleme, Hakkında.
- Gün düzeni: "Kalkış" ve "Yatış" saati girilir, su içme/hatırlatma penceresi otomatik kalkış → yatıştan 2 saat önce olur (örn. 06:30 / 22:00 → 06:30–20:00); altında not gösterilir. Yeni kurulum varsayılanı 06:30 / 22:00 (eskiden 06:00–18:00 su içme). Mevcut kullanıcıların hatırlatma pencerelerinin sonu değişmez, yatış saati ona göre (sonu + 2 saat) gösterilir.
- Hatırlatma aralığı sabit: geride kalınca bildirim sıklaşmaz (eskiden 46 dk'dan 19 dk'ya, akşama doğru birkaç dakikaya inebiliyordu). Aralık yalnızca kilo, hareket, rutin, bardak ya da elle hedef değişince değişir; her hatırlatmada içilecek miktar kalan toplama göre hesaplanır (50 ml adım, 100–500 ml).
- Sürüm sürümleri su temalı adlar taşır: 0.2.x Damla, 0.3.x Testi, 0.4.x Pınar (ayarlarda "Hakkında"da görünür).
- Sürüm derlemesi R8 ile küçültülüyor (APK yaklaşık 8 MB'tan 2 MB'a).
### Fixed
- Uygulama gece yarısını açık geçerse ekran dünü izlemeye devam edip yeni suyu göstermiyordu; gün değişince akışlar yeniden kurulur.
- Hatırlatma alarmı dakikasından biraz önce gelirse bildirim yutulmasın diye 1 dakikalık tolerans.
- Geçmiş ekranı yalnızca kayıtlı günleri ve bugünü listeler (29 boş kart yok); grafikte her çubuğun arkasında o günün hedef zemini var.
- Open-Meteo isteklerine User-Agent eklendi.
### Security
- Uygulama içi güncelleme: indirme adresi yalnızca bu deponun GitHub sürüm adresi olabilir, `.sha256` varsa SHA-256 doğrulanır, indirilen APK'nın imzası kurulu uygulamayla aynı değilse kurulum ekranı açılmaz.

## [0.3.0] - 2026-11-12 · Testi
### Added
- Uygulama içi güncelleyici: Ayarlar > Güncelleme. Yalnızca dokununca GitHub sürümlerine bakar, yeni sürüm notlarını gösterir, APK'yı indirip sistem yükleyicisini açar. "Bilinmeyen kaynaklardan yükleme" izni ayrı ekranda istenir.

## [0.2.0] - 2026-11-12 · Damla
### Added
- Yeni tasarım sistemi (Aqua, Mint, Deep Navy, Pearl; Plus Jakarta Sans): dolu dairesel su göstergesi (çift katmanlı dalga), zaman çizelgesi kartı (son düğüm sıradaki hatırlatma), "+ Su Ekle" düğmesi ve Bardak/Kupa/Şişe kartları, 4 sekme (Bugün, Grafikler, Geçmiş, Ayarlar), yeni Geçmiş ekranı.
- Siyah-beyaz (OLED) koyu tema; Ayarlar'dan Sistem/Açık/Koyu seçilir.
- Büyük "Āb" logosu (üst çubuk ve karşılama), makronlu yeni uygulama ve bildirim ikonu.
- Kurulumda konum bulma ve hava: bulunan yer, bugünün sıcaklığı ve hedefe eklenen su gösterilir; konum yoksa şehir aranır.
- Durum bildirimi uygulama açılınca ve kurulum sonrası hemen görünür (sessiz, yerinde güncellenir).
- İsteğe bağlı isim (selamlama), seri bilgisi.
### Fixed
- Gösterge animasyonları sistem animasyon ölçeği kapalıyken de çalışır.

### Added (0.2.0 öncesi)
- Tempo bilgisi: "X ml geridesin / ilerdesin" ve sıradaki hatırlatma saatinde olman gereken toplam; bardak yerine sürahi (kapasite = kişinin günlük hedefi, ölçek çizgileri, "şu an olman gereken" kesik çizgisi). Bildirim başlığı da aynı tempo bilgisini söyler ("450 ml geridesin").
- Günlük hedef hesabı (25 ml/kg + hareket + sıcaklık) ve dakikaya hesaplanan hatırlatma planı, birim testleriyle.
- Veri katmanı: Room (içme kayıtları), DataStore (ayarlar) ve ortak AbRepository.
- Onboarding (kilo, hareket, rutin saatleri, bildirim izni) ve ana ekran (plan kartı, ilerleme çubuğu, hızlı ekleme, özel miktar, geri al).
- Hatırlatma alarmı ve bildirim: bardak, 500 ml ve satır içi özel miktar düğmeleri; yeniden başlatma ve saat değişiminde alarm yeniden kurulur.
- Logo ve ikon paketi (uygulama, temalı ve bildirim ikonu); onboarding'de bildirim izni ayrı adımda istenir.
- Ana ekran widget'ı (Glance): ilerleme, +bardak/+500/+1000 ve özel miktar için uygulamayı açan düğme.
- Mavi tema (ikon paletinden), "Bugünün kayıtları" listesi: kaynak (uygulama/bildirim/widget), düzenleme, silme ve silmeyi geri alma.
- Hava: günde bir kez (sabah rutin başında ve ilk açılışta) Open-Meteo'dan bugünün en yüksek sıcaklığı; şehir arama veya isteğe bağlı yaklaşık konum; hedef yükselirse bildirim. Onboarding'de ayrı konum izni adımı.
- Dolan bardak görseli (dalgalı su, yaylı animasyon), hedef/içilen/kalan kartları ve simgeli bardak seçme penceresi.
- Alt gezinme (Ana sayfa, İstatistik, Ayarlar) ve istatistik ekranı: 7/30 gün çubuk grafiği, ortalama, hedefe ulaşılan gün, en iyi gün. Room şeması v3 (günlük hedef anlık görüntüsü).
- Ayarlar ekranı: kilo, hareket, rutin saatleri, bardak boyutu, hareket/hava eklerini kapatma, elle hedef ve 5 L uyarısı.

## [0.1.0]
### Added
- Boş Compose iskeleti, marka paleti ve ikon, tr/en metinler.
