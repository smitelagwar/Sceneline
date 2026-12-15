# Kullanıcı Tercihleri, Mantığı ve Kalite Anlayışı (`USER_PREFERENCES_AND_MINDSET.md`)

Bu dosya, kullanıcının tüm konuşmalar boyunca ortaya koyduğu ürün vizyonunu, tasarım zevkini, öğrenme mantığını ve mühendislik kalite beklentilerini kalıcı olarak saklar.

---

## 1. Temel Ürün Vizyonu (Kullanıcının Kafası Nasıl Çalışıyor?)

- **Sahne Odaklı Gerçek İngilizce Öğrenme:** Kullanıcı, yapay/kitap İngilizcesi yerine **gerçek hayattan koparılmış kısa film, dizi, animasyon, oyun, belgesel, YouTuber ve Shorts kesitleriyle** (A1 temel kelimelerden başlayarak ileri düzeye kadar) doğal İngilizce öğrenilen bir deneyim istiyor.
- **Sıralı Akıcı Tüketim ("Sahne Akışı"):** Kullanıcı uygulamayı açtığında anında çevrimiçi sahne akışına girmek, sahneler arasında tek dokunuşla sırayla geçiş yapmak ve videoların kendiliğinden başlamasını (**otomatik oynatma**) istiyor.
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
- **Sinematik ve Dengeli Açılış Estetiği (`T-09` → `T-19`):**
  - Aceleci, keskin açılışlar yerine **~3.1 saniyelik** sakin, ağırbaşlı açılış tercih ediliyor (`reducedMotion` açıkken `280 ms` sade solma).
  - Açılış sahnesinde yalnızca **geometrik SceneLine logosu + yumuşak çift tonlu ışık halesi + temiz `SceneLine` yazısı** yer alır (alt slogan yok, **titreşim/haptic yok**).
  - Logo tam olarak yerleştikten ve kullanıcıya netçe göründükten sonra (`t = 0.56..0.70` dingin bekleme), **kullanıcıya doğru büyüyerek (`1.0x → 2.45x`)** ekranın içinden geçer gibi saydamlaşır ve alttaki zaten ısınmış Sahne Akışı öne yaklaşarak (`0.95x → 1.0x`) belirir.
  - Bu açılış süresi boyunca tüm ilk yükleme işleri (541 sahnelik JSON/indeksleme, DNS ön-çözümleme, Chromium WebView sağlayıcı ön-yüklemesi ve Compose yerleşimi) arka planda sessizce biter; perde açıldığında spinner veya ilk-açılış takılması olmadan doğrudan kusursuz hız hissi verilir.
- **Uygulama İçi Çevik, Hafif ve Efektli Geçişler (Sıfır Ağırlık Hissi):**
  - Kullanıcı açılışın sinematik olmasını isterken, **uygulama içindeki sahneler arası ve sık tıklanan tüm kontroller arası geçişlerin son derece hızlı, akıcı ve dokunsal efektli** olmasını istiyor; hantal/ağır animasyonları veya gereksiz bekleme hissini kesinlikle istemiyor.
  - Aynı film/akış içinde kesitler arası geçişte ve tekrar oynatmada tam yeniden tamponlama yerine anlık `seekTo`; sonraki/önceki sahnenin altyazı çözümlemesinin arka planda ön-ısıtılması; yönlü kayma + kenar ışık darbesi + hafif yaylı dokunma ölçeği (`snappyPressScale`) kalıcı UX standardıdır.
- **İstisnasız Tek Birleşik Sinema Oynatıcısı & Radikal Sadelik (T-11 / T-12 / T-13):**
  - Çevrimiçi (`Sahne Akışı`, `YouTubeStudyScreen`) ve çevrimdışı (`PlayerScreen`) istisnasız **her video** aynı birleşik `SceneCinemaViewport` sinema oynatıcısında açılır; kullanıcı hangi sekmeden video açarsa açsın birebir aynı modern kontrolleri, en alttaki hafif şeffaf cümle işaretli çubuğu, video içi dokunulabilir EN+TR altyazıyı, kesintisiz tam ekranı ve ekran kilidini görür.
  - Çevrimiçi `Sahne Akışı` her zaman kanıtlanmış doğrudan YouTube IFrame Player API (`HardenedWebViewHost` + `YouTubeScenePlayer`, `±5` komşu + ön-ısıtmalı rastgele sahne ön-yüklemesi) ile çalışır; çevrimdışı sahneler `Media3ScenePlayer` (`PlayerView(useController = false)`) ile çalışır.
  - Sonraki/önceki/rastgele sahneye geçildiğinde duraklatma veya ayar düğmeleri kendiliğinden ekrana basılmaz; video karesi tertemiz başlar (yalnızca kullanıcı videoya dokunduğunda HUD açılır).
  - **Sadelik ve Anlaşılırlık:** Ekranlarda gereksiz açıklama satırları, çift aktif replik kartları, ham YouTube ofset düğmeleri veya dikkat dağıtıcı kalabalık rozetler tutulmaz; her eleman net, temiz ve tek bakışta anlaşılır olur.
  - **Akıllı Rastgele (`Rastgele`) Gezinme:** Kullanıcı hem portre kontrol çubuğunda hem yatay tam ekran üst çubuğunda tek dokunuşla tekrarlamayan ve önceden tamponlanmış rastgele sahnelere zıplayabilmelidir.
  - **Altyazı Kartlarında Temiz Repliğe Atlama (`T-25`):** Videonun altındaki üst üste dizilen altyazı kartlarının sağında yer imi (bookmark) ikonu bulunmaz; kartın herhangi bir yerine tek dokunulduğunda video anında o repliğin söylendiği zamana atlayıp oynar (kelime anlamı bakma ise video içindeki sinema altyazısından dokunarak çalışır).
  - **Keşfet'te Karışık ve Rastgele Özgür Seçim (`T-26`):** Keşfet sekmesi çevrimiçi ve çevrimdışı videoları ayrı sekmelere saklamadan doğrudan tek bir **rastgele karışık akışta** sunar; isteyen kullanıcı `Karıştır` ile akışı anında yenileyip beğendiği herhangi bir sahneye tek dokunuşla başlayabilir (çevrimiçi kartlarda "YouTube" etiketi ve ham zaman damgası gösterilmez; gerçek sahne küçük resmi ve temiz süre yer alır).
  - **Kalıplar — 2D Instagram Story × Reels × YouTube Tam Ekran Sinema (`T-30` → `T-33`):** Kullanıcının gereksiz bulduğu "Bugün" sekmesi kalıcı olarak kaldırılmıştır; yerine her biri `5/5` benzersiz kaynak ailesinden oluşan 13 kalıbı yatayda Instagram Story (kaydırma + kenar dokunuşu + etkileşimli 5 parçalı çubuk), dikeyde Instagram Reels (kalıptan kalıba kaydırma) olarak sunan **`Kalıplar`** sekmesi gelir. Ekranda yalnızca 3 temel tuş (`Tekrarla`, `Tam Ekran`, `Ayarlar`) bulunur; diğer tüm seçenekler (`0.5×–2.0×` hız, altyazı, Sıralı/Karışık, Oto Geçiş, Döngü, Ses, Sonraki Kalıp) tek panelde toplanır, ekrana basılı tutunca TikTok tarzı **`2× Hızlı`** oynatma açılır ve telefon/tablet yataya çevrildiğinde veya Tam Ekran seçildiğinde `NavigationRail` ve sistem çubukları olmadan pürüzsüz YouTube sinema modu devreye girer.

---

## 2. İçerik ve Katalog Mantığı

- **İstisnasız %100 İngilizce + Türkçe Altyazı Kuralı (`T-23`, Kesin Kırmızı Çizgi):** Uygulamada açılan **her sahne** gerçek, milisaniye senkronlu İngilizce ve Türkçe altyazıya sahip olmalıdır. Altyazısız video/sahne kesinlikle yayınlanmaz; sahte veya uydurma altyazı da yazılmaz.
- **Çok Geniş ve Çeşitli Kaynaklar:** Yalnız tek bir film/stüdyo değil; lisanslı ve gerçek EN+TR altyazısı doğrulanmış filmler, animasyonlar, belgeseller ve eğitim kesitleri A1'den C2'ye kadar artan zorlukla sunulmalıdır.
- **İki Aşamalı Disiplinli İçerik Üretimi:**
  1. Önce yüzlerce gerçek, canlı, gömülebilir videodan oluşan doğrulanmış video havuzu (`docs/content/youtube_video_pool.v1.json` — 881 video / 71 kanal).
  2. Uygulama kataloğuna yalnızca gerçek, doğrulanmış EN+TR zaman kodlu altyazısı çıkarılabilmiş sahnelerin eklenmesi (`sceneline_catalog.v5.db` — 448 sahne / 1.315 replik / 0 altyazısız sahne).

---

## 3. Mühendislik, Kalite ve İletişim Standartları

- **Yavaş ve Derin Düşün, Hızlı Çıktı İçin Kaliteden Ödün Verme:** Kullanıcı aceleci, yarım yamalak veya yüzeysel çözümleri kesinlikle kabul etmiyor.
- **Sıfır Sahtecilik / Sıfır Boş Buton:** Ekranda görünen her tuş, her menü, her seçenek gerçekten çalışmalı. Çalışmayan veya sadece dekor olan tek bir buton bile bırakılmamalı.
- **Mutlak Dürüstlük:** Platformun veya API'nin teknik bir sınırı varsa (ör. YouTube'un ABR kalite politikası veya duraklatmada YouTube gömülü logosunun platformdan gelmesi veya konteynerde fiziksel telefon/ADB olmaması), kullanıcıya bahane üretmeden açık ve dürüstçe söylenmeli.
- **Çalışan Sistemi Koruma:** Gerçek telefonda çalıştığı onaylanan mekanizmalar (ör. HTTPS `shouldInterceptRequest` oynatıcı yüklemesi) yeni özellik eklerken asla bozulmamalı.
- **Unutmayan İkinci Beyin ve Veto Disiplini:** Kullanıcı aynı tercihleri, kırmızı çizgileri veya aynı hata uyarılarını her konuşmada tekrar etmek istemiyor; tüm tercihler, kesin istenmeyenler (`ISTEMEDIKLERIM.md`), verilen talimatlar, hedefler, yapılan işlerin gerekçeleri, hata dersleri ve kontrol kapıları `MASTER.md` + `ISTEMEDIKLERIM.md` + `docs/brain/*.md` içinde canlı, güncel ve birbiriyle tutarlı tutulmalı.
- **Kendi İşini Acımasızca Denetleme:** Kullanıcı "eksik olmasın, kontrol et" dediğinde yüzeysel onay vermek yerine dosyalar tek tek okunup gerçek eksikler veya bayatlamış satırlar bulunup düzeltilmeli.
- **Dil ve Üslup:** Kullanıcıyla Türkçe, doğrudan, lafı dolandırmadan, teknik kibir veya gereksiz övgü olmadan iletişim kurulur.
