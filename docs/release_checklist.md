# SceneLine — Yayın Öncesi Hazırlık ve Google Play Kontrol Listesi (`release_checklist.md`)

**Uygulama:** SceneLine (`applicationId = com.aistudio.sceneline.kxmrqv`, `namespace = com.example`)  
**Hazırlanma Tarihi:** 2026-12-11 (Aşama A7)  
**Önemli Kural:** Bu belge yalnızca yayın hazırlığını ve doğrulama kapılarını belgeler. **Google Play Console'a yükleme veya harici yayın işlemi kullanıcı açık onayı olmadan kesinlikle yapılmaz.**

---

## 1. Paket, İmzalama, R8 ve Baseline Profile Hazırlığı

| Kontrol Kalemi | Durum | Kanıt / Gereken Eylem |
|---|---|---|
| Benzersiz `applicationId` (`com.aistudio.sceneline.kxmrqv`) ve sabit `namespace` (`com.example`) | **Tamamlandı** | `app/build.gradle.kts` |
| `signingConfigs` (`release` env tabanlı, `debugConfig` korunmuş) | **Tamamlandı** | `app/build.gradle.kts`; `debug.keystore` dokunulmadı |
| Release R8 küçültme (`isMinifyEnabled = true`, `isShrinkResources = true`) | **Doğrulandı** | `./gradlew :app:minifyReleaseWithR8` yeşil (`app/proguard-rules.pro` ile `@JavascriptInterface`, `kotlinx.serialization`, Room ve stack trace satır numaraları korunur; `Log.v`/`Log.d` temizlenir) |
| Başlangıç ART Baseline Profile (`app/src/main/baseline-prof.txt`) | **Derlendi** | `./gradlew :app:compileReleaseArtProfile` yeşil; `ReportDrawnWhen` `MainActivity` içinde TTFD sinyali verir |
| Fiziksel cihazda Macrobenchmark `BaselineProfileRule` yenilemesi | **Cihaz Gerekli** | Aşağıdaki §6'daki fiziksel cihaz adımlarıyla `baseline-prof.txt` gerçek Android 13+ cihazda yeniden üretilmelidir |
| İmzalı Play AAB (`./gradlew :app:bundleRelease`) | **Kullanıcı Anahtarı Gerekli** | `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` ortam değişkenleriyle üretilmeli; upload key depoya asla eklenmez |
| Mapping dosyası (`mapping.txt`) saklama | **Hazır** | R8 `mapping.txt` Play Console'a crash sembolleri için yüklenmelidir |

---

## 2. Google Play Politika, İzin ve Gizlilik Denetimi

| Kontrol Kalemi | Durum | Doğrulama |
|---|---|---|
| Uygulama adı (`SceneLine`, 9 karakter, ≤ 30, emoji/ALL CAPS/pazarlama kelimesi yok) | **Doğrulandı** | `ReleaseReadinessRobolectricTest` |
| En az yetki ilkesi (`INTERNET`, `ACCESS_NETWORK_STATE`, çalışma zamanı `RECORD_AUDIO`; sıfır `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_*`, `LOCATION`, `CAMERA`, `QUERY_ALL_PACKAGES`) | **Doğrulandı** | `ReleaseReadinessRobolectricTest` (merged manifest taraması) |
| Cleartext HTTP kapalı (`usesCleartextTraffic="false"` + `network_security_config.xml`) | **Doğrulandı** | `ReleaseReadinessRobolectricTest` |
| Dinamik Kod Yükleme (DCL) yasağı (`.so`/`.dex`/`.jar`/`.apk` indirme engeli) | **Doğrulandı** | `AsrModelManager` + `ShadowingIntegrationRobolectricTest` |
| Android Auto Backup / Device Transfer gizlilik dışlamaları | **Tamamlandı** | `backup_rules.xml` ve `data_extraction_rules.xml` dosyalarında `shadowing_recordings/`, `content_packs/`, `asr_models/` ve salt okunur `sceneline_lexicon.v1.db` hariç tutulmuştur |
| Yerel İlerleme Dışa Aktarma (Android SAF `CreateDocument`, sıfır depolama izni) | **Doğrulandı** | `ProgressExportService` yalnızca kullanıcı ilerlemesi ve sözlük ID'lerini JSON'a yazar; medya, altyazı metni ve ses kaydı içermez |
| Gömülü varlıklarda gizli anahtar/token taraması (`AIza`, `sk-`, `ghp_`, `BEGIN PRIVATE KEY`) | **Doğrulandı** | `ReleaseReadinessRobolectricTest` (0 bulgu) |
| Play Console Data Safety formu | **Yayın Öncesi Manuel** | Formda: hesap/oturum yok, reklam yok, zorunlu bulut/analitik telemetrisi yok; mikrofon yalnızca kullanıcı isteğiyle yerel gölgeleme için kullanılır ve cihaz dışına gönderilmez; isteğe bağlı çevrimiçi YouTube IFrame akışında üçüncü taraf YouTube/Google bağlantısı açılır |
| Gizlilik Politikası URL'si | **Yayın Öncesi Manuel** | Play Store kaydı öncesi herkese açık HTTPS gizlilik politikası sayfası yayımlanıp Play Console'a girilmelidir |

---

## 3. İçerik Hakları, Telif ve YouTube API Uyumu

| Kontrol Kalemi | Durum | Kanıt |
|---|---|---|
| Gömülü 12 pilot klip hak ve SHA-256 defteri (`sceneline_open_pilot_v1`) | **Doğrulandı** | `app/src/main/assets/seed/pack_manifest.v1.json` + `docs/content_qa_report.v1.json` (`8` *Sprite Fright* CC BY 4.0 Blender Studio + `4` *Tears of Steel* CC BY 3.0 Blender Foundation) |
| Birinci taraf sözlük izni (`smitelagwar/english`, `9.452` kayıt, `32.768` örnek) | **Kayıtlı** | `AGENTS.md` §2 + `app/src/main/assets/lexicon/lexicon_manifest.v1.json` |
| Uygulama içi Haklar, Gizlilik ve Açık Kaynak bildirimleri ekranı | **Tamamlandı** | `SettingsSheet` → `AttributionsAndPrivacyDialog` (CC BY 4.0, CC BY 3.0, `smitelagwar/english`, YouTube IFrame bildirimi, AndroidX/Media3/Room/Compose/FSRS açık kaynak atıfları) |
| YouTube `ONLINE_YOUTUBE` resmî IFrame uyumu | **Kod Doğrulandı / Canlı Cihaz Bekler** | `controls=1` zorunlu, reklam/kontrol gizleme yok, ses/video indirme yok, izinsiz altyazı çekme yok, arka planda duraklatma aktif, Error 153 `origin`/`widget_referrer` kurulu |
| Marka adı ticari uygunluk kontrolü (`SceneLine`) | **Yayın Öncesi Manuel** | Ticari mağaza yayını öncesi hedef pazarlarda marka/isim çakışma kontrolü yapılmalıdır |

---

## 4. Güvenlik ve Dayanıklılık Kontrol Listesi

- [x] `SceneDatabase` şema göçleri (`v1 → v2 → v3`) versiyonlu ve testli (`app/schemas/`); `fallbackToDestructiveMigration` yok.
- [x] `PackIntegrityValidator`: Zip-Slip path traversal, zip-bomb oranı/boyutu, eksik/bozuk SHA-256 ve atomik yükleme koruması testli.
- [x] `YouTubeScenePlayer`: Dar primitif JS köprüsü, `allowFileAccess=false`, `LOAD_NO_CACHE`, HTTPS-only gezinti engeli testli.
- [x] `ShadowingRecordingStore`: Uygulama-özel `filesDir/shadowing_recordings/` sandbox'ı, tek dokunuşla/tümünü silme, 24 saat / 12 dosya otomatik temizliği testli.
- [x] `FsrsScheduler`: Saat geri sarma / DST sapması ve ipucu tavanı (`HARD`) koruması testli.
- [x] `50.000` replik zaman çizelgesi stres testi (`p95 = 0.0045 ms`) ve `20` dakikalık simüle FSRS oturumu (240 tekrar) testli.

---

## 5. Mağaza Görselleri ve Varlıklar

- [x] Özgün vektör logo master (`brand/logo-mark.svg`, `brand/logo-monochrome.svg`, `brand/wordmark.svg`) ve 512×512 mağaza ikonu (`brand/store-icon-512.png`).
- [x] Adaptive Icon (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`) ve Android 12+ Splash (`avd_splash_brand.xml`).
- [ ] **Yayın Öncesi Manuel:** Canlı Android telefon ve tablet emülatöründen koyu/açık tema Play Store ekran görüntüleri ve 1024×500 özellik grafiği (feature graphic) hazırlanmalıdır.

---

## 6. Fiziksel Cihazda Yayın Öncesi Doğrulama Kapıları (Bu Ortamda Çalıştırılamayanlar)

AI Studio ajan yürütme konteynerinde `adb`, canlı Android emülatör, mikrofon ve fiziksel ARM64 cihaz bulunmadığından yayın öncesi aşağıdaki ölçümler gerçek cihazda tamamlanmalıdır:

1. **Macrobenchmark & Baseline Profile (`Android 13+` orta/alt segment cihaz):**
   - Soğuk açılış TTFD/TTID ölçümü (`CompilationMode.None()` vs `CompilationMode.Partial(BaselineProfileMode.Require)`).
   - `BaselineProfileRule` ile gerçek cihaz ART profilinin yeniden üretilip `app/src/main/baseline-prof.txt` içine aktarılması.
   - `JankStats` ile `Today`, `Discover`, `Player` (interaktif altyazı kaydırma + kelime paneli) ve `Progress` ekranlarında 60/90/120 Hz kare süresi (jank `%`) doğrulaması.
2. **20–30 Dakikalık Canlı Oynatma, Gölgeleme ve Bellek/Pil/Termal Stres Testi:**
   - Android Profiler ile sürekli oynatma, 100+ hızlı replik sıçraması, A–B döngüsü ve gölgeleme kayıt/silme sırasında PSS bellek grafiğinde sınırsız artış (leak) olmadığının doğrulanması.
   - Uçak modunda tam çevrimdışı oturum (`Today` → `Player` → kelime dokunuşu → 5 aşamalı ders → `Gölgeleme` → `FSRS Tekrar` → `SAF JSON Dışa Aktarma`).
3. **Erişilebilirlik ve Çoklu Ekran Canlı Denetimi:**
   - TalkBack açıkken tüm ana akışlarda odak sırası, 48dp hedefler ve içerik açıklamaları.
   - Sistem yazı tipi `%200` ölçeğinde, koyu/açık temada, portre/yatay telefon ve tablet (≥ 840dp) düzenlerinde metin kırpılması veya taşma olmaması.
   - Sistem `Animator duration scale = 0` ve uygulama içi "Azaltılmış hareket" ile geçiş doğrulaması.
4. **Canlı YouTube IFrame & Donanım Ses/Video Kontrolü:**
   - Gerçek internetle 3+ YouTube referans sahnesinin Error 153 olmadan oynatılması ve ağ yakalamada medya indirmesi olmadığının doğrulanması.
   - Gerçek mikrofonla `AudioRecord`, dış çağrı sırasında `AudioFocus` kesintisi ve kulaklık çıkarma (`ACTION_AUDIO_BECOMING_NOISY`) testi.
