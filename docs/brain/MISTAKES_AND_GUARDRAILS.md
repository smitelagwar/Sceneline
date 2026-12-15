# Bir Daha Asla Yapılmayacak Hatalar ve Güvenlik Duvarları (`MISTAKES_AND_GUARDRAILS.md`)

Bu dosya, proje boyunca gerçekten yaşanan ve kullanıcıyı etkileyen hataların kök nedenlerini ve bir daha asla tekrarlanmaması için zorunlu teknik kuralları kaydeder.

---

## 1. KRİTİK HATA #1: `loadDataWithBaseURL` + `shouldInterceptRequest` → `net::ERR_HTTP_RESPONSE_CODE_FAILURE`

- **Ne Oldu?** Gerçek telefonda WebView içinde `"Webpage not available — data:text/html;charset=utf-8;base64, net::ERR_HTTP_RESPONSE_CODE_FAILURE"` hatası çıktı.
- **Kök Neden:** Android Chromium, `loadDataWithBaseURL(...)` çağrısını kendi içinde `data:text/html;charset=utf-8;base64,...` ana çerçeve isteği olarak `WebViewClient.shouldInterceptRequest`'e gönderiyordu. `YouTubeUrlValidator` `data:text/html`'i reddettiği için **kendi HTML'imize `403 Forbidden` dönmüştük**. Robolectric `ShadowWebView` bu yolu otomatik tetiklemediği için testten kaçmıştı.
- **Kalıcı Çözüm & Yasak:**
  - HTML **asla `loadDataWithBaseURL` ile yüklenmez**. Her zaman `https://com.aistudio.sceneline.kxmrqv/player.html?v=<seq>` üzerinden bellek içi `HTTP 200 OK` (`text/html`, `Referrer-Policy: strict-origin-when-cross-origin`) olarak `shouldInterceptRequest` içinden servis edilir.
  - Derinlik savunması olarak `request.isForMainFrame == true && url.startsWith("data:text/html")` hiçbir zaman `403` ile kesilmez.
  - `YouTubeIntegrationRobolectricTest` içinde `webView.webViewClient.shouldInterceptRequest(...)` ve `shouldOverrideUrlLoading(...)` doğrudan çağrılarak test edilmeye devam eder.

---

## 2. KRİTİK HATA #2: Bölgesel Google Alan Adlarının Engellenmesi (`google.com.tr`)

- **Ne Oldu?** `YouTubeUrlValidator` yalnızca `.google.com` uzantısına izin verdiği için Türkiye'deki telefonlarda YouTube/Google'ın çerez ve onay yönlendirmeleri (`www.google.com.tr`, `accounts.google.com.tr`, `consent.google.com.tr`) `403` yiyordu.
- **Kalıcı Çözüm:** `REGIONAL_GOOGLE_HOST_REGEX` (`^([a-z0-9-]+\.)*google\.(com?\.[a-z]{2}|[a-z]{2,3})$`) korunur; sahte alan adları (`evil-google.com.tr`, `google.com.evil.com`) testle engelli kalır.

---

## 3. KRİTİK HATA #3: Çocuk IFrame (`subframe`) Yönlendirmelerinin Kesilmesi & `blob:`/`data:` Engeli

- **Ne Oldu?** `shouldOverrideUrlLoading` alt çerçeveleri (`!request.isForMainFrame`) ana çerçeve kuralıyla kesiyordu; MSE oynatımı için gereken `blob:https://...` ve `data:image/...` kaynakları engelleniyordu.
- **Kalıcı Çözüm:** `shouldOverrideUrlLoading` içinde `!request.isForMainFrame` her zaman `isAllowedSubframeNavigation` ile ayrılır; `blob:https://...` ve güvenli `data:` şemaları korunur.

---

## 4. KRİTİK HATA #4: Uygulama İçi Duraklatmada `webView.onPause()` Çağrılması

- **Ne Oldu?** Altyazıda kelimeye dokunup `pause()` çağrıldığında `webView.onPause()` JS motorunu dondurabiliyordu; ayrıca `ON_RESUME` içinde `onResume()` + `resumeTimers()` çağrılmıyordu.
- **Kalıcı Çözüm:**
  - `pause()` yalnızca JS üzerinden `window.sceneLinePause()` çağırır (WebView canlı kalır).
  - `webView.onPause()` yalnızca `onHostPaused()` (ekrandan/uygulamadan çıkıldığında) çağrılır; dönüşte `onHostResumed()` `onResume()` + `resumeTimers()` çalıştırır.

---

## 5. KRİTİK HATA #5: Tam Ekrana Geçerken Activity veya WebView'in Yeniden Oluşturulması

- **Risk:** Yatay tam ekrana geçerken `MainActivity` yeniden oluşturulursa veya `AndroidView(WebView)` yeni bir composable dalında yeniden yaratılırsa YouTube videosu baştan yüklenir.
- **Kalıcı Çözüm:**
  - `AndroidManifest.xml` içinde `.MainActivity` her zaman `android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout"` taşır.
  - `YouTubeFeedScreen` içindeki `WebView`, `movableContentOf` ile tek bir kalıcı örnek olarak normal ve tam ekran arasında taşınır.

---

## 6. KRİTİK HATA #6: Ham YouTube Dakikalarının (`23:56`) Kullanıcıya Gösterilmesi

- **Kural:** Kesit oynatıcısında ve alt transkript listesinde **asla YouTube videosunun orijinal saniyesi/dakikası (`23:56`, `17s–26s` vb.) gösterilmez**. Her zaman kesitin kendi başlangıcına göre **`0:00 → 0:11`** formatında göreceli süre gösterilir.

---

## 7. KRİTİK HATA #7: Sahte Video ID, Canlı Yayın veya Çalışmayan Buton Eklemek

- **Kural:**
  - Video havuzuna eklenen her YouTube video ID'si mutlaka canlı `youtube.com/oembed` (`HTTP 200`) kontrolünden geçer; `🔴 LIVE` / `24/7` canlı yayınlar havuzdan elenir.
  - Arayüze eklenen her tuş (HD kalite, altyazı, hız, sessiz, ekran kilidi, önceki/sonraki replik, tam ekran) uçtan uca gerçek iş mantığına bağlı olmak zorundadır.
  - Fiziksel telefon/ADB bu konteynerde olmadığı için derleme + Robolectric + unit testler (0 uyarı) tamamlanmadan "kusursuz çalışıyor" iddiası yapılmaz; doğrulanan ve doğrulanamayan sınırlar dürüstçe belirtilir.

---

## 8. KRİTİK HATA #8: Chromium WebView `Renderer process crash detected (code -1)` (`aw_browser_terminator.cc`)

- **Ne Oldu?** Emülatör / cihaz üzerinde YouTube `WebView` çalışırken Chromium `E/chromium: [ERROR:aw_browser_terminator.cc(154)] Renderer process crash detected (code -1)` logu düştü.
- **Kök Nedenler:**
  1. `YouTubeScenePlayer` içinde `webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)` zorlanmıştı; bu ayar zaten donanım hızlandırmalı pencere üstünde fazladan FBO GPU yüzeyi açtığı için emülatör ve bazı GPU sürücülerinde video çözerken Chromium renderer çökmesine (`code -1`) yol açıyordu.
  2. `WebViewClient.onRenderProcessGone(view, detail)` override edilmediği için varsayılan `false` dönüşü, renderer çöktüğünde Android'in **tüm uygulamayı zorla kapatmasına** neden oluyordu.
  3. `AndroidView.onRelease` bloğu `detachWebView` sonrası fazladan `webView.destroy()` çağırıyordu.
  4. `CinematicLaunchHost` açılış sırasında `AndroidView(WebView)`'i `Modifier.graphicsLayer { alpha = 0f..1f; scale = 0.97..1.0 }` içine alıp 2.1 sn sonunda katmanı söküyor; aynı anda `waivedWhenNotVisible = true` olduğu için Android LMKD görünmeyen renderer'ı `WAIVED` önceliğine düşürüp 13.77 MB sözlük DB + 12 klip analizi bellek baskısında `code -1` ile öldürüyordu.
  5. Ham `WebView`'in doğrudan Compose `AndroidView` + `movableContentOf` içine konulması ve `factory` içinde henüz pencereye bağlanmadan (`isAttachedToWindow == false`, `0x0` boyut) hemen `loadUrl` / `onResume` çağrılması, ayrıca `MainAppViewModel.observeCoverageInputs()`'in açılışın tam bittiği milisaniyede `WebView` ile eşzamanlı 13.77 MB sözlük DB + 12 klip analizi yapması bellek/yüzey çakışmasına yol açıyordu.
  6. Tek bir WebView renderer sürecinde açılışın ilk 2 saniyesinde `5` eşzamanlı `youtube.com/embed` iframe'i + `3` eşzamanlı sessiz `playVideo()` çözücüsü (`MAX_POOL_SLOTS = 5`, `MAX_HOT_STANDBY = 3`) ve tüm gizli slotlarda kalıcı `will-change: opacity` + `visibility: visible` GPU dokusu açmak, özellikle yazılım GPU'lu emülatörde ve kısıtlı RAM'li cihazlarda ~2.4–2.5 sn içinde Chromium renderer'ı `code -1` (OOM/MediaCodec/SIGKILL) ile öldürüyordu.
- **Kalıcı Çözüm & Yasak:**
  - `WebView` üzerinde **asla `LAYER_TYPE_HARDWARE` zorlanmaz** (`View.LAYER_TYPE_NONE` korunur; testle kilitli).
  - `AndroidView(WebView)` **asla `alpha = 0f` veya animasyonlu `graphicsLayer` (scale/alpha) altına erken monte edilmez**; `canMountWebView = (launchIntroPhase == LaunchIntroPhase.COMPLETED)` koşuluyla ancak açılış perdesi ve `graphicsLayer` tamamen kalktıktan sonra tek kez monte edilir.
  - Tüm YouTube `WebView`'leri `HardenedWebViewHost` (`WebViewHostContainer : FrameLayout`) içine sarılır ve `onViewAttachedToWindow` + `post` ile pencereye bağlanmadan `attachWebView` / `loadUrl` başlatılmaz (testle kilitli).
  - API 26+ cihazlarda `setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)` kullanılır (`waivedWhenNotVisible = false`, böylece alttan açılan menüler/sheet'ler renderer'ı LMKD hedefine düşürmez; gerçek arka plan duraklatması `onHostPaused()` ile yapılır).
  - Ağır 13.77 MB çevrimdışı 12 klip kapsam analizi (`MainAppViewModel.observeCoverageInputs`) açılışta `Sahne Akışı` üzerindeyken hiç çalışmaz; yalnızca kullanıcı `Bugün`, `Keşfet` veya `İlerleme` sekmelerini açtığında `ensureOfflineCoverageLoaded()` ile tembel tetiklenir. Bitişik sahne NLP ön-ısıtması da oynatıcı `READY`/`PLAYING` olana kadar ertelenir.
  - **Uyarlanabilir Çok-Slot Bütçesi & GPU Hijyeni:** Standart cihazlarda `MAX_POOL_SLOTS = 3` ve `MAX_HOT_STANDBY = 1` (en fazla 2 eşzamanlı video çözücü), `videoId` tekilleştirmesi (`seenVideoIds`, aynı film için asla 2. iframe açılmaz), aktif video gerçekten `PLAYING` olduktan `1200 ms` sonra kademeli (`900 ms`) ön-ısıtma, pasif slotlarda `visibility: hidden` ve sıfır kalıcı `will-change: opacity` uygulanır. Yazılım emülatöründe, düşük RAM'li (`< 3.5 GB` / `isLowRamDevice`) cihazlarda veya tek bir `onRenderProcessGone` sonrası **kalıcı Tek-Slot Güvenli Mod (`MAX_POOL_SLOTS = 1`, `MAX_HOT_STANDBY = 0`)** otomatik devreye girer (aynı video hızlı `seekTo`, küçük resim + `±5` NLP önbelleği ve `T-14` chrome temizliği aynen korunur).
  - `WebViewClient.onRenderProcessGone` her zaman `true` döner; ölü `WebView` ebeveyninden koparılıp güvenli şekilde tek kez yok edilir (`safelyDestroyWebView`, normal kapatmada `about:blank` + `removeAllViews()` dâhil), `webViewEpoch` artışı `mainHandler.post` ile Chromium'un yerel JNI yığınından çıktıktan sonra tetiklenir (`key(webViewEpoch)` ile taze `WebView` doğrudan Tek-Slot Güvenli Mod'da açılır, en fazla 2 otomatik kurtarma; devam ederse dürüst kurtarılabilir hata kartı).
  - `getDefaultVideoPoster()` her çağrıda yeni `Bitmap` ayırmaz; tek bir statik 1×1 `DEFAULT_VIDEO_POSTER` paylaşır.
  - *Dürüst Platform Notu:* `variations_seed_loader.cc(37): Seed missing signature.` logu Android sistem WebView bileşeninin Play imzalı Finch tohumu bulunmayan emülatörlerde kendi C++ başlangıcında yazdığı zararsız bir sistem günlüğüdür; uygulama kodundan bastırılamaz ve çökme değildir.

---

## 9. KRİTİK HATA #9: Çalışan YouTube IFrame Oynatıcıyı Wikimedia Commons / ExoPlayer Akışıyla Değiştirmek (`Source error`)

- **Ne Oldu?** `T-11` sırasında YouTube arayüz ipuçlarını kaldırmak için gerçek telefonda kanıtlanmış `YouTubeScenePlayer` (`HardenedWebViewHost` + HTTPS `/player.html`) yerine Wikimedia Commons `upload.wikimedia.org` WebM URL'lerini yerel `ExoPlayer` (`OpenMediaFeedPlayer`) ile oynatmaya geçildi. Kullanıcının fiziksel telefonunda **tüm sahnelerde `"Video akışı yüklenemedi — Açık lisanslı sahne akışına ulaşılamadı (Source error)"`** hatası çıktı.
- **Kök Neden:** Wikimedia Commons doğrudan mobil `ExoPlayer` isteklerini hız sınırı / User-Agent / ağ politikalarıyla reddedebiliyor; ayrıca gerçek telefonda çalıştığı kullanıcı tarafından doğrulanmış YouTube motorunu değiştirmek altın kuralı (*"çalışan sistemi bozma"*) doğrudan ihlal etti.
- **Kalıcı Çözüm & Yasak:**
  - `Sahne Akışı` (`FeedRoute`) **her zaman doğrudan YouTube'a** kanıtlanmış HTTPS `shouldInterceptRequest` + `HardenedWebViewHost` + resmî YouTube IFrame Player API (`YouTubeScenePlayer`) motoruyla bağlanır. **Asla Wikimedia Commons veya başka üçüncü taraf doğrudan MP4/WebM akış URL'siyle değiştirilmez.**
  - Hızlı açılış ve gecikmesiz geçiş, `YouTubeIFrameHtmlBuilder` içindeki çok-slotlu ön-tamponlu YouTube destesi (`#player-deck`, soğuk açılışta yalnızca Slot 0, sonrasında `±5` pencere takibi, en fazla `5` yeniden kullanılabilir `YT.Player` slotu, en yakın `2` komşuda sessiz 1-kare ön-tamponlama, `150 ms` çapraz geçiş) + `YouTubeFeedViewModel` içindeki `±5` NLP önbelleğiyle çözülür.
  - Tertemiz sahne geçişi (`showControls = false`) ve en alttaki hafif şeffaf cümle işaretli çubuk (`CinemaScrubberBar(ambientMode)`) doğrudan bu YouTube oynatıcının üstünde korunur.

---

## 10. KRİTİK HATA #10: 10–20 Hz Oynatma Yeniden Çizim Fırtınası, Sekme Geçişinde WebView Yıkımı ve Kare Başına Shader/Brush Tahsisi

- **Ne Oldu?** Gerçek telefonda uygulama ağır, gecikmeli ve akıcılıktan uzak hissettirdi (`T-21`).
- **Kök Nedenler:**
  1. `YouTubeFeedScreen`, `YouTubeStudyScreen` ve `PlayerScreen` ekranlarının tamamı 10 Hz `playerState.positionMs` ve 20 Hz `upNextCountdown` içeren tam `uiState` akışını doğrudan topluyor; ayrıca model sınıfları `@Immutable` olmadığı için Compose Compiler alt bileşenleri atlayamıyordu.
  2. `SceneNavigation` her `FeedRoute` çıkışında `YouTubeFeedViewModel`'ı yeniden oluşturup `HardenedWebViewHost` içinde Chromium `WebView`'ı tamamen yok ediyordu; sekmeye geri dönmek ~3 sn boyunca Chromium + `iframe_api` yeniden başlatıyordu.
  3. `CinematicLaunchOverlay` 120 fps çizim döngüsünde her karede yeni `Brush.radialGradient` / `Brush.linearGradient` tahsis ediyordu; `FeedTranscriptPane` her sahne değişiminde çift `LazyColumn` (`AnimatedContent`) ve satır başına 4 ayrı animasyon nesnesi çalıştırıyordu; `DiscoverScreen` kök aramasını Main Thread'de yapıyordu; `baseline-prof.txt` içinde ana ekran paketi (`com/example/feature/youtube/**`) eksikti.
- **Kalıcı Çözüm & Yasak:**
  - Oynatıcı ekranlarında **asla** 10 Hz `positionMs` taşıyan ham `uiState` doğrudan Compose kökünde toplanmaz; her zaman `chromeUiState` (`.distinctUntilChanged()`) + izole `playbackPositionMs` (Canvas `DrawScope` / 1 Hz zaman yaprağı) + izole `upNextCountdownState` kullanılır (testle kilitli: 20 tikte 0 `chromeUiState` emisyonu).
  - `FeedRoute` için `YouTubeFeedViewModel` Activity kapsamındadır ve `YouTubeScenePlayer.acquireRetainedWebView` / `parkRetainedWebView` (`MutableContextWrapper` ile park hâlinde `applicationContext`'e dönen) kullanılır (testle kilitli).
  - `Canvas` draw bloklarında kare başına `Brush`/`Path`/`Paint` tahsis edilmez; `YouTubePosterCache` (`RGB_565` RAM LRU) ve `SceneLineApplication.onCreate()` `t = 0 ms` DNS + Chromium `WebViewFactory` ısıtması korunur.
  - Kullanıcıya gerçek cihaz hızı bildirilirken **Debug/AI Studio önizleme APK'sının** ART AOT + R8 olmadan Compose'u ciddi biçimde yavaşlattığı, gerçek akıcılığın **Release APK (`minifyReleaseWithR8` + `baseline-prof.txt`)** ile alındığı dürüstçe vurgulanır.

---

## 11. KRİTİK HATA #11: Sekme Geçişinde WebView Surface Kaydırma, Çift-Ağaçlı `AnimatedContent`, `contentType` Eksikliği ve SQLite `execSQL` PRAGMA Tuzağı

- **Ne Olabilir / Kök Nedenler (`T-22` Önleyici Koruma):**
  1. `NavHost` üst-düzey sekmeler arasında `slideInHorizontally`/`slideOutHorizontally` uyguladığında canlı Chromium `WebView` Surface'ini yatay sürükler; SurfaceFlinger yeniden düzenleme kareleri oluşturur.
  2. `YouTubeCinemaViewport` içinde altyazı değişiminde `AnimatedContent(targetState = activeCue)` kullanmak aynı anda **iki adet** `FlowRow` kelime-buton ağacını ölçüp bağlar; `UpNextCountdownCard` üzerindeki `shadowElevation = 10.dp` 20 Hz halka animasyonu boyunca sürekli RenderNode gölge rasterizasyonu tetikler.
  3. `LazyColumn`/`LazyRow` öğelerinde `contentType` verilmemesi Compose SubcomposeLayout geri dönüşüm havuzunu devre dışı bırakır; `Modifier.snappyPressScale` içindeki `composed` + koşulsuz `graphicsLayer` her butona durağan hâlde bile fazladan RenderNode yükü bindirir.
  4. Android SQLite sürücüsünde satır döndüren PRAGMA'lar (`PRAGMA mmap_size = ...`, `PRAGMA journal_mode = ...`) `db.execSQL(...)` ile çağrıldığında `SQLiteException` fırlatabilir.
  5. `app/compose_compiler_config.conf` içinde `**` jokerinden hemen sonra nokta gelmeden sınıf eki (`com.example.feature.**ViewModel`) yazmak Compose Compiler derlemesini kırar.
- **Kalıcı Çözüm & Yasak:**
  - Üst-düzey sekmeler arasında yatay kaydırma yerine keskin GPU çapraz solma (`95 ms / 70 ms`) kullanılır; `SceneBottomNavBar`/`SceneNavRail` ayrı composable'larda izole tutulur.
  - Altyazı geçişlerinde çift-ağaçlı `AnimatedContent` yerine tek-geçişli GPU `graphicsLayer` (`Animatable`) kullanılır; tüm yeni `LazyColumn`/`LazyRow` çağrılarına `key` ile birlikte mutlaka `contentType` verilir.
  - `SqliteTurboPragmas` tüm PRAGMA'ları `db.query(sql).use { it.moveToFirst() }` ile `runCatching` altında uygular; `PerformanceGuardrailRobolectricTest` bu kuralları her derlemede otomatik doğrular.

---

## 12. KRİTİK HATA #12: Altyazısız Referans Sahneler, Aynı İsimli Room Asset Güncelleme Tuzağı, `startup-prof.txt` Joker Hatası ve `Modifier.composed`

- **Ne Oldu (`T-23` + `T-24`)?**
  1. Gerçek telefonda kullanıcı `T-18` kapsamında eklenen altyazısız Hollywood referans sahnelerini açtığında altyazı görmedi ve haklı olarak uyardı: *"ingilizce ve türkçe altyazı istisnasız her sahnede olmalı"*.
  2. Önceden paketlenmiş Room veritabanı (`createFromAsset`) güncellenirken aynı dosya adı (`sceneline_catalog_v1.db`) korunursa, Room mevcut cihazdaki eski dosyayı silmez; telefon eski altyazısız sahnelerde takılı kalır.
  3. AGP 9.1.1'de `startup-prof.txt` dosyası `app/src/main/startup-prof.txt` konumundan okunmaz (yalnızca `app/src/main/baselineProfiles/startup-prof.txt` tüketilir) ve R8 ART Startup Profile ayrıştırıcısı `->**(**)**` jokerlerini kabul etmez (yalnızca kesin sınıf `Lcom/...;` ve kesin metot imzaları geçerlidir).
  4. `Modifier.composed` (`horizontalCutoutSafePadding` × 6) her oynatıcı montajında 6 ayrı Compose alt-kompozisyonu (subcomposition) yaratır; `will-change: opacity` ise Kural #8 gereği Chromium WebView'de kesinlikle yasaktır.
- **Kalıcı Çözüm & Yasak:**
  - **%100 EN+TR Altyazı Kapısı:** `tools/content/build_catalog_db.py`, `SceneCatalogRoomRobolectricTest` ve `YouTubeIntegrationRobolectricTest` tek bir altyazısız veya boş EN/TR satırlı sahne tespit ettiğinde derlemeyi/testi kırar (`0` altyazısız sahne, `100%` `VERIFIED_OPEN_LICENSE`).
  - **Temiz Room Asset Yükseltmesi:** Önceden paketlenmiş salt-okunur katalog içeriği değiştiğinde asset/DB sürüm adı artırılır (`sceneline_catalog.v2.db` / `sceneline_catalog_v2.db`) ve `SceneCatalogDatabase.create()` eski salt-okunur sürüm dosyasını (`sceneline_catalog_v1.db`) açılışta otomatik siler (`fallbackToDestructiveMigration` asla kullanılmaz).
  - **R8 Startup Profile & Compose Hijyeni:** `app/src/main/baselineProfiles/startup-prof.txt` daima kesin sınıf/metot kurallarıyla korunur; yeni Modifier'larda `Modifier.composed` yerine `Modifier.Node` / yerel `windowInsetsPadding` / `drawWithCache` kullanılır; `.yt-slot` üzerinde `contain: strict` korunurken `will-change: opacity` asla geri eklenmez.

---

## 13. KRİTİK HATA #13: WebView Dokunma Sızıntısı / Erken Reveal Nedeniyle YouTube Orta `||` İkonu & Yatayda `NavigationRail` / Kırpılmış Video (`T-33`)

- **Ne Oldu?** Gerçek telefonda çekilen 2 ekran görüntüsünde (`T-33`):
  1. Video oynarken/başlarken ortada YouTube Mobile'ın yarı şeffaf `||` duraklatma katmanı beliriyordu (`WebViewHostContainer` Android `MotionEvent` akışını kesmediği için Compose dokunmaları Chromium'a sızıyor ve `COLD_REVEAL_DELAY_MS = 185` / `HOT_REVEAL_DELAY_MS = 95` YouTube'un ilk açılış bezel'i sönmeden iframe'i açıyordu; duraklatmada da iframe görünür kalıyordu).
  2. Dikeyde `Scaffold(WindowInsets.safeDrawing)` obsidyen `Kalıplar` üstünde parlak beyaz durum çubuğu bırakıyordu; yataya çevrilince `ContextChainScreen` `onFullscreenChange(false)` sabitlediği için solda parlak beyaz `NavigationRail` görünüyor ve `padding(bottom = 44.dp)` + `aspectRatio(16/9)` videoyu kırpıp alt sayfayı sızdırıyordu.
- **Kalıcı Çözüm & Yasak:**
  - `WebViewHostContainer` (`HardenedWebViewHost.kt`) varsayılan `blockTouchInput = true` ile `dispatchTouchEvent = false`, `onInterceptTouchEvent = true`, `isClickable/isLongClickable/isFocusable = false` ve `FOCUS_BLOCK_DESCENDANTS` uygular (`YouTubeIntegrationRobolectricTest` ile kilitli).
  - `YouTubeIFrameHtmlBuilder` özel kontrol modunda `COLD_REVEAL_DELAY_MS = 520` / `HOT_REVEAL_DELAY_MS = 380` + polling sigortası `pState === 1 && t >= segStartSec + 0.60` ve duraklatma/bitişte `hideSlotReveal` uygular (`YouTubePolicyUnitTest` ile kilitli).
  - `ContextChainScreen` hem doğal yatay çevirmede (telefon & tablet) hem manuel Tam Ekran tuşunda `onFullscreenChange(true)` ile `NavigationRail`/sistem çubuklarını gizler, `clipToBounds()` + matematiksel `16:9` aspect-fit kullanır ve dikeyde `WindowInsets(0)` + `DarkStatusBarIconsEffect` ile sıfır beyaz şerit garanti eder.



