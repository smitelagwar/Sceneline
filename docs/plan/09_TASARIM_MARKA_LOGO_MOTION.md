# 09 — Marka, uygulama ikonu, ileri düzey UI/UX ve motion engineering

**Proje:** English Scene Studio (çalışma adı) · Native Android / Kotlin / Jetpack Compose
**Sürüm:** 1.0 · 2026-12-10 · **Statü:** bağlayıcı tasarım eki; uygulanmış tasarım veya ölçülmüş performans raporu değildir.

Bu belge 02, 05 ve 07 numaralı belgeleri tamamlar. Onların öğrenme akışını, medya haklarını, çevrimdışı mimarisini, performans hedeflerini ve aşama sınırlarını değiştirmez. Çelişkide güvenlik, erişilebilirlik, medya platformu kuralları ve mevcut kabul kapıları korunur. A0'da marka ve tasarım temeli; A1'de gerçek medya dikey diliminde uygulanması; A2–A7'de yalnız ilgili ekranların genişletilmesi. A7'ye kadar kalite denetimi ertelenmez.

## 1. Tasarımın amacı ve karar öncelikleri

Amaç güzel bir AI demosu değil, kullanıcıyı konuşulan İngilizceye odaklayan, özgün karakteri olan, her gün rahat kullanılabilecek Android ürünüdür. Kalite sırası: **işlev ve doğruluk → erişilebilirlik → bilgi hiyerarşisi → hız ve kararlılık → estetik/motion.** Görsel gösteriş hiçbirini feda edemez.

Ürünün kimliği: sinematik ama karanlığa mahkûm olmayan; editoryal, ölçülü, araç gibi kesin; öğretici ama çocuk oyunu gibi olmayan. Film görüntüsü ve aktif İngilizce replik ana görsel odak. Türkçe, açıklama ve ikincil kontroller bu odağı destekler. Rakip ürünlerin kimliğini veya iOS görünümünü taklit etme. Android sistem davranışları, edge-to-edge, back ve klavye öncelikli.

Ajan yalnızca işlevi görünür olan UI oluşturur. Boş gösterişli dashboard, anlamsız grafik, sahte poster, sahte ses dalgası, çalışmayan ayar, rastgele rozet veya reklam amaçlı sahte sayaç kabul edilmez.

## 2. Tasarım araştırması: önce örnekleri incele, sonra uygula

### Kullanıcının zorunlu referansları

| Referans | Ne öğrenilecek | Sınır |
|---|---|---|
| [Best Designs on X](https://bestdesignsonx.com/) | Güncel logo, marka, tipografi, app icon, launch video ve motion örnekleri; farklı tasarımcıların kompozisyon ilkeleri | Galeri istemci tarafında yüklenebilir. 10 Aralık kontrolünde başlık, kategoriler ve açıklama erişildi; tekil tasarım kartları yüklenmedi. Ajan kendi ortamında yeniden denesin, görmediğini incelenmiş saymasın. |
| [Recent — App Icon Morphing](https://recent.design/i/l9xqu78-animated-app-icon-morphing) | Vadim Carazan'a atfedilen geometrik ikonun kavisli parçalardan nokta/geometrik ara durumlara ve tekrar bütüne dönüşme ilkesi: form tutarlılığı, ritim, ortak geometri | Sayfanın açıklaması doğrulandı; animasyonun kare kare görsel analizi bu belge hazırlanırken yapılmadı. Dört kavisli kanca ve mavi kareyi taklit etme; hareket dilinden özgün bir çıkarım yap. |
| [Recent](https://recent.design/) | App Icons, App Screenshots, Motion, Launch Videos; iyi marka sistemleri | İlham kaynağıdır, asset lisansı değildir. |

### Tam ürün akışları ve tasarım sistemi referansları

- [Mobbin](https://mobbin.com/): gerçek ürün ekranları ve akışlar; video oynatıcı, arama, sözlük benzeri bottom sheet, indirme, boş ve hata durumları. Erişilebilen örnekleri kullan; ücretli bölüm açmak veya erişim engelini aşmak yok.
- [Page Flows](https://pageflows.com/): tam etkileşim akışları; açılış, geri dönüş, arama, medya ve erişilebilir kontrol örnekleri. Erişim yoksa alternatif açık kaynak seç.
- [Material Design 3](https://m3.material.io/): token, typography, motion, ergonomi ve Android davranışı. M3 bir araç setidir; bütün ekranları varsayılan kart ve pill tasarımıyla doldurma.
- [Android design](https://developer.android.com/design): sistem barları, adaptive layout, navigasyon, erişilebilirlik ve platform ergonomisi.
- Mevcut 02 belgesindeki Cake, Lingopie, FluentU, eJOY ve Language Reactor: medya ve öğrenme akışlarını kıyasla. Resmî uygulama ekranlarını/ürün sayfalarını incele; test etmeden üstün performans iddiası yok.

### Ajanın araştırma teslimi

A0'da, erişim varsa, minimum 12 **gerçekten incelenmiş** referans: 3 marka/ikon, 3 motion, 3 medya/altyazı, 3 mobil akış. Her biri için URL, tasarımcı/ürün, inceleme tarihi, görülen durum, öğrenilen prensip, bizim uygulamadaki karşılığı ve kopyalanmayacak unsur. Erişilemeyen örnek yerine açık alternatif bul; sayıya ulaşamadıysan dürüstçe raporla. Popülerlik/güncellik kalite ispatı değildir. Yalnız web ekranı değil, davranışı ve kenar durumlarını değerlendir.

`docs/design/REFERENCE_LEDGER.md` ve `docs/design/DESIGN_DECISIONS.md` oluştur. Gerçekten bakılan görsel/animasyon ile sadece açıklaması okunan kaynak ayrılmalıdır. Referans görsellerinin lisanssız kopyalarını uygulamaya veya public repo'ya gömme. Kararların amacı kullanıcıya tekrar tasarım işi yüklememektir; düşük riskli seçimleri ajan yapar ve gerekçesini kaydeder.

## 3. Özgün marka ve logo: üç alternatif, bir güçlü kimlik

A0'da 3 farklı **özgün vektör konsepti** üret. En az iki tasarım turu yap; alternatifleri aynı boyutta ve aynı arka planlarda karşılaştır. Bunlar başlangıç yönleri, hazır logo değildir:

1. **Scene / Signal:** film karesi veya açık çerçeve içinde konuşma ritmini temsil eden negatif alan; sıradan play-button logosu değil.
2. **Language / Cut:** iki ayrı repliğin ortak bir geometrik formda birleşmesi; EN↔TR, anlam ve bağlam fikri.
3. **Speech / Focus:** konuşma, odak ve tekrarı tek soyut simgede birleştiren özgün işaret; kulaklık veya balon ikonunu aynen kullanma.

İşaret tek bakışta ayırt edilebilmeli, adın değişmesi halinde çalışabilmeli, mikro boyutta okunmalı ve siyah-beyaz kullanıma dayanmalı. Üç konseptin her birini özgünlük (%25), küçük boyutta okunabilirlik (%25), ürünle anlam ilişkisi (%20), geometrik tutarlılık (%15), adaptive icon/motion uygunluğu (%15) üzerinden gerekçeli kıyasla. Bu bir tasarım değerlendirmesidir, ölçülmüş pazar başarısı değildir. Kazananı ajan seçsin; alternatifleri tasarım klasöründe korusun. Benzer marka ve ikonları araştır; bunun hukukî marka tescil garantisi olmadığını yaz. Çalışma adını onaysız kalıcı marka/Play Store yayını yapma.

**Yasak klişeler:** gradyan üstünde play üçgeni + konuşma balonu + kitap birleşimi, AI yıldızları, rastgele harf monogramı, aşırı ince çizgiler, İngiliz/Amerikan bayraklarının logo olarak kullanılması, hazır ikon paketi simgesinin tek başına marka yapılması, referansın siluetinin veya renk kombinasyonunun kopyalanması. Bir özgün geometrik sistem oluştur; simgede zorunlu metin kullanma.

### Gerçek teslim varlıkları

```text
docs/design/
  REFERENCE_LEDGER.md
  DESIGN_DECISIONS.md
  BRAND.md
  MOTION.md
  SCREEN_AUDIT.md
  concepts/               # üç özgün vektör ve küçük boyut önizlemeleri
brand/
  logo-mark.svg            # özgün düzenlenebilir master
  logo-monochrome.svg
  wordmark.svg             # gerekiyorsa; font lisansı ile
  morph-spec.md            # anahtar kare geometrisi ve zamanlama
app/src/main/res/
  drawable/                # native foreground/background/monochrome, splash AVD
  mipmap-anydpi-v26/        # adaptive icon XML
  mipmap-*/                # minSdk gerektiriyorsa legacy launcher varlıkları
```

Android adaptive icon için foreground, background ve monochrome katmanları ayrı oluştur. Resmî Android rehberindeki 108×108 dp katman ve merkezi güvenli alan kurallarını uygula; kritik form merkezdeki 66×66 dp güvenli bölgede kalsın. Daire, squircle ve farklı launcher maskelerinde kırpılmayı denetle. 24/32/48/72/96 px önizlemeleri, açık/koyu zemin, grayscale ve themed icon testleri yap. Mağaza ikonu için 512×512 px ayrı export hazırla, Play kurallarını yayın öncesi yeniden doğrula. Native VectorDrawable XML'i SVG kaynağından doğrulanabilir şekilde üret; SVG'nin Android tarafından kendiliğinden drawable gibi çalışacağını varsayma. Raster kullanmak gerekirse uygun yoğunluklar ve şeffaflık kontrolü yap. Font/ikon lisanslarını kaydet.

## 4. Signature motion: Recent örneğinin ilkesi, özgün uygulama

Logo hareketi ürünün anlamını anlatmalı. Önerilen koreografi: iki geometrik replik parçası ayrı konumdan gelir, kısa bir ritim/odak değişimi yaşar ve özgün marka işaretinde birleşir; son hal kesin, sabit ve okunabilir. Referanstaki dört kanca biçimini kullanma. Uygulama içinde bir defalık geçiş ya da başarı geri bildirimi için tersine dönüşebilir. Animasyonun yapısı:

| Durum | Başlangıç zaman bütçesi | Davranış |
|---|---:|---|
| Ayrık formlar → yaklaşım | 100–160 ms | Küçük öteleme ve ölçülü geometrik dönüşüm |
| Yaklaşım → birleşme | 140–220 ms | Uyumlu path morph ya da eşleşen noktalar; ani boyut sıçraması yok |
| Yerleşme | 80–120 ms | Hafif sönüm; logo final hali sabit |

Toplam yaklaşık 320–500 ms, prototip ile ayarlanır. Bu bir zorunlu bekleme süresi değildir. Sistem splash uygulamanın gerçekten hazır olmasına göre kapanır. Animasyonu tamamlatmak için yapay yükleme, ek splash Activity, her geri dönüşte intro veya sonsuz döngü yok. Launcher simgesinin kendisini sürekli animasyonlu yapabileceğini vaat etme: standart Android launcher icon statiktir; destekli sistem splash ve uygulama içi hareket ayrıdır. Android 12+ SplashScreen + AnimatedVectorDrawable; eski sürümlerde uyumlu statik fallback. Erişilebilirlik/animasyon kapalı durumda doğrudan final form.

**Uygulama tekniği sırası:** Compose `Animatable` / `updateTransition` / `graphicsLayer`, basit vektör için AVD, gerekliyse Canvas ile uyumlu geometri interpolasyonu. Path morph için path komut sayısı ve sırası uyumlu olmalı; keyframe test et. Gelişmiş authored animation gerekiyorsa Lottie veya Rive arasından yalnız biri, gerçek asset üretme ve çalışma yeteneği doğrulandıktan sonra. İkisini birden projeye ekleme; sırf bir logo için native runtime bağımlılığı eklemek varsayılan değil. AI Studio .riv veya After Effects üretilemiyorsa özgün SVG + native Compose/AVD seç, dış dosya isteme.

## 5. Tasarım sistemi ve native bileşenler

### Tasarım tokenları

A0'da `SceneTheme` altında semantic token'ları oluştur; ham renk, gölge, radius ve ölçüleri ekranlara dağıtma. Brand palette seçilen logo ile uyumlu, light/dark varyantlı. Örnek yön: koyu sahne kömürü ve sıcak kırık beyaz, tek imza vurgu rengi (ör. soğuk mavi veya ölçülü turkuaz). Bu renkler öneri, seçimi prototip sonucu belirler. Öğrenme durumları başarı/hata/uyarı/ölçülmedi semantic renk + simge/metin ile gösterilir. Marka rengi ile aktif kelime rengi çakışmasın. Dinamik Material renkleri varsa kullanıcının tercihi ve kontrast korunarak uygulanır; varsayılan marka kimliğini yok etmesin.

- Tipografi: Android sistem fontu veya lisansı doğrulanmış bir aile, Türkçe `İ ı Ş ş Ğ ğ Ç ç Ö ö Ü ü` ve IPA glyph'leri test edilir. Metin rolleri: aktif EN 22–28sp, TR 16–18sp, gövde 14–16sp, ikincil 12–14sp başlangıç aralıkları; 200% fontta reflow/scroll, sabit yükseklikle kesme yok. Zaman kodlarında tabular numerals mümkünse.
- Boşluk 4dp temelli, 8/12/16/24/32dp basamakları. Telefon yatay kenar 16–20dp başlangıç; safe inset ve klavye ile uyumlu. Radius sadece amaca göre 8–16dp; tüm bileşenler kapsül değil. Tek ikon ailesi, tek stroke sistemi; 48dp dokunma hedefi.
- Kontrast normal metinde en az 4.5:1, büyük metinde 3:1 hedef; önemli grafik ve kontrol sınırları 3:1. Videoya bindirilen native altyazı için gerçek sahnelerde okunurluk, gerektiğinde sade scrim veya arka plan; Türkçeyi anlamsız düşük opaklıkta yapma.
- Surface hierarchy: en fazla anlamlı katmanlar; sürekli blur, tüm ekran shader, dev gradient, gölge üstüne gölge, rastgele neumorphism ve dekoratif bento kartlar yok. Karanlık tema yalnız estetik değil, uzun video oturumu ergonomisidir.

### Bileşen sözleşmeleri

`SceneTheme`, `SceneTopBar`, `StudyNavigation`, `NativeVideoSurface`, `TranscriptRow`, `SubtitleText`, `WordInspectorSheet`, `PlaybackControls`, `RepeatControl`, `DownloadStatus`, `LearningFeedback`, `EmptyState`, `RecoverableError` gibi gerçekten tekrar kullanılan parçaları oluştur. Adlar öneridir. State hoisting, Compose semantics, preview, light/dark ve hata durumu tasarımı. A0'da sadece gereken temel set; A1 ve sonraki aşamalarda yeni bileşenler gerçek ihtiyaçla büyür. Bir bileşene her olası parametreyi yükleme.

## 6. Ekranlara özgü art direction

02 belgesindeki dört navigasyon alanını koru: **Bugün / Keşfet / Kütüphane / İlerleme.** Bu belge yeni özellik aşaması açmaz.

| Ekran | Görsel öncelik ve davranış | Kabul edilmeyen yaklaşım |
|---|---|---|
| Bugün | Tek ana eylem: devam et veya günün çalışması; küçük gerçek özet ve son klip | Selamlama banner'ı, sahte günlük istatistik, kart duvarı |
| Keşfet | Gerçek video küçük resimleri, başlık, süre, öğrenme seviyesi ve anlamlı filtre; arama ilk sınıf | Sahte film afişi, otomatik sesli sonsuz feed, çok sayıda aynı anda çalışan player |
| Native klip | Video en güçlü odak; aktif EN ve TR hemen ulaşılabilir; tek dokunuşla tekrar; altyazı tıklaması | Kontrol kalabalığı, her replikte tam ekran yeniden çizim, video üstünde bitmeyen dekorasyon |
| YouTube klip | Resmî oynatıcı ve marka/kontrol/reklam alanı korunur; eğitim bölümü dışarıda | Oynatıcı üstünü kendi caption/gesture overlay'i ile örtmek, resmî kontrolleri gizlemek |
| Kelime inceleme | Kelime/kalıp, doğru bağlamdaki TR, örnek, ses, kaydet; alttan açılan panel konumu korur | Tam ekran gezinme ile video konumunu kaybetmek veya 8 farklı CTA |
| Dikte/quiz | Soru ana odak, gerçek cevap sonrası açıklama, sakin hata geri bildirimi | Gereksiz konfeti, yapay başarı skorları, zaman baskısı |
| Kütüphane | Kaydedilmiş kelime/replik, filtre, arama, offline durum ve erişim hatası | İzin verilmeyen video/altyazı arşivi; kayıp kaynağı sessizce gizlemek |
| İlerleme | Gerçek beceri verisi ve tekrar planı; ölçülmedi açık | Veri yokken sıfır veya uydurma radar grafiği |
| Ayarlar | Hız, altyazı, ses, erişilebilirlik ve indirme tercihleri; mantıklı gruplar | Ana ekranın kontrol paneline dönüşmesi |

Portrede video + replik + transcript; yatay ve geniş ekranlarda split layout, adaptive navigation. Replik listesi kullanıcının manuel scroll konumuna saygı duyar, otomatik takip tekrar seçilebilir. Video play/pause politikasını kelime paneli açıldığında belirgin yap, çıkışta önceki durumu geri yükle; TTS ile film sesini çakıştırma. Native video için gerçekte desteklenen hız/loop/seek kontrolleri. Tam ekran ve sistem geri hareketi, TalkBack, IME, safe insets, 320dp dar ekran ve tablet denetimi. Yüklenme, offline, kaynak kaldırılmış, boş katalog, indirme başarısızlığı, depolama dolu, izin reddi ve player hatası durumları tasarlanmalı.

## 7. Motion sistemi: işlevsel, hızlı ve kesintiye dayanıklı

`SceneMotion` altında ortak süre, easing ve spring prensiplerini belirle. Sayılar ilk prototip için aralık, ölçümle ayarlanır.

| Olay | İlk hedef | Uygulama |
|---|---|---|
| Dokunma | 70–120 ms | Press feedback / platform ripple; haptic sadece anlamlı ve kullanıcı ayarına uygun |
| Replik vurgusu | 80–150 ms | Renk/alpha; layout sıçraması yok, medya saati doğruluğunu bozma |
| Ekran geçişi | 180–260 ms | Compose Navigation animation veya kısa fade/translation |
| Word sheet | 220–320 ms | Gesture uyumlu spring, dismiss ve back ile kesilebilir |
| Karttan detaya | 240–340 ms | Stable SharedTransition API varsa gerçek aynı öğede; oynatıcı surface'ini kopyalama |
| Logo splash | 320–500 ms | Sisteme uyumlu, açılışı geciktirmeyen tek seferlik imza |

Ekran değişimi, tekrar, kaydetme ve doğru/yanlış gibi anlamlı olaylarda motion kullan. Video zaman kodu ve kullanıcı dokunuşları animasyon bitmesini beklememeli. Tersine çevirme, art arda dokunma, geri gesture, ekran rotasyonu ve lifecycle cancellation test edilir. `LazyColumn` stable key, `derivedStateOf` gereken yerlerde, video timestamp tüm ekran state'i değil. İmkân dahilinde draw/layer seviyesinde değişim, gereksiz ölçüm/layout ve per-frame allocation yok. Sistem animasyon ölçeği sıfır/reduced-motion durumunda işlev kaybı olmadan animasyon atlanır. Sürekli shader, parallax, loop ve blur ancak kanıtlanmış öğrenme yararı varsa; varsayılan yok.

## 8. Teknik referans ve GitHub seçimi

| Kaynak | Seçilecek yaklaşım |
|---|---|
| [android/compose-samples](https://github.com/android/compose-samples) | Jetsnack özel tasarım sistemi, Reply adaptive düzen, diğer örneklerde state ve animasyon. Görsel kimliği kopyalama. |
| [android/nowinandroid](https://github.com/android/nowinandroid) | Native mimari, theme, reusable bileşenler, performans test yapısı. Uygulamanın tamamını şablon diye klonlama. |
| [Compose animation API selection](https://developer.android.com/develop/ui/compose/animation/choose-api) | İhtiyaca en hafif native API'yi seç. |
| [Shared elements](https://developer.android.com/develop/ui/compose/animation/shared-elements) | Uygun sürümde gerçek aynı öğe geçişi; deneysel/alpha özellik zorunlu değil. |
| [Animated vectors](https://developer.android.com/develop/ui/compose/animation/vectors) | Native logo ve küçük ikon morph uygulaması. |
| [Adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) | Launcher maskeleri, monochrome ve katman kuralları. |
| [SplashScreen](https://developer.android.com/develop/ui/views/launch/splash-screen) | Sistem açılışı ve AVD; eski sürümlerde compat. |
| [airbnb/lottie-android](https://github.com/airbnb/lottie-android) | Karmaşık vektör animasyonu için yalnız gerekçeli alternatif. |
| [rive-app/rive-android](https://github.com/rive-app/rive-android) | State-machine tabanlı etkileşimli motion için yalnız gerekçeli alternatif. |
| [Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview) | Startup ve frame timing ölçümü, release-benzeri build. |
| [Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) | Gerçek kullanıcı yolculuklarını optimize et, kazancı ölç. |

Kaynak kodu almadan önce ilgili commit, lisans, bakım durumu, Gradle/Compose/SDK uyumu, bağımlılık maliyeti ve gerçek işlevi doğrula. Referans galerisi modern tasarım zevki için, resmî Android kaynakları uygulama doğruluğu için. Son çıkan alpha sürümü “son seviye” diye seçme; mevcut ortamla uyumlu stabil sürüm kullan. Lisans yükümlülüklerini atlama. Ağ bağlantısı yoksa önce mevcut native araçlarla çalış.

## 9. Kalite kapıları: görünüm beyanı değil kanıt

A0: araştırma ledger, 3 özgün ikon konsepti, seçilen marka, adaptive + monochrome + splash varlıkları, theme tokenları, temel navigasyon ve build. Önizleme varlığı yoksa eksik yaz. A0'da gerçek video modunu kapsam dışı ekleme.

A1: gerçek izinli klip, portrait/landscape medya ekranı, gerçek EN/TR replik, tekrar ve hata durumu; tema, erişilebilirlik, motion ve native player davranışı test edilir. Sözlük entegrasyonu A2, YouTube A3; bunların ekran taslaklarını çalışan özellik diye gösterme.

Her sonraki aşama: ekran görüntülerini önce/sonra karşılaştır, font 100%/200%, 320dp/normal telefon/tablet, dark/light, Android minimum ve hedef sürüm, klavye, TalkBack, geri ve hızlı dokunma. Animasyon off ve 60/90/120 Hz (varsa gerçek cihaz) koşullarını değerlendir; kare bütçesi 16.7/11.1/8.3 ms teorik referans, garanti değil. Macrobenchmark `StartupTimingMetric`, `FrameTimingMetric` ve gerekiyorsa trace; release-benzeri profil, cihaz/OS/refresh rate, cold/warm, p50/p95, jank ve PSS raporu. 05/07 hedefleri korunur; ekstra logo ve motion'un medya açılışı veya sözlük aramasını kötüleştirmediği karşılaştırılır. Emülatör görsel ve fonksiyonel kanıt olabilir, gerçek cihaz performans kanıtı değildir.

Görsel denetim: ilk prototip → eleştiri → düzenleme → gerçek screenshot/ekran kaydı → yeniden denetim. Araç destekliyorsa Compose screenshot testleri veya stabil screenshot aracı; font/OS farkları için baseline'ları sabitle. Test edilmeyen ekranı PASS yazma. Başarılı sayılmak için kritik okunurluk, navigasyon, çalışma akışı, tema, logo maskeleme ve motion sorunları kalmamalı. “Premium” estetik için sahte sayısal güven skoru üretme. Test raporunda uygulamanın güçlü ve zayıf yanları ayrı.

## 10. Ajanın son teslim kontrolü

- [ ] Referanslar gerçekten erişildi/erişilemedi ayrımı ile belgeli; kullanıcıdan referans görsel dosyası beklenmiyor.
- [ ] Özgün marka konseptleri, seçimin gerekçesi, vektör master ve native launcher/splash varlıkları mevcut.
- [ ] Sistem splash veya app içi motion, launcher icon animasyonu olarak yanlış pazarlanmıyor.
- [ ] Native ekranlar ve mevcut eğitim akışları çalışıyor; AI slop klişeleri kaldırılmış.
- [ ] Gerçek video ve altyazı önceliği korunuyor; YouTube kuralları ve haklar ihlal edilmiyor.
- [ ] Font, contrast, TalkBack, reduced motion, layout, back, hızlı tap, rotate doğrulanmış veya blokaj belirtilmiş.
- [ ] UI benchmark ve regresyon kanıtı ilgili aşamada raporlanmış; gerçek cihaz yoksa açıkça not edilmiş.
- [ ] `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md`, `DEGISIKLIK_KAYDI.md` ve `docs/design/` güncel; sonraki ajan için yeniden üretilebilir devir mevcut.

**Kullanıcıya yük bindirme:** araştırma, logo geometri tasarımı, SVG/XML üretimi, ekran tasarımı, teknik prototip, kaynak seçimi ve QA ajan işidir. AI Studio ortamı grafik export, emülatör kaydı veya terminal işlemi desteklemiyorsa erişilebilir native alternatif uygula; kalan işi somut komut/varlık/acceptance olarak masaüstü ajanına bırak. Kullanıcı onayı olmadan yayınlama, harici ödeme veya mevcut English reposunda değişiklik yapma.

**İlk isteme ek:** 00–09 belgelerini oku. 09 tasarım standardı A0/A1 ve sonraki aşamalarda bağlayıcıdır. A0'da araştırma, özgün logo ve theme; A1'de gerçek medya ekranı ve motion doğrulaması. Diğer özellik aşamalarına geçme.
