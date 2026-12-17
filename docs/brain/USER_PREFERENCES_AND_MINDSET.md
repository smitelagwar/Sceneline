# Kullanıcı Tercihleri, Mantığı ve Kalite Anlayışı (`USER_PREFERENCES_AND_MINDSET.md`)

Bu dosya, kullanıcının tüm konuşmalar boyunca ortaya koyduğu ürün vizyonunu, tasarım zevkini, öğrenme mantığını ve mühendislik kalite beklentilerini kalıcı olarak saklar.

---

## 1. Temel Ürün Vizyonu (Kullanıcının Kafası Nasıl Çalışıyor?)

- **Sahne Odaklı Gerçek İngilizce Öğrenme:** Kullanıcı, yapay/kitap İngilizcesi yerine **gerçek hayattan koparılmış kısa film, dizi, animasyon, oyun, belgesel, YouTuber ve Shorts kesitleriyle** (A1 temel kelimelerden başlayarak ileri düzeye kadar) doğal İngilizce öğrenilen bir deneyim istiyor.
- **Netflix Tarzı Sade `Anasayfa` ve İsteğe Bağlı Oynatma (`T-41`):** Kullanıcı uygulama açıldığında doğrudan otomatik video başlamasını **istemiyor**. Açılışta Netflix gibi görsel odaklı, gereksiz yazılardan ve detaylardan arınmış sade bir **`Anasayfa`** (`Hero`, hızlı mod şeridi, `Dikey Flicks`, `Kalıplar`, `Filmler`, `Diziler`, `Animasyon`, `Seviyeler`, `Çevrimdışı`) görmek; hangi sahneye, kalıba veya moda (`Flicks` / `Sahne Akışı`) dokunursa videonun ancak o zaman kesintisiz başlamasını istiyor.
- **Kendi Uygulaması Hissi (Milyonlara Hizmet Eden Oynatıcı Standardı):**
  - Kullanıcı, YouTube'un gömülü oynatıcı çubuğunu, YouTube oynat/duraklat tuşlarını ve YouTube'un kendi altyazılarını görmek **istemiyor**.
  - Arayüzün **Netflix, Prime Video veya Vidstack Web & Mobile** kalitesinde, cam efektli, minimal, modern ve eksiksiz olmasını istiyor.
  - **Örnek Referans Görsel (`public/assets/aistudio/image_b674c8ac.png`):**
    - Sağ üstte 3 yuvarlak cam ikon: **Tam Ekran**, **Altyazı Seçenekleri**, **Diğer Ayarlar (`⋮`)**.
    - Ortada 3 yuvarlak cam kontrol: Klasik `-15 sn` / `+15 sn` yerine **Önceki Replik (`Önceki Cümle`)**, ortada büyük **Oynat/Duraklat**, sağda **Sonraki Replik (`Sonraki Cümle`)**.
    - Sol altta temiz **Başlık** ve hemen altında ikincil bilgi satırı (seviye, aksan, replik sırası, HD rozeti).
    - Sağ altta temiz **göreceli süre** (`0:03 / 0:11`).
    - En altta uçtan uca **ultra ince, modern zaman çubuğu** (replik başlangıç işaretleriyle).
- **Tek Bağımsız Video İllüzyonu (Göreceli Zaman Kuralı):**
  - YouTube videosundan alınan bir kesit asıl videoda `23:56` – `24:07` arasında olsa bile kullanıcı **kesinlikle `23:56` görmek istemiyor**.
  - Kesit 11 saniye ise hem oynatıcı zamanlayıcısı hem alt transkript zamanları **`0:00`'dan başlayıp `0:11`'e kadar** saymalı; sanki tek başına 11 saniyelik bağımsız bir videoymuş gibi hissettirmeli.
- **Video İçi Doğal Altyazı:**
  - YouTube'un kendi altyazısı (`cc`) kapalı olmalı.
  - Bizim senkronize EN + TR (veya yalnızca EN / Kapalı) altyazılarımız **doğrudan videonun içinde**, doğal sinema konumunda görünmeli; üstüne basılan herhangi bir İngilizce kelime sözlüğü açabilmeli.
- **Kesintisiz Tam Ekran:**
  - Tam ekrana geçince video **asla baştan yüklenmemeli**, yatay tam ekranda sistem çubukları ve alt menü gizlenmeli, Geri tuşuyla kaldığı saniyeden çıkılmalı.
- **Sinematik ve Çevik Açılış Estetiği (`T-09` → `T-44`):**
  - Kullanıcıya ağır veya hantal hissettirmeden **1.85 saniyelik** dengeli, pürüzsüz açılış koreografisi tercih ediliyor (`reducedMotion` açıkken `200 ms` sade solma, hazır-kapı üst sınırı `650 ms`).
  - Açılış sahnesinde yalnızca **geometrik SceneLine logosu + yumuşak çift tonlu ışık halesi + temiz `SceneLine` yazısı** yer alır (alt slogan yok, **titreşim/haptic yok**).
  - Logo tam olarak yerleştikten ve kullanıcıya netçe göründükten sonra **kullanıcıya doğru büyüyerek (`1.0x → 2.45x`)** ekranın içinden geçer gibi saydamlaşır ve alttaki zaten ısınmış `Anasayfa` öne yaklaşarak (`0.95x → 1.0x`) belirir.
  - Bu açılış süresi boyunca ilk yükleme işleri (`Anasayfa` vitrini, `Sahne Testi` kataloğu, ilk 14 HD poster, DNS ön-çözümleme ve Chromium WebView sağlayıcı ön-yüklemesi) arka planda sessizce biter; perde açıldığında spinner veya ilk-açılış takılması olmadan doğrudan yüksek hız hissi verilir.
- **Uygulama İçi Çok Hızlı, GPU-Akıcı ve Dokunsal Geçişler (`T-44`, Sıfır Ağırlık Hissi):**
  - Kullanıcı uygulamanın her köşesinde (açılış, sekme geçişleri, `Anasayfa` paralaks/poster yükleme, `Flicks`, `Sahne Testi`, `Keşfet`, `Kütüphane`) **hızlı tepki, keskin milisaniye süreleri, 120 Hz çizim-fazlı ilerleme çubukları, dokunsal yay fiziği ve sıfır gereksiz recomposition** istiyor; hantal/yavaş animasyonları veya bekleme hissini kesinlikle istemiyor.
  - WebView içeren rotalarda her zaman sıfır-titreme saf GPU saydam geçiş (`hostsLiveWebView()`), WebView dışı rotalarda ince derinlik ölçek/kayma geçişi, alt gezinmede yaylı aktif ikon tepkisi, doğru/yanlış cevaplarda anlık mikro-geri bildirim ve aynı akışta kesitler arası anlık `seekTo` + ön-ısıtma kalıcı UX standardıdır.
- **İstisnasız Tek Birleşik Sinema Oynatıcısı & Radikal Sadelik (T-11 / T-12 / T-13):**
  - Çevrimiçi (`Sahne Akışı`, `YouTubeStudyScreen`) ve çevrimdışı (`PlayerScreen`) istisnasız **her video** aynı birleşik `SceneCinemaViewport` sinema oynatıcısında açılır; kullanıcı hangi sekmeden video açarsa açsın birebir aynı modern kontrolleri, en alttaki hafif şeffaf cümle işaretli çubuğu, video içi dokunulabilir EN+TR altyazıyı, kesintisiz tam ekranı ve ekran kilidini görür.
  - Çevrimiçi `Sahne Akışı` her zaman kanıtlanmış doğrudan YouTube IFrame Player API (`HardenedWebViewHost` + `YouTubeScenePlayer`, `±5` komşu + ön-ısıtmalı rastgele sahne ön-yüklemesi) ile çalışır; çevrimdışı sahneler `Media3ScenePlayer` (`PlayerView(useController = false)`) ile çalışır.
  - Sonraki/önceki/rastgele sahneye geçildiğinde duraklatma veya ayar düğmeleri kendiliğinden ekrana basılmaz; video karesi tertemiz başlar (yalnızca kullanıcı videoya dokunduğunda HUD açılır).
  - **Sadelik ve Anlaşılırlık:** Ekranlarda gereksiz açıklama satırları, çift aktif replik kartları, ham YouTube ofset düğmeleri veya dikkat dağıtıcı kalabalık rozetler tutulmaz; her eleman net, temiz ve tek bakışta anlaşılır olur.
  - **Akıllı Rastgele (`Rastgele`) Gezinme:** Kullanıcı hem portre kontrol çubuğunda hem yatay tam ekran üst çubuğunda tek dokunuşla tekrarlamayan ve önceden tamponlanmış rastgele sahnelere zıplayabilmelidir.
  - **Altyazı Kartlarında Temiz Repliğe Atlama (`T-25`):** Videonun altındaki üst üste dizilen altyazı kartlarının sağında yer imi (bookmark) ikonu bulunmaz; kartın herhangi bir yerine tek dokunulduğunda video anında o repliğin söylendiği zamana atlayıp oynar (kelime anlamı bakma ise video içindeki sinema altyazısından dokunarak çalışır).
  - **Keşfet'te Karışık ve Rastgele Özgür Seçim (`T-26`):** Keşfet sekmesi çevrimiçi ve çevrimdışı videoları ayrı sekmelere saklamadan doğrudan tek bir **rastgele karışık akışta** sunar; isteyen kullanıcı `Karıştır` ile akışı anında yenileyip beğendiği herhangi bir sahneye tek dokunuşla başlayabilir (çevrimiçi kartlarda "YouTube" etiketi ve ham zaman damgası gösterilmez; gerçek sahne küçük resmi ve temiz süre yer alır).
  - **Flicks — 2D Instagram Story × Reels × YouTube Tam Ekran Sinema, Doğal Video İçi Altyazı, Dikey `9:16` Shorts & Anlık Ağ-Uyarlamalı Geçiş (`T-30` → `T-40`):** Kullanıcının gereksiz bulduğu "Bugün" sekmesi kalıcı olarak kaldırılmıştır; yerine her biri `5/5` benzersiz kaynak ailesinden oluşan **50 küratörlü kalıbı** (popüler gişe filmleri, efsane diziler, çizgi filmler, animasyonlar ve dikey `9:16` YouTube Shorts) yatayda Instagram Story, dikeyde Instagram Reels olarak sunan ve özgün kinetik kısa-video simgesine sahip **`Flicks`** sekmesi gelir. Altyazılar ekranın en altında videodan kopuk değil, YouTube/Netflix doğallığıyla doğrudan video alt çerçevesinin içine/alt üçte birine yerleşir; dikey `9:16` Shorts klipleri sıfır iframe yenilemesiyle tam boy dikey sinema modunda oynar; kısıtlı (`Error 150`/`101`/`100`) videolar anında karantinaya alınıp otomatik yedek sahneye atlar. Ekranda yalnızca 3 temel tuş (`Tekrarla`, `Tam Ekran`, `Ayarlar`) bulunur; basılı tutarak TikTok tarzı **`2× Hızlı`** oynatma açılır ve `T-35` hız kilidi (Layer 0 sıfır-sökme, `currentPage`, `450 ms` debounce, ağ-uyarlamalı `DeckBudget` + Kural #8 `SAFE 1/0`) kalıcı olarak korunur.

---

## 2. İçerik ve Katalog Mantığı

- **İstisnasız %100 İngilizce + Türkçe Altyazı Kuralı (`T-23`, Kesin Kırmızı Çizgi):** Uygulamada açılan **her sahne** gerçek, milisaniye senkronlu İngilizce ve Türkçe altyazıya sahip olmalıdır. Altyazısız video/sahne kesinlikle yayınlanmaz; sahte veya uydurma altyazı da yazılmaz.
- **Çok Geniş ve Çeşitli Kaynaklar + Dikey `9:16` Shorts:** Yalnız tek bir film/stüdyo değil; *The Lord of the Rings*, *Harry Potter*, *Game of Thrones*, *Friends*, *The Office*, *Brooklyn Nine-Nine*, *Breaking Bad*, *Ted Lasso*, *Young Sheldon*, *Modern Family*, *Marvel*, *Spider-Man*, *Star Wars*, *The Dark Knight*, *Titanic*, *Shrek*, *Frozen*, *SpongeBob*, *Avatar: The Last Airbender*, *Rick and Morty*, *Family Guy*, *South Park*, *Veritasium*, *Vsauce*, *NileRed* gibi popüler filmler, diziler, çizgi filmler, animasyonlar ve dikey `9:16` Shorts videoları canlı `/embed/` oynanabilirlik doğrulaması ve senkron EN+TR altyazılarla A1'den C2'ye kadar sunulmalıdır (YouTube IFrame oynatımında medya indirilmediği için telif dersi/bahanesi açılmaz).
- **İki Aşamalı Disiplinli İçerik Üretimi:**
  1. Canlı `oEmbed HTTP 200` + `/embed/` `previewPlayabilityStatus == OK` & `playableInEmbed == True` doğrulamalı geniş YouTube video havuzu ve senkron EN+TR altyazı denetimi.
  2. Uygulama kataloğuna yalnızca gerçek, doğrulanmış EN+TR zaman kodlu altyazısı bulunan sahnelerin eklenmesi (`sceneline_catalog.v11.db` — **999 sahne / 440 canlı-gömülebilir video / 78 dikey `9:16` Shorts / 1.978 replik / 0 altyazısız sahne**).
- **Ekranda Tutma (Retention) ve Sıfır Tekrar Kuralı (`T-37` → `T-40`):** Flicks akışında ardışık dikey kalıplarda aynı yapım/kanal Story #1 olarak asla tekrar etmez, gişe filmleri / popüler diziler / hit animasyonlar (dikey `9:16` Shorts önceliğiyle) Story #1 kancalarına yerleşir (`≥42/50`), her klip hedef kalıbı ilk saniyelerde duyurup `3–11 sn` içinde tam cümle sonunda kesilir ve görsel türler dönüşümlü ilerler.

---

## 3. Mühendislik, Kalite ve İletişim Standartları

- **Yavaş ve Derin Düşün, Hızlı Çıktı İçin Kaliteden Ödün Verme:** Kullanıcı aceleci, yarım yamalak veya yüzeysel çözümleri kesinlikle kabul etmiyor.
- **Sıfır Sahtecilik / Sıfır Boş Buton:** Ekranda görünen her tuş, her menü, her seçenek gerçekten çalışmalı. Çalışmayan veya sadece dekor olan tek bir buton bile bırakılmamalı.
- **Mutlak Dürüstlük:** Platformun veya API'nin teknik bir sınırı varsa (ör. YouTube'un ABR kalite politikası veya duraklatmada YouTube gömülü logosunun platformdan gelmesi veya konteynerde fiziksel telefon/ADB olmaması), kullanıcıya bahane üretmeden açık ve dürüstçe söylenmeli.
- **Çalışan Sistemi Koruma:** Gerçek telefonda çalıştığı onaylanan mekanizmalar (ör. HTTPS `shouldInterceptRequest` oynatıcı yüklemesi) yeni özellik eklerken asla bozulmamalı.
- **Unutmayan İkinci Beyin ve Veto Disiplini:** Kullanıcı aynı tercihleri, kırmızı çizgileri veya aynı hata uyarılarını her konuşmada tekrar etmek istemiyor; tüm tercihler, kesin istenmeyenler (`ISTEMEDIKLERIM.md`), verilen talimatlar, hedefler, yapılan işlerin gerekçeleri, hata dersleri ve kontrol kapıları `MASTER.md` + `ISTEMEDIKLERIM.md` + `docs/brain/*.md` içinde canlı, güncel ve birbiriyle tutarlı tutulmalı.
- **Kendi İşini Acımasızca Denetleme:** Kullanıcı "eksik olmasın, kontrol et" dediğinde yüzeysel onay vermek yerine dosyalar tek tek okunup gerçek eksikler veya bayatlamış satırlar bulunup düzeltilmeli.
- **Altyazısız, Süresiz ve İngilizce Şıklı `Sahne Testi` (`T-42` → `T-45`):** Kullanıcı kısa Flicks kliplerinin yanında 1–5 cümlelik popüler film/dizi/çizgi film sahnelerini **hiç altyazı, ipucu veya "Kilit İfade" olmadan** izleyip **3 İngilizce seçenek** arasından videoda gerçekten söylenen cümleleri seçerek kendini sınayabildiği sade **`Sahne Testi`** deneyimini istiyor. Tüm ikincil ayarlar YouTube gibi **`⋮` üç nokta menüsünde** toplanır, sistem tamamen **süresiz** çalışır ve **yatay tam ekranda** video bittikten sonra 3 İngilizce seçenek ekrana gelir (`Tekrar İzle` + `Sonraki Sahne`).
- **Dil ve Üslup:** Kullanıcıyla Türkçe, doğrudan, lafı dolandırmadan, teknik kibir veya gereksiz övgü olmadan iletişim kurulur.
