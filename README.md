<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/design/icon/svg/ab-logo-white.svg">
    <img src="docs/design/icon/svg/ab-logo.svg" alt="ab logosu" height="96">
  </picture>
</p>

<h1 align="center">ab</h1>

<p align="center">Günün saat aralığı ve su hedefinden ne sıklıkla, ne kadar içmen gerektiğini hesaplayan, reklamsız ve takipsiz Android su takibi uygulaması.</p>

<p align="center">
  <a href="https://github.com/lyldz/ab/releases/latest"><img src="https://img.shields.io/github/v/release/lyldz/ab?label=s%C3%BCr%C3%BCm" alt="Son sürüm"></a>
  <a href="https://github.com/lyldz/ab/actions/workflows/ci.yml"><img src="https://github.com/lyldz/ab/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI durumu"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white" alt="Android 8.0 ve üzeri">
  <img src="https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.3.21">
  <a href="LICENSE"><img src="https://img.shields.io/badge/lisans-GPL--3.0--or--later-blue" alt="Lisans: GPL-3.0-or-later"></a>
</p>

## Genel bakış

**ab** Farsça "su" demek. Sabit saatli, bunaltıcı bildirimler yerine günün belirlediğin saat aralığını ve günlük su hedefini kullanarak bir hatırlatma planı çıkarır. Hatırlatma aralığı gün boyunca sabittir; geride kalınca bildirimler sıklaşmaz, önerilen miktar kalan suya göre ayarlanır. Hedef dolunca o gün hatırlatma gelmez.

Hesap açmadan, reklamsız ve izlenmeden su içme alışkanlığını takip etmek isteyenler içindir. Arayüz Türkçe ve İngilizcedir.

<!-- Ekran görüntüsü buraya eklenecek -->

## Özellikler

### Hatırlatma
- Kalkış ve yatış saatine göre çalışan plan; varsayılan olarak yatıştan 2 saat önce biter
- İstenirse otomatik hesap yerine sabit aralık (15–240 dk)
- Bildirimde iki hızlı ekleme düğmesi ve satır içi "Özel" miktar girişi
- Tempo bilgisi: geride, ileride ya da tam tempoda
- İsteğe bağlı tam zamanında alarm, test bildirimi ve pil kısıtlaması rehberi
- Yeniden başlatma, saat ve saat dilimi değişiminden sonra alarmların yeniden kurulması

### Kayıt
- Uygulamadan, bildirimden, ana ekran widget'ından ve Hızlı Ayarlar kutucuğundan su ekleme
- Özel bardak/şişe ön ayarları (50–2000 ml, en fazla 8)
- Geri alma, kayıt düzenleme ve silme
- Son 7 gün içindeki unutulan kayıtları sonradan ekleme
- Günlük güvenlik üst sınırı: o günün hedefinin 2 katı, en fazla 8000 ml; sınırı aşacak ekleme reddedilir

### Hedef
- Kilo, hareket seviyesi ve günün en yüksek sıcaklığına göre otomatik hedef
- Hareket ve sıcaklık ekleri kapatılabilir; hedef elle de belirlenebilir (500–8000 ml)

> [!NOTE]
> Hedef bir tahmindir, tıbbi tavsiye değildir.

### İstatistik ve görünüm
- 7 ve 30 günlük grafikler, ortalama, hedefe ulaşılan günler, en iyi gün ve seri
- Su geçmişi
- Dolan su küresi; dalga, çalkantı ve taşma efektleri ayrı ayrı kapatılabilir
- Sistem, açık ve koyu tema; `ml` ya da `fl oz`; uygulama içi dil seçimi

### Veri ve güncelleme
- Kayıt ve ayarları tek JSON dosyasına yedekleme ve 20 MB'a kadar JSON dosyalarını geri yükleme
- Uygulama içinden, elle başlatılan güncelleme denetimi (SHA-256 ve APK imzası doğrulamalı)

## Gizlilik

Reklam, analytics, hesap ve Google Play Services yok. Uygulama yalnızca şu durumlarda internete çıkar:

| Ne zaman | Nereye | Ne gönderilir |
|---|---|---|
| Günün sıcaklığı alınırken (normalde günde bir kez) | [Open-Meteo](https://open-meteo.com/) | Yaklaşık (~11 km'ye yuvarlanmış) koordinat |
| Şehir ararken | Open-Meteo | Yazdığın şehir adı ve dil kodu |
| "Güncellemeyi denetle" ya da "İndir ve kur"a dokununca | Bu deponun GitHub sürümleri | Kişisel veri gönderilmez |

Konum izni isteğe bağlıdır ve şehri elle de seçebilirsin. Android'in otomatik bulut yedeği kapalıdır ve uygulama verileri cihazlar arası otomatik aktarım kurallarından çıkarılmıştır. Telefon değiştirirken uygulama içinden JSON yedeği alabilirsin. Dosyada kayıtların, kilon ve yaklaşık konumun bulunur.

### İzinler

| İzin | Amaç |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Sıcaklık, şehir arama, güncelleme denetimi |
| `ACCESS_COARSE_LOCATION` | Yaklaşık konum (isteğe bağlı) |
| `POST_NOTIFICATIONS` | Hatırlatma bildirimleri |
| `SCHEDULE_EXACT_ALARM` | Tam zamanında hatırlatma (isteğe bağlı) |
| `RECEIVE_BOOT_COMPLETED` | Yeniden başlatmadan sonra alarmları kurma |
| `REQUEST_INSTALL_PACKAGES` | İndirilen güncellemeyi kurma |

## Teknoloji yığını ve mimari

| Alan | Kullanılan |
|---|---|
| Dil ve arayüz | Kotlin 2.3.21, Jetpack Compose (BOM 2026.12.00), Material 3 |
| Veri | Room 2.8.5 (KSP), DataStore Preferences 1.1.1 |
| Widget | Jetpack Glance 1.1.0 |
| Arka plan | `AlarmManager`, `BroadcastReceiver`, `TileService` |
| Test | JUnit 4, Robolectric 4.18.1, Compose UI test |
| Derleme ve CI | Gradle 9.9.4, Android Gradle Plugin 9.5.3, GitHub Actions |

Tek `app` modülü vardır. Bağımlılıklar `AbApp` üzerinden elle kurulur; su ekleme yolları aynı depo katmanında birleşir.

```mermaid
flowchart TD
    UI["Compose arayüzü"] --> APP["AbApp"]
    NOTIF["Bildirim düğmeleri"] --> APP
    WIDGET["Glance widget"] --> APP
    TILE["Hızlı Ayarlar kutucuğu"] --> APP
    APP --> REPO["AbRepository"]
    REPO --> ROOM[("Room: kayıtlar ve günlük hedefler")]
    REPO --> STORE[("DataStore: ayarlar")]
    APP --> REM["Reminders"]
    REM --> ALARM["AlarmManager"]
    REM --> CORE["core: hedef, plan ve tempo hesabı"]
    REM --> METEO["Open-Meteo"]
    UI -. "elle denetim" .-> UPD["Updater: GitHub Releases"]
```

```text
.
├── app/
│   └── src/
│       ├── main/java/com/lyldz/ab/
│       │   ├── core/      # Saf hesaplama mantığı
│       │   ├── data/      # Room, DataStore, yedek, hava, güncelleyici
│       │   ├── notify/    # Alarm ve bildirimler
│       │   ├── tile/      # Hızlı Ayarlar kutucuğu
│       │   ├── ui/        # Compose ekranları ve tema
│       │   └── widget/    # Ana ekran widget'ı
│       ├── main/res/      # values (en), values-tr (tr)
│       └── test/          # Birim ve duman testleri
├── docs/                  # Tasarım, kararlar, denetim raporu
├── fastlane/metadata/     # Mağaza metinleri ve sürüm notları
├── gradle/                # Sürüm kataloğu ve wrapper
└── .github/workflows/     # CI ve release
```

## Kurulum

### Hazır APK

[Son sürüm sayfasından](https://github.com/lyldz/ab/releases/latest) `app-release.apk` dosyasını indirip kur. Android 8.0 veya üzeri gerekir. İndirmeyi doğrulamak için aynı sayfadaki `app-release.apk.sha256` dosyasını kullanabilirsin:

```bash
sha256sum -c app-release.apk.sha256
```

### PR'dan APK indirme

Aynı depodaki açık PR için oluşturulan debug APK'yı PR yorumundaki Release bağlantısından veya GitHub'daki **Releases** sayfasındaki ilgili ön sürümden indirebilirsin. Dosya adı `<repo>-pr<numara>-debug.apk` biçimindedir. Fork PR'larında yazma izni olmadığından Release yayımlanmaz. PR kapatılınca ön sürüm ve etiketi silinir.

### Kaynaktan derleme

**Önkoşullar**
- JDK 17
- Android SDK, derleme platformu 37.1
- Depodaki Gradle wrapper (9.9.4)

```bash
git clone https://github.com/lyldz/ab.git
cd ab
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

APK `app/build/outputs/apk/debug/app-debug.apk` yolunda oluşur. Az RAM'li bir makinede aynı anda tek Gradle çalıştır:

```bash
./gradlew :app:assembleDebug --no-daemon -Dorg.gradle.jvmargs=-Xmx1g
```

### Test ve lint

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Ağır Robolectric duman testleri (`*SmokeTest`) yalnızca CI'da ya da `AB_SMOKE=1` ile çalışır:

```bash
AB_SMOKE=1 ./gradlew testDebugUnitTest
```

### Ortam değişkenleri

Uygulamanın `.env` dosyasına veya API anahtarına ihtiyacı yoktur. Aşağıdakiler yalnızca derleme içindir.

| Değişken | Zorunlu mu? | Açıklama | Örnek Değer |
|---|---|---|---|
| `ANDROID_HOME` | Derleme için SDK yolu gerekir | Android SDK dizini | `/path/to/android-sdk` |
| `AB_SMOKE` | Hayır | Tanımlıysa duman testleri yerelde de çalışır | `1` |
| `KEYSTORE_FILE` | Yalnızca imzalı release için | Keystore dosyasının yolu | `/path/to/release.jks` |
| `KEYSTORE_PASSWORD` | Yalnızca imzalı release için | Keystore parolası | `your-keystore-password` |
| `KEY_ALIAS` | Yalnızca imzalı release için | Anahtar takma adı | `your-key-alias` |
| `KEY_PASSWORD` | Yalnızca imzalı release için | Anahtar parolası | `your-key-password` |

`KEYSTORE_FILE` tanımlı değilse release derlemesi imzasız üretilir. `v*` etiketi gönderildiğinde [release iş akışı](.github/workflows/release.yml) imzalı APK ve SHA-256 dosyasıyla GitHub sürümü oluşturur; bunun için depoda `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` ve `KEY_PASSWORD` secret'ları tanımlı olmalıdır. Keystore dosyaları depoya eklenmez.

## Kullanım ve yapılandırma

1. İlk açılışta kurulum adımlarını izle: kilo ve hareket seviyesi, kalkış/yatış saati ve bardak, izinler, özet.
2. Alt menüdeki sekmeler: **Bugün**, **Grafikler**, **Geçmiş**, **Ayarlar**. Profil ve hedef ekranı ana ekranın sağ üstündedir.
3. İstersen ana ekrana ab widget'ını, Hızlı Ayarlar paneline "Su ekle" kutucuğunu ekle.

Ayarlar beş grupta toplanır: hedef ve gün düzeni, bildirimler, bardak ve kısayollar, görünüm ve su efektleri, veri ve uygulama. Değişiklikler otomatik kaydedilir; "Varsayılanlara sıfırla" su geçmişini silmez.

### Hedef hesabı

```text
hedef = max(1500 ml, 25 ml × kilo) + hareket eki + sıcaklık eki
```

| Hareket | Ek |
|---|---|
| Hareketsiz | 0 ml |
| Orta | +250 ml |
| Çok aktif | +500 ml |

| Günün en yüksek sıcaklığı | Ek |
|---|---|
| 20 °C ve altı | 0 ml |
| 21–25 °C | +250 ml |
| 26–30 °C | +500 ml |
| 31–35 °C | +750 ml |
| 35 °C üstü | +1000 ml |

Katsayı (25 ml/kg) ve alt sınır (1500 ml) gelişmiş ayarlardan değiştirilebilir.

## Yol haritası

[PROJE_REHBERI.md](PROJE_REHBERI.md) dosyasında belgelenen açık işler ve fikirler; tarih taahhüdü değildir.

- [ ] Gerçek cihazlarda alarm zamanlaması ve veritabanı geçişi doğrulaması
- [ ] Erişilebilirlik denetimi (TalkBack, büyük yazı tipi)
- [ ] Room şema dışa aktarımı, migrasyon testleri, CI'a `ktlint`/`detekt`
- [ ] Yeni `targetSdk` ve AGP 9 geçişi, Play Store / F-Droid hazırlığı
- [ ] 0.4 "Pınar" serisi: içecek türleri, Ramazan/oruç modu veya antrenman günü hedefi
- [ ] Yok sayılan hatırlatmalarda sıklığı azaltma
- [ ] Health Connect ve Wear OS

## Katkı ve belgeler

Katkı kuralları için [CONTRIBUTING.md](CONTRIBUTING.md) dosyasına bak.

- [Tasarım belgesi](docs/SPEC.md)
- [Kararlar](docs/DECISIONS.md)
- [Değişiklik günlüğü](CHANGELOG.md)

## Lisans

GPL-3.0-or-later. Bkz. [LICENSE](LICENSE).
