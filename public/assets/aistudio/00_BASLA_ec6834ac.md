# English Scene Studio — Android ürün ve geliştirme paketi

**Sürüm:** 1.0 · 10 Aralık 2026  
**Hedef:** sıfırdan native Android; Türkçe konuşan İngilizce öğrencisi; kısa gerçek konuşma sahneleri ve ölçülebilir öğrenme.  
**Çalışma adı:** English Scene Studio (geçici; marka uygunluğu yayın öncesi kontrol edilir).

## İlk yapılacak işlem

1. Google AI Studio → Build → **Build an Android app** seç. Yeni proje aç; mevcut React projesini dönüştürme.
2. `01_AI_STUDIO_BASLATMA.md` içindeki başlangıç istemini kullan. Bu klasördeki bütün MD dosyalarını AI Studio'ya ekle; Android modunda ekleme desteklenmiyorsa metinlerini sırayla ver veya yeni Android reposunun `docs/` klasörüne koyup ajana okut. Kullanıcının medya/altyazı dosyası sağlaması gerekmez.
3. AI Studio'nun emülatöründe ilk dikey dilimi çalıştır. Gerçek çıktı ve log olmadan sonraki aşamaya geçme.
4. Ayrı Android GitHub reposu oluşturulacaksa önerilen ad `english-scene-android`; mevcut `smitelagwar/english` ve `smitelagwar/ikinci-beyin` kaynakları salt okunur. Yeni depo oluşturma/yayınlama veya hesap bağlama kullanıcı onayına tabidir. Android repo henüz oluşturulmadı.
5. `07_ASAMALAR_VE_TESTLER.md` dosyasındaki sırayı izle. Her aşama için yalnız ilgili istemi kullan. Daha sonra masaüstü ajanı aynı belgeler ve commit geçmişiyle devam edebilir.

## Kesin kararlar

- Kotlin + Jetpack Compose + Material 3 temel bileşenleri, özel sade tasarım; Android Media3/ExoPlayer. WebView yalnızca resmi YouTube oynatıcı adaptöründe kullanılabilir. React/TypeScript uygulaması paketlenmez.
- İki ayrı medya türü: **ONLINE_YOUTUBE** (resmî embed, video kimliği + zaman aralığı, çevrimdışı medya yok), **LICENSED_MEDIA** (doğrudan izinli dosya, native oynatıcı, çevrimdışı paket, kesinlik sınırları içinde hassas tekrar). İkisi aynı arayüz ve öğrenme motoruna bağlanır, aynı yeteneklere sahipmiş gibi davranmaz.
- 3–5–10 saniye telif muafiyeti değildir. AI video keşfi, lisans doğrulaması, izinli kaynaktan içerik hazırlama ve altyazı oluşturma işlemlerini üstlenir. Herhangi bir YouTube videosunun indirilmesi, altyazısının çekilmesi veya yeniden yayımlanması garanti edilemez. Eğitim amaçlı olmak tek başına yeterli değil. Standart YouTube videosu sadece izinli embed olarak gösterilebilir; ayrıca replik metni/çeviri kullanım hakkı yoksa bu video eğitim kataloğunda zaman kodlu bağlantıdan öteye geçmez.
- İlk kullanımdan itibaren çalışabilen özgün veya izinli, gerçekten seslendirilmiş küçük örnek paket; kullanıcıdan dosya istenmez. İçerik bulunamazsa sahte film üretme; ajan kendi özgün diyalog metnini ve telifi uygun gerçek ses/görüntüyü hazırlar veya blokajı bildirir.
- Temel öğrenme ve indirilmiş izinli paketler çevrimdışı, kotasız. YouTube internet gerektirir; bulut AI yalnız içerik hazırlama aşamasında tercih edilebilir; uygulama içinde zorunlu Gemini API, abonelik, giriş, Firebase veya reklam SDK'sı yok.
- AI Studio'nun gerçek cihaz performansı, uzun medya işleme, FFmpeg/Python veya GPU erişimi sınırlı olabilir. Kullanıcıya dosya üretme işi yüklemek yerine ajan otomasyonu ayrı GitHub Actions/masaüstü worker aşamasına erteler; başarılmamış işi tamamlanmış saymaz.
- Rakiplerden özellik kapsamı ve kullanım kalitesi hedeflenir; ölçmeden hepsinden hızlı, stabil veya kapsamlı olduğu ilan edilmez.

## Belge haritası

| Dosya | Sorumluluk |
|---|---|
| 01_AI_STUDIO_BASLATMA.md | İlk prompt, ajan kuralları ve devir protokolü |
| 02_URUN_UX_VE_RAKIPLER.md | Öğrenme deneyimi, ekranlar, rekabet ve özellik matrisi |
| 03_MEDYA_TELIF_ICERIK_HATTI.md | YouTube ve lisanslı video keşfi, klip üretimi, yayın yönetimi |
| 04_ALTYAZI_SENKRON_CEVIRI.md | Altyazı, ASR, çeviri, hizalama, kalite denetimi |
| 05_ANDROID_MIMARI_VE_VERI.md | Kotlin mimarisi, depolama, oynatıcılar, performans ve güvenlik |
| 06_ENGLISH_REPO_VE_OGRENME.md | 9.452 kayıt, import sözleşmesi, FSRS, öğrenme modelleri |
| 07_ASAMALAR_VE_TESTLER.md | Aşama istemleri, kabul kriterleri, regresyon, yayın |
| 08_KAYNAKLAR_VE_KARARLAR.md | Doğrulanmış kaynaklar, alternatifler, risk ve karar günlüğü |

## Başarı tanımı

İlk gerçek cihazda kullanıcı uygulamayı açar, bir klip seçer, altyazısız dinler, EN/TR metni açar, bir kelimeyi inceler, dikte yapar ve tekrar kuyruğuna ekler. Uçak modunda indirilen izinli klip aynı şekilde çalışır. YouTube bağlantısı yoksa uygulama çökmez ve çevrimdışı klip önerir. Tüm durumlar uygulama yeniden başlatıldığında korunur. Gelişmiş özellikler aşama aşama doğrulanır.

**Bu paket plan ve ajan talimatıdır; APK, medya arşivi, altyazı veya test sonucu üretilmiş değildir.**
