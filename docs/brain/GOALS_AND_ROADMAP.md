# Hedefler ve Yol Haritası (`GOALS_AND_ROADMAP.md`)

---

## 1. Tamamlanan Kilometre Taşları

- [x] **A0–A7 Temel Uygulama Mimarisi:** Native Android (Kotlin + Jetpack Compose + Material 3 + Media3 + Room v3 + DataStore + 9.452 kayıtlık çevrimdışı İngilizce-Türkçe sözlük + FSRS-6 + Gölgeleme Stüdyosu + R8 + ART Baseline & Startup Profile).
- [x] **%100 İngilizce + Türkçe Altyazılı Çevrimiçi Sıralı + Rastgele YouTube "Sahne Akışı" (`FeedRoute`, `T-23` → `T-29`) — 448 Sahne / 1.315 Gerçek Senkron Replik / 0 Altyazısız Sahne (`A1 → C2`):**
  - Altyazısız (`REFERENCE_ONLY_NO_TRANSCRIPT`) tüm 468 sahne temizlendi; 7 açık/CC0/Public Domain film ve animasyondaki 148 sahnenin üzerine `T-27` ile **100 yeni A1**, `T-28` ile **100 yeni A2** ve `T-29` ile **100 yeni 6–14 sn (ort. 10,17 sn) B1 kesiti** (`59` video — **56'sı yepyeni!**; Fidias, TEDx Talks, *The Bat (1959)*, Age of Empires IV, The Tor Project, Wikipedia in Education, engineerguy, ESO, Aarhus Universitet, 46 yeni TED-Ed) eklendi (`448` toplam sahne, `198` benzersiz video, `1.315` replik, `1.230` odak kelime; `A1: 117, A2: 136, B1: 161 [100 yeni + 61 temel], B2: 25, C1: 5, C2: 4`).
  - Önceden paketlenmiş Room/SQLite kataloğu **`sceneline_catalog.v5.db`** (`1,679,360 B`) sürümüne yükseltilerek mevcut telefonlardaki eski `sceneline_catalog_v1.db`–`v4.db` önbelleklerinin otomatik temizlenmesi garanti altına alındı; `tools/content/build_catalog_db.py` ve Robolectric testleri `0` altyazısız sahne kapısını kalıcı olarak korur.
  - O(1) indeksli seviye/ID geçişleri, kuyruk içi anlık FTS4 arama, `±5` komşu + ön-ısıtmalı `Rastgele` (`Shuffle`) çok-slotlu uyarlanabilir YouTube destesi (`3/1` standart + `1/0` güvenli mod), kelime dokunuşu → 9.452 kayıtlık çevrimdışı sözlük & Room/FSRS kaydı.
- [x] **İstisnasız Birleşik Sinema Oynatıcısı (`SceneCinemaViewport` — Çevrimiçi + Çevrimdışı), Kusursuz Tam Ekran & 3 sn "Sıradaki Sahne" (`T-13`, `T-14`, `T-16`, `T-17`, `T-25`):**
  - `YouTubeFeedScreen`, çevrimdışı `PlayerScreen` (`Media3`) ve çevrimiçi `YouTubeStudyScreen` istisnasız aynı birleşik `SceneCinemaViewport` + `CinemaPlayerSettingsSheet` + `YouTubeSubtitlesSheet` + kesintisiz yatay tam ekran deneyimini kullanır.
  - 3 sn iptal edilebilir "Sıradaki Sahne" geri sayımı (`UpNextCountdownCard`), `KeepScreenOnEffect`, yerel `windowInsetsPadding` çentik/cutout koruması, odak/alt sayfa sonrası otomatik sistem çubuğu gizleme, kilitli Geri tuşu koruması, sol parlaklık / sağ ses dikey kaydırma jestleri, basılı tutarak `1.5×` geçici hızlandırma, sürüklerken canlı cümle önizlemesi, altyazı kartına tıklayınca anında hedef repliğe zıplama (yer imi ikonu kaldırıldı) ve tam ekran sahne kuyruğu.
- [x] **Gerçek Cihaz WebView Bağlantı ve Dayanıklılık Çözümü:** Bellek içi HTTPS `https://com.aistudio.sceneline.kxmrqv/player.html` servisi, `google.com.tr` bölgesel alan adı desteği, `View.LAYER_TYPE_NONE`, uyarlanabilir bellek-güvenli deste (`3/1` + emülatör/düşük-RAM/`onRenderProcessGone` sonrası kalıcı `1/0` güvenli mod), `webViewEpoch` otomatik WebView kurtarma ve doğrudan `WebViewClient` regresyon testleri.
- [x] **Kalıcı İkinci Beyin Hafıza Sistemi (`MASTER.md` + `ISTEMEDIKLERIM.md` + 6 Çekirdek Beyin Dosyası):** `MASTER.md`, zorunlu kırmızı çizgiler veto listesi **`ISTEMEDIKLERIM.md`** (%100 EN+TR altyazı kırmızı çizgisi dâhil), `AGENTS.md` Bölüm 0 ve `docs/brain/` altındaki 6 uzman dosya.
- [x] **Netflix / Prime Video / Vidstack Kalitesinde Sinema Oynatıcısı:**
  - Sağ üst cam butonlar: Tam Ekran, Altyazı Seçenekleri (EN+TR / EN / Kapalı + boyut + arka plan), Diğer Ayarlar (`⋮` → HD Kalite [çevrimiçi], Hız `0.5x–1.5x`, Ses/Sessiz, Döngü, Oto-Geçiş [akış], Ekran Kilidi) + tam ekranda `Rastgele`.
  - Ortada **Önceki Replik / Oynat-Duraklat / Sonraki Replik** + çift dokunma ile atlama; sol altta temiz başlık + bilgi; sağ altta **%100 göreceli kesit zamanlayıcısı (`0:00 / 0:11`)**; en altta her zaman hafif şeffaf cümle işaretli ince sinema zaman çubuğu ve tertemiz `showControls = false` sahne geçişi.
- [x] **3.1 Saniyelik Sakin Sinematik Açılış, "Bana Doğru Büyüyen" Geçiş ve Sıfır-Takılma İlk Açılış Isıtması (`T-09` → `T-19` → `T-24`):**
  - Sıfır flaşlı Android SplashScreen devri, `3.100 ms` sakin açılış + `1.0x → 2.45x` kullanıcıya doğru büyüyen geçiş (`reducedMotion = 280 ms`, sıfır titreşim, alt slogan yok).
  - `SceneLineApplication.onCreate()` anında `Dispatchers.IO` üzerinde DNS + Chromium `WebViewFactory` + ilk Room katalog penceresi (`±5`) + ilk 6 sahne HD poster ön-ısıtması; `canMountWebView` koruması.
- [x] **10.000+ Sahne İçin İndeksli Yerel Room/SQLite Kataloğu, FTS4 Arama, Karışık Keşfet ve Sabit-RAM Sayfalı Listeleme (`T-20` → `T-29`):**
  - Önceden paketlenmiş `SceneCatalogDatabase` (`sceneline_catalog.v5.db`, `1,679,360 B`, exported Room şeması `1.json`, `fallbackToDestructiveMigration` yok, kompozit indeksler + `@Fts4(unicode61)` tam metin arama) ile sabit-RAM `±5` kayan pencere + `48` LRU + 40'ar satırlık sayfalı kuyruk + tohumlu-rastgele çevrimiçi/çevrimdışı karışık Keşfet akışı (10.000 sahnelik SQLite stres testiyle doğrulanmış).
- [x] **Gerçek Cihaz Hız Yeniden Mimarisi, Geçiş Zırhı ve Derin Araştırma Temelli Optimizasyon (`T-21` + `T-22` + `T-24` — 104/104 Test, 0 Uyarı, R8 DEX Layout Optimization & ART Yeşil):**
  - **R8 DEX Layout Optimization (`baselineProfiles/startup-prof.txt`):** Birincil `classes.dex` yalnızca **155 KB** soğuk başlangıç sıcak koduna paketlendi (`classes2.dex = 4.5 MB` ikincil kod).
  - **Compose Compiler Metrics & Draw-Fazı Mükemmelleştirmesi:** 0 `Modifier.composed` (`windowInsetsPadding`), `Modifier.drawWithCache` (ışık darbesi, geri sayım halkası, parlaklık/ses çubuğu), 0-recomposition `ScenePosterCurtain`, sabit HUD scrim/kenarlıklar, ilkel `selectedTabIndex: Int` alt bar, 7-öğeli `Row(horizontalScroll)` CEFR şeridi, `SnappyPressScaleNode` (`ModifierNodeElement`), genişletilmiş `compose_compiler_config.conf` ve 3 SQLite veritabanında `SqliteTurboPragmas`.
  - **WebView & Poster Hızlandırması:** `<link rel="preload" href="https://www.youtube.com/iframe_api" as="script" crossorigin />`, `youtubei.googleapis.com` `preconnect`, `contain: strict` (Kural #8 gereği sıfır `will-change: opacity`), hızlandırılmış bekleme ön-ısıtma/gösterim zamanlamaları (`700/500/185/95 ms`), `BufferedInputStream` + `BitmapFactory.decodeStream` akışlı poster çözümü ve `Log.i` release temizliği.
- [x] **"Kalıplar" (Aynı Kelimeyi / Kalıbı Farklı Sahnelerde Duy — Context Chain) & "Bugün" Sekmesinin Kaldırılması (`T-30` — 107/107 Test, 0 Uyarı):**
  - "Bugün" (`Today`) sekmesi tamamen kaldırıldı; alt gezinmeye ölçeklenebilir **`Kalıplar`** (`ContextChainRoute`) sekmesi eklendi.
  - Her biri `4–9` farklı doğrulanmış YouTube videosunda geçen **10 gündelik İngilizce kalıp** + 448 sahnenin tamamında anlık canlı arama; tam replik saniyesine atlama, altyazıda yumuşak kehribar kalıp vurgusu, `±5` komşu konuşmacı ön-yüklemesi, çıkıp geri girildiğinde anında açılan zincir/indeks/poster/NLP + sıcak WebView önbelleği ve tüm oynatıcılardaki sözlük alt sayfasından **`Diğer sahnelerde duy (N sahne)`** tek dokunuş bağlantısı.
- [x] **50 Kalıplı 2D `Flicks`, 999 Sahnelik Mega Film/Dizi/Animasyon & 78 Dikey `9:16` Shorts Kataloğu (`sceneline_catalog.v11.db`) ve Sade Netflix Tarzı `Anasayfa` (`T-31` → `T-41` — 116/116 Test, 0 Uyarı):**
  - 50 kalıplı Story × Reels 2D `Flicks` (`Layer 0` sıfır-sökme hız kilidi, ağ-uyarlamalı çok-slot deste, video içi doğal sinema altyazıları, Hata 150 otomatik kurtarma) + soğuk açılışta sıfır otomatik video ile sade `Anasayfa` (`HomeRoute`).
- [x] **Çok Cümleli Sinema Dinleme Anlama Testi — `Sahne Testi` (`T-42` — 121/121 Test, 0 Uyarı):**
  - 42 canlı-gömülebilir popüler Film (`14`), Dizi (`14`) ve Çizgi Film (`14`) sahnesi (`3–5` cümle, `A2`–`C1`, `comprehension_challenges.v1.json`) ile kör dinleme → 3 şıklı Türkçe anlama değerlendirmesi → DataStore seri/başarı kalıcılığı → cevap sonrası senkron EN+TR kanıt transkripti & çevrimdışı sözlük + `Anasayfa` Hızlı Mod ve yatay şerit entegrasyonu.

---

## 2. Sıradaki Aşamalar ve Kaydedilen Özgün Ürün Fikirleri Havuzu (Kullanıcı Talimatıyla Başlatılacak)

### Aktif Sonraki Adımlar
1. **Fiziksel Cihazda Canlı Doğrulama & İnce Ayar:**
   - Güncel APK'nın telefona kurulup `Kalıplar` sekmesinin video geçiş/önbellek hızı, `sceneline_catalog.v5.db` 448 sahnesinde EN+TR altyazı senkronu, karışık Keşfet akışı, altyazı kartı zıplaması ve `155 KB` startup DEX hızlandırmalarının canlı doğrulanması.
2. **Kalıplar Kataloğunu Büyütme (Kullanıcı İstediğinde):**
   - `ContextChainCatalog.featuredPatterns` veri yapısını ve `sceneline_catalog` içindeki %100 EN+TR altyazılı sahne havuzunu `50 → 500+` gündelik İngilizce kalıba genişletmek (arayüz değişikliği gerekmeden).
3. **İsteğe Bağlı Yeni %100 EN+TR Altyazılı Sahne Ekleme (B2/C1/C2):**
   - Yalnızca gerçek, doğrulanmış EN+TR zaman kodlu altyazısı olan açık/izinli yeni kaynaklardan (`tools/content/build_a1_curated_100.py` + `build_a2_curated_100.py` + `build_b1_curated_100.py` + `build_catalog_db.py` boru hattıyla) ileri seviyeleri genişletmek.

### Gelecek Özgün Öğrenme Fikirleri Havuzu (`T-30` Beyin Fırtınasından Kaydedilen 7 Fikir)
1. **Önce Kulakla Dinle (Kör Dinleme Modu):** Sahne ilk açıldığında altyazı 3 saniye gizli/bulanık başlar; kullanıcı alttaki tek `Anladım` veya `Kaçırdım → 0.80× Tekrar` seçimiyle pasif izlemekten aktif kulak eğitimine geçer (gerçek kör-anlama oranıyla).
2. **Sokak Kısaltmaları & Yutmalar X-Ray'i ("Kitapta Böyle, Gerçekte Böyle"):** Gerçek konuşmalardaki `going to → gonna`, `want to → wanna`, `kind of → kinda`, `did you → didja`, `get out of here` gibi ses yutmalarını ve deyimsel fiilleri otomatik işaretleyip tek dokunuşta *"neden böyle duyuldu?"* mini kartını gösterir.
3. **Video Hafızalı FSRS Tekrar Kartı:** Tekrar sekmesinde düz metin kartları yerine kelimenin ilk öğrenildiği gerçek sahnenin karesi + o 4 saniyelik repliği otomatik çalan görsel/işitsel hafıza kartları.
4. **Tek Cümle "Hız Merdiveni" (`0.75× → 0.90× → 1.0×`):** Bir repliğe uzun basıldığında veya tek tuşla o cümleyi sırayla yavaş, orta ve doğal hızda 3 tur otomatik döndüren kulak açma modu.
5. **4 Saniyelik "Eksik Kelimeyi Yakala" (Mikro Dinleme Diktesi):** Sahne bitiminde anahtar cümlenin tek kritik kelimesini gizleyip 3 saniyede duyulanı seçtiren veya yazdıran hızlı mini meydan okuma.
6. **"Aktör vs. Ben" Yan Yana Ses Karşılaştırması (Sahte Puansız):** Mevcut Gölgeleme Stüdyosunda tek tuşla 3 sn aktörün orijinal cümlesi + hemen ardından kullanıcının kendi ses kaydını sırayla çalarak vurgu/ritim farkını kulağa doğrudan duyurmak.
7. **Kişisel Zayıf Nokta Hafızası & "2 Dakikalık Hazır Paket" Akışları:** Kullanıcının en sık geri sardığı veya kaçırdığı kalıp/aksan/konuşma hızı bölgelerinden otomatik oluşturulan 2 dakikalık tematik mini akışlar (ör. *Günlük Tepkiler*, *Hızlı Bağlaçlar*, *Bilim & Hikâye*).



