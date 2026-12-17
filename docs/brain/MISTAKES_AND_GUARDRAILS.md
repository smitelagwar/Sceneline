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
  - `YouTubeIFrameHtmlBuilder` özel kontrol modunda soğuk açılışta `COLD_REVEAL_DELAY_MS = 520`, önceden ısıtılmış sıcak slotta `HOT_REVEAL_DELAY_MS = 140` + polling sigortası (`curSlot.warmed ? 0.22 : 0.60`) ve duraklatma/bitişte `hideSlotReveal` uygular (`YouTubePolicyUnitTest` ile kilitli).
  - `ContextChainScreen` hem doğal yatay çevirmede (telefon & tablet) hem manuel Tam Ekran tuşunda `onFullscreenChange(true)` ile `NavigationRail`/sistem çubuklarını gizler, `clipToBounds()` + matematiksel `16:9` aspect-fit kullanır ve dikeyde `WindowInsets(0)` + `DarkStatusBarIconsEffect` ile sıfır beyaz şerit garanti eder.

---

## 14. KRİTİK HATA #14: Flicks'te `WebView`'in Pager İçinde Sökülüp Duraklatılması, `settledPage` Gecikmesi, 0 ms Spinner Flaşı ve Ağ-Duyarsız 2D Önbellek Darlığı (`T-35`)

- **Ne Oldu?** Gerçek telefonda `Flicks` sekmesinde sağa-sola Story ve aşağı-yukarı Reels geçişleri önbelleğe alınmamış gibi yavaş hissettiriyor ve her geçişte yükleme ekranına düşüyordu.
- **Kök Nedenler:**
  1. `persistentWebView(webViewEpoch)` iç `HorizontalPager` hücresinde yalnızca `(isSettledPattern && isSettledClip)` iken monte ediliyordu → her kaydırma başladığı anda Compose `AndroidView`'i ağaçtan söküp `parkRetainedWebView` çağırıyor, Chromium tüm slotları ve zamanlayıcıları duraklatıyor, kaydırma bitince yeniden bağlayıp ısıtmayı sıfırdan başlatıyordu. Ayrıca `key(uiState.streamRevision)` de `WebView`'i sarıyordu.
  2. Dikey ve yatay sayfa teslimleri `settledPage` (animasyon tamamen bitene dek +250–350 ms gecikme) üzerinden yapılıyordu.
  3. `ReelPosterCurtain` `isLoading` anında `0 ms` gecikmesiz dönen `CircularProgressIndicator` gösteriyor ve `fadeIn(140 ms)` / `fadeOut(180 ms)` geçişiyle sıcak değişimlerde bile yükleme ekranı flaşı üretiyordu.
  4. `#player-deck` sabit `3` slot / `1` sıcak bekleme + `700/500 ms` bekleme ile çalışıyor ve `(P+1, C+1)` (sonraki kalıbın 2. videosu) pencere önceliğinde yoktu; internet hızı veya Veri Tasarrufu da dikkate alınmıyordu.
- **Kalıcı Çözüm & Yasak (Testle Kilitli — Asla Bozma):**
  - **Layer 0 Kalıcı Oynatıcı (`ContextChainPlayerScreen.kt`):** `persistentWebView(webViewEpoch)` **HER ZAMAN `Layer 0`'da, `key(uiState.streamRevision)`, `VerticalPager` ve `HorizontalPager` DIŞINDA tek kez** yaşar. Yatay Story, dikey Reels, Sıralı/Karışık değişimi veya Kalıp seçimi sırasında Chromium **asla sökülmez veya duraklatılmaz** (`Layer 1` kartları sürükleme sırasında tam ekran opak kapak görevi görür, sabitlenip oynatım başlayınca yalnızca `16:9` pencerede şeffaflaşır).
  - **Erken `currentPage` Teslimi & 450 ms Gecikmeli Spinner:** Dikey ve yatay pager değişimleri `settledPage` yerine **`currentPage`** ile 250–350 ms erken ateşlenir; `ReelPosterCurtain` yalnızca `LOADING_SPINNER_DEBOUNCE_MS = 450L` sonrasında (gerçek soğuk ağ beklemesinde) spinner gösterir ve `enter = EnterTransition.None` + `exit = fadeOut(tween(90))` uygular.
  - **Ağ-Uyarlamalı Çok-Slot Bütçesi & 12-Hedefli 2D Graf (`NetworkConnectivityMonitor.kt`, `YouTubeScenePlayer.kt`, `YouTubeIFrameHtmlBuilder.kt`, `ContextChainViewModel.kt`):**
    - `NetworkQualityTier` (`HIGH` / `BALANCED` / `DATA_SAVER` / `OFFLINE`) canlı `window.sceneLineSetDeckBudget(...)` ile HTML yenilemeden bütçeyi ölçekler (`HIGH` + `≥5 GB` RAM → `5 slot / 3 sıcak`, `180/140 ms`; `BALANCED` → `4 / 2`, `280/220 ms`; `DATA_SAVER` → `2 / 1`, `550/450 ms`). **Kural #8 dokunulmazdır:** emülatör, `<3.5 GB` RAM, `OFFLINE` veya tek bir `onRenderProcessGone` sonrası her zaman **`SAFE (1 / 0)`** + tekil seri `warmingSlotId` + `LAYER_TYPE_NONE` + sıfır `will-change: opacity` korunur.
    - 12-hedefli 2D öncelik sırası: `#1 (P, C+1)`, `#2 (P+1, nextClip)`, `#3 (P, C+2)`, **`#4 (P+1, nextClip+1)`**, `#5 (P, C-1)`, `#6 (P-1, prevClip)`, **`#7 (P+1, nextClip+2)`**, `#8 (P+2, next2Clip)`… Böylece aşağı kaydırıp sonraki kalıba geçildiği anda sağa/sola 1–2 Story geçişi de önceden hazır olur.
    - `SceneNavigation` açılıştan `1.6 sn` sonra sıfır-WebView `prewarmCatalogSilently()` ile Flicks kataloğunu ve ilk 2D poster/NLP kümesini sessizce ısıtır.
  - **Otomatik Regresyon Kilidi:** `PerformanceGuardrailRobolectricTest` (`flicksPlayerUsesLayer0ZeroDetachCurrentPageAndDebouncedSpinner`, `deckBudgetScalesWithNetworkQualityAndPreservesRule8SafeFallback`), `ContextChainRobolectricTest` ve `YouTubePolicyUnitTest` bu kurallardan herhangi biri bozulursa derlemeyi kırar.

---

## 15. KRİTİK HATA #15: `oEmbed 200` Yanılgısı (`Error 150`), `watchUrl` `/shorts/` Ezilmesi ve `reportError()` Reaktif Yarış Durumu (`T-40`)

- **Ne Oldu?**
  1. Kullanıcının gerçek cihaz ekran görüntüsünde `EDicZrBgB_M` (`@harrypotter` kanalı) **`Gömülü oynatma kısıtlı (Hata 150)`** hatası verdi: video `oEmbed HTTP 200` dönse bile Android WebView gömülü oynatmasını kısıtlayabiliyor veya katalogdaki bazı eski videolar sonradan `UNPLAYABLE` hâle gelebiliyordu.
  2. `YouTubeCatalogRepository.toDomainOrNull()` satır 660 `entity.watchUrl` içindeki `/shorts/` bilgisini yok sayıp her satırı `/watch?v=...` olarak yeniden kurduğu için `YouTubeReferenceClip.isVerticalShort` çalışma zamanında `false` dönme riski taşıyordu (Robolectric testiyle yakalandı).
  3. `YouTubeScenePlayer.reportError()` önce `_lastError.value = error`, sonra `_state.update { ERROR }` yaptığı için `observeEmbedRestrictedAutoSkip()` reaktif olarak `prepare(...)` (`LOADING`) çağırdığında hemen ardından gelen `_state.update` `LOADING`'i tekrar `ERROR` ile ezebiliyordu (Robolectric testiyle yakalandı).
- **Kalıcı Çözüm & Yasak:**
  - Yeni video/Shorts eklerken yalnızca `oEmbed 200` yetmez; **`/embed/<videoId>` `previewPlayabilityStatus == OK` & `playableInEmbed == True`** doğrulanır ve `@harrypotter` gibi Android WebView gömme kısıtı koyan kanalların yasaklı ID'leri (`EDicZrBgB_M` vb.) katalogdan temiz tutulur.
  - Çalışma zamanında da `ContextChainViewModel.observeEmbedRestrictedAutoSkip()` `Error 150/101/100` geldiğinde bozuk `videoId`'yi karantinaya alıp kullanıcıyı kilitlemeden anında yedek sahneye/sonraki klibe geçer (`YouTubeScenePlayer.reportError()` her zaman önce `_state`, sonra `_lastError` günceller).
  - `YouTubeCatalogRepository.toDomainOrNull()` `/shorts/` URL'lerini `YouTubeUrlValidator.buildExternalShortsUrl(videoId)` ile korur; `YouTubeIntegrationRobolectricTest` ve `ContextChainRobolectricTest` tüm bu kuralları kilitler.

---

## 16. KRİTİK HATA #16: `Sahne Testi` Şık Uzunluğu Yanlılığı, Kesit Sonu Siyah Kutu / 0.1 sn Bitiş, 60 Hz JS Seek & 10 Hz Recomposition, Açık Tema Hero Kontrastı ve Odak Kilidi (`T-43`)

- **Ne Oldu?** Kapsamlı hata denetiminde `Sahne Testi` (`T-42`), `YouTubeScenePlayer`/`YouTubeIFrameHtmlBuilder`, `SceneNavigation` ve `Anasayfa` (`T-41`) üzerinde gerçek kullanıcı deneyimini bozan 20 ayrı hata tespit edildi:
  1. **Quiz Uzunluk Yanlılığı & Klip Zamanlaması:** 42 sahnenin 42'sinde (%100) doğru Türkçe şık en uzun seçenekti; 9 sahnede `endSeconds` son cümlenin `endMs` değerinden önce/sıfır payda kesiliyor, 5 sahnede `5.8–12.3 sn` sessiz boşluk bulunuyordu.
  2. **Oynatma, Köprü & Siyah Ekran Hataları:** Kesit bittikten sonra Play'e basınca `window.sceneLinePlay()` son noktada oynatıp `0.1 sn`'de tekrar bitiriyordu; köprü hazır olmadan basılan `Sessiz` durumu kayboluyordu; duraklatma/bitişte poster perdesi kalkıp `#0B1018` boş siyah kutu gösteriyordu; scrubber parmak sürüklerken saniyede 60 kez `seekTo` JS çağrısı fırlatıyordu; hata ekranında yalnızca `"Tekrar Dene"` vardı ve `840.dp` ekran dönüşünde WebView yok edilip yeniden yükleniyordu.
  3. **Durum, Performans & Gezinme Hataları:** `ComprehensionViewModel.loadCatalog()` DataStore yüklenmeden önce ilk sahneyi sabit seçtiği için geri dönen kullanıcı hep 1. sahneden başlıyordu; `10 Hz` konum akışı video kartı ve cevap sonrası transkripti saniyede 10 kez yeniden oluşturuyordu; boş Kategori+CEFR kombinasyonu filtre durumunu listeden koparıyordu; cevap sonrası transkript cümleleri `onWordTap` yüzünden `T-25` zıplama kuralını bozuyordu; `Anasayfa`'dan `Flicks` açılınca önceki dikey-Short odak modundan çıkılmıyordu; `ComprehensionViewModel` her girişte yeniden oluşturulup WebView'i soğuk açıyordu.
  4. **Düzen & Açık Tema Kontrastı:** 360dp telefonda 5'li dinleme kontrol çubuğu etiketleri kırpıyor, kalıcı üst scrim oyuncuların yüzünü örtüyor, Açık Temada `HomeHeroBillboard` alt geçişi beyaz arka plana eriyerek beyaz başlığı okunmaz kılıyor ve sistem durum çubuğu ikonları koyu hero üstünde siyah kalıyordu.
- **Kalıcı Çözüm & Yasak (Testle Kilitli):**
  - `build_comprehension_pack.py` ve `ComprehensionRobolectricTest`: doğru şık en uzun/en kısa oranı `<= %45`, şık uzunluk farkı `<= 28` karakter, `endSeconds * 1000 >= lastCue.endMs + 300 ms`, cümleler arası boşluk `<= 5.0 sn` üretimde ve testte zorunludur.
  - `YouTubeIFrameHtmlBuilder.sceneLinePlay()` ve `YouTubeScenePlayer`: `ENDED` / `segEndSec - 0.35` sınırında Play otomatik olarak `segStartSec`'ten başlatır; `pendingMuted` + `pendingSpeed` köprü açılışında birlikte uygulanır.
  - `ComprehensionViewModel` / `ComprehensionComponents` / `ComprehensionScreen`: DataStore `first()` ile ilk çözülmemiş sahneden devam edilir; `activeCueOrdinal` `10 Hz` tikleri video/kanıt ağaçlarından yalıtır; scrubber sürüklemesi yalnızca bırakınca (`onDragEnd`) tek sefer seek eder; poster perdesi oynatım durunca siyah kutuyu örter; hata ekranında `Sonraki Sahne` bulunur; `movableContentOf` WebView'i rotasyonda korur; `SceneNavigation` `ComprehensionViewModel`'i Activity kapsamında sıcak tutar ve `Anasayfa → Flicks` geçişinde `exitCustomFocusStream()` çağırır.
  - `HomeComponents` / `HomeScreen`: Hero alt scrim'i `SceneTheme.colors.videoStageBackdrop`'a sabitlenir ve koyu hero görünürken durum çubuğu ikonları Açık Temada da beyaz korunur.
