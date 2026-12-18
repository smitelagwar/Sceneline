# ISTEMEDIKLERIM.md — Kullanıcının Kesin Kırmızı Çizgileri ve Bir Daha Görmek İstemedikleri

> **ZORUNLU OKUMA VE VETO KURALI:** Bu proje üzerinde çalışan **her yapay zekâ ajanı** (`Google AI Studio`, `Codex`, `Antigravity` veya herhangi bir ajan), kullanıcıdan gelen **HER komutta tek satır kod yazmadan ÖNCE** bu dosyayı `MASTER.md` ve `docs/brain/*.md` ile birlikte okumak **ZORUNDADIR**.
>
> Burada yazan herhangi bir şeyi ekrana, koda, davranışa veya yanıta geri getirmek **KESİNLİKLE YASAKTIR**. Kullanıcı yeni bir "bunu istemiyorum / bir daha görmeyeyim" kuralı söylediğinde ajan görev sonunda bu dosyayı hemen günceller.

---

## 1. Video Oynatıcı ve Sahne Akışı — Asla Görmek İstemediklerim

1. **YouTube Simgesi, Share Tuşu ve YouTube Chrome'u:**
   - Videonun başında, oynarken, duraklatıldığında veya sahne değişiminde **`▶ YouTube` logosu**, **Paylaş (`Share ↪`) tuşu**, **kanal avatarı / video başlığı**, **"Diğer videolar / More videos" öneri rafı**, YouTube'un kendi oynat/duraklat tuşu, kendi alt kontrol çubuğu, kendi tam ekran tuşu veya kendi altyazısı (`cc`) **ASLA görünmeyecek**.
2. **Uygulama İçinde YouTube Kaynak Etiketleri:**
   - Uygulama başlıklarında, alt başlıklarda veya kuyrukta `"Çevrimiçi YouTube"`, `"YouTube'da Aç"` gibi kullanıcının dikkatini bozan ve videonun YouTube'dan geldiğini hatırlatan yazılar **ASLA olmayacak**.
3. **Sahne Geçişinde Otomatik Açılan Duraklat / Ayar Katmanı (HUD):**
   - Sonraki, önceki veya rastgele sahneye geçildiğinde duraklatma simgesi, video ayarları veya kontrol tuşları **ASLA kendiliğinden ekrana basılmayacak**. Her yeni sahne **tertemiz** başlayacak; kontroller yalnızca kullanıcı videoya dokunduğunda açılacak.
4. **Ham YouTube Zaman Kodları (`23:56`, `17s–26s`):**
   - Kesit asıl videoda hangi dakikada olursa olsun kullanıcıya **ASLA `23:56` veya `17s–26s` gösterilmeyecek**. Hem oynatıcı zamanlayıcısı hem alt transkript her zaman **`0:00 → kesit süresi`** (ör. `0:00 / 0:11`) şeklinde sayacak.
5. **Klasik `±15 sn` Sarma Butonları:**
   - Videoda `-15 sn / +15 sn` tuşları **istenmiyor**; bunun yerine replikler (cümleler) arası **`Önceki Replik` / `Sonraki Replik`** geçişi olacak.
6. **Kalın, Dikkat Dağıtan veya Yanlış Konumlu İlerleme Çubuğu:**
   - Video konum çubuğu video ortasında veya kalın opak kutu içinde olmayacak; **en altta, hafif şeffaf**, odağı bozmadan yalnızca nerede olunduğunu ve cümlelerin zaman işaretlerini (timestamp) gösterecek.
7. **Birden Fazla / Tutarsız Oynatıcı Arayüzü:**
   - Çevrimiçi ve çevrimdışı videoların farklı oynatıcılarda açılması **istenmiyor**. İstisnasız çevrimiçi ve çevrimdışı her video tek birleşik sinema oynatıcısında (`SceneCinemaViewport`) oynatılacak.
8. **Çalışan YouTube Oynatma Sisteminin Bozulması:**
   - Gerçek telefonda çalışan doğrudan YouTube oynatıcısını bozmak veya yerine Wikimedia Commons gibi `Source error` veren başka akış motorları koymak **KESİNLİKLE YASAK**.
9. **Gecikmeli / Takılan Sahne Geçişleri:**
   - Önceki ve sonraki 5 sahnenin (`±5`) ve sıradaki rastgele sahnenin önbellekte önceden yüklenmemesi, her geçişte uzun bekleme / siyah ekran / gereksiz yükleme halkası flaşı **istenmiyor**.
10. **Tam Ekranda Videonun Baştan Yüklenmesi:**
    - Yatay tam ekrana geçerken veya çıkarken videonun sıfırlanması / baştan başlaması **istenmiyor**.
11. **Altyazısız Video / Eksik İngilizce–Türkçe Altyazı (KESİN KIRMIZI ÇİZGİ):**
    - İstisnasız **her sahnede hem İngilizce (`textEn`) hem Türkçe (`textTr`) senkronize altyazı** olmak **ZORUNDADIR**. Altyazısız (`REFERENCE_ONLY_NO_TRANSCRIPT` veya `cueCount == 0`) tek bir video/sahne bile uygulamaya **ASLA eklenmeyecek** (sahte/uydurma altyazı da yasaktır; yalnızca gerçek, doğrulanmış EN+TR altyazılı sahneler yayınlanır).

---

## 2. Arayüz, Sadelik ve Animasyon — Asla Görmek İstemediklerim

1. **Gereksiz Yazılar ve Kalabalık Ekranlar:**
   - Uzun açıklama cümleleri, çift aktif replik kartları, gereksiz çip/rozet satırları, ham ofset düğmeleri ve ekranı kalabalıklaştıran metinler **istenmiyor**. Sadelik ve tek bakışta anlaşılırlık şart.
2. **Ağır ve Hantal Uygulama Hissi:**
   - Uygulama içindeki sahne geçişlerinde, sekme geçişlerinde ve sık tıklanan kontrollerde ağır, yavaş, hantal animasyonlar veya tepki gecikmesi **istenmiyor** (hızlı, hafif ve efektli olacak).
3. **Açılış Ekranında İstenmeyen Öğeler:**
   - Açılışta alt slogan yazısı (yalnızca logo + yumuşak ışık halesi + `SceneLine` yazısı olacak), **titreşim (haptic)**, keskin flaşlı geçiş veya açılış animasyonu bitmeden arkadan video sesinin erken patlaması **istenmiyor**.
4. **Çalışmayan / Boş / Dekoratif Butonlar:**
   - Tıklanınca gerçek bir iş yapmayan, sahte veya yarım bırakılmış tek bir tuş, menü satırı ya da ayar seçeneği **ASLA bulunmayacak**.
5. **Altyazı Kartlarında Yer İmi ("Kaydet") İkonu ve Replik Zıplamasını Engelleyen Dokunma Davranışı (`T-25`):**
   - Videonun altında üst üste dizilen altyazı (transkript) kartlarının sağ tarafında **yer imi (`Bookmark`) ikonu ASLA bulunmayacak**.
   - Bu altyazı kartlarının herhangi bir yerine (İngilizce metin, Türkçe metin veya kart gövdesi) tek dokunulduğunda oynatım **doğrudan o repliğin söylendiği zamana (`cue.startMs`) atlayıp oynayacak**; kart içindeki İngilizce metin kelime sözlüğüyle tek dokunuşu yutup sahneye zıplamayı **ASLA engellemeyecek** (kelime sözlüğü video içi altyazı üzerinden açılmaya devam eder).
6. **"Bugün" (`Today`) Sekmesi (`T-30`):**
   - Kullanıcının anlamsız bularak sildirdiği **"Bugün"** alt sekmesi ve `TodayScreen` bir daha uygulamaya **ASLA geri getirilmeyecek**; yerine **"Kalıplar"** (Aynı Kelimeyi/Kalıbı Farklı Sahnelerde Duy) sekmesi yerleşmiştir.
7. **Kalıplar Ekranında Kaynak/Film Adı, "2. Video Şununla İlgili" Açıklamaları ve Sıradan Kalabalık Tasarım (`T-31`):**
   - `Kalıplar` ekranında videonun hangi kanaldan/filmden geldiği, `"2. video şundan"`, `"5 video · 8 sahne"`, CEFR rozetleri veya kullanıcıyı yoran gereksiz açıklama satırları **ASLA gösterilmeyecek**. Kullanıcı doğrudan aşağı-yukarı kaydırmalı (Reels tarzı) saf, şık ve akışkan sinema deneyimi görecek.
8. **Aynı Kalıp İçinde Aynı Kanaldan/Filmden Tekrarlı Klipler (`T-31`):**
   - Bir kalıbın (ör. `actually`, `of course`) 5 kesitlik akışında aynı yaratıcıdan/kanaldan/filmden (ör. üst üste 2 TED-Ed veya 2 Nina Paley) klipler **ASLA yan yana veya aynı seri içinde gelmeyecek**; her kesit farklı film, animasyon, YouTuber, oyun, konuşma veya belgeselden gelecek (`sourceFamilyOf` kısıtı).
9. **Sağdan Soldan Kopya Sıradan İkonlar (`T-31`):**
   - Uygulamanın ana gezinme çubuğunda ve `Kalıplar` akışında sıradan stok simgeler yerine SceneLine'a özgü, temiz çizgili, dokunma tepkili özgün SVG vektör ikonları (`ic_nav_*.xml`, `ic_scene_*.xml`) kullanılacak.
10. **Video Üstünde Durduk Yere Çıkan Orta Duraklat (`||`) İkonu (`T-33`):**
    - Video oynarken, başlarken veya kaydırma sırasında YouTube Mobile'ın kendi orta duraklat (`||`) katmanı ya da gereksiz duraklatma simgesi **ASLA ekrana fırlamayacak** (`HardenedWebViewHost` Android dokunma/odak yalıtımı + `YouTubeIFrameHtmlBuilder` reveal gecikmesi & duraklatma perdesi koruması). Yalnızca kullanıcı gerçekten videoyu duraklattığında temiz bir Oynat (`▶`) simgesi görünecek.
11. **Yatay Modda / Tam Ekranda Sol Gezinme Çubuğu (`NavigationRail`), Beyaz Durum Çubuğu ve Video Kırpılması (`T-33`):**
    - `Kalıplar` ekranı telefon veya tablette yataya çevrildiğinde ya da Tam Ekran açıldığında sol tarafta beyaz `Akış / Kalıplar / Keşfet / Kütüphane / İlerleme` çubuğu (`NavigationRail`), üstte beyaz durum çubuğu, kırpılmış video veya alttan sızan bir sonraki sayfa **ASLA görünmeyecek**. Hem telefonlarda hem tabletlerde tam ekran YouTube × Reels × Story sinema deneyimi (otomatik gizlenen şeffaf üst HUD, temiz altyazı, 2D kaydırma ve tek dokunuşla Tam Ekrandan Çık) sağlanacak; dikey modda da üst durum çubuğu beyaz şerit bırakmadan obsidyen arka planla bütünleşecek.
12. **Ekrana Saçılmış Çok Fazla Ayrı Tuş (`T-33`):**
    - `Flicks` ekranında gereksiz çok sayıda dağınık düğme tutulmayacak; tüm ikincil seçenekler (Hız `0.5×–2.0×`, Altyazı, Sıralı/Karışık düzen, Oto Geçiş, Döngü, Ses, Sonraki Kalıp) tek bir sade kontrol panelinde toplanacak, ekranda yalnızca temel tuşlar (`Tekrarla`, `Tam Ekran`, `Ayarlar`) kalacak ve basılı tutarak TikTok tarzı **`2× Hızlı`** oynatma sunulacak.
13. **Flicks'te Kaydırma Anında Bekleme, Yükleme Çarkı Flaşı ve Önbellek Bozulması (`T-35` — KALICI KİLİT):**
    - `Flicks` ekranında yatay Story veya dikey Reels kaydırırken `WebView`'in pager içine gömülüp her kaydırmada sökülmesi/duraklatılması, geçişlerde gereksiz yükleme çarkı (`CircularProgressIndicator`) flaşı çıkması veya yeni video/kalıp eklendikçe ağa uyarlanabilir 2D ön-yükleme (`Story+1`, `Pattern+1 Story 1`, `Story+2`, `Pattern+1 Story 2` vb.) hızının bozulması **KESİNLİKLE YASAK**. Oynatıcı her zaman `Layer 0`'da canlı kalacak, geçişler `currentPage` anında sıcak slota devredilecek ve yeni eklenen her video/özellik bu hız kilidini koruyacak.
14. **Flicks'te Altyazının Videodan Kopuk En Alt Kenara Atılması (`T-40`):**
    - `Flicks` ekranında İngilizce + Türkçe altyazı videodan uzaklaşıp ekranın en altına atılmayacak (göz hem videoya hem en alta gidip öğrenme akışını kaçırır). Altyazı her zaman YouTube/film/Netflix doğallığıyla doğrudan **video çerçevesinin alt kenarına / içine** yumuşak sinema gölgesiyle oturacak (`FlicksStageGeometry`: `16:9` videoda alt kenara bitişik, `9:16` dikey Shorts ve yatay tam ekranda videonun doğal alt üçte birinde).
15. **Hata 150 / 101 / 100 Kısıtlı Videolarda Kullanıcıyı Hata Ekranında Kilitlemek (`T-40`):**
    - Gömülü oynatma kısıtlı (`Error 150`/`101`) veya silinmiş (`Error 100`) bir video denk geldiğinde kullanıcıyı hata ekranında kilitlemek **YASAK**. Katalog derlemesinde `/embed/` oynanabilirliği doğrulanır; çalışma zamanında bile kısıtlı video çıkarsa `ContextChainViewModel` bozuk `videoId`'yi anında karantinaya alıp temiz yedek sahneye/sonraki klibe otomatik geçer.
16. **Uygulama Açılınca Doğrudan Video Başlaması ve Gereksiz Yazılarla Dolu Anasayfa (`T-41`):**
    - Uygulama açıldığında doğrudan otomatik video oynatmak **ASLA istenmiyor**. Açılış her zaman sessiz, görsel odaklı ve Netflix kalitesinde sade bir **`Anasayfa`** (`HomeRoute`) ile başlayacak; kullanıcı bir sahneye, kalıba veya moda dokunmadan video/WebView oynatımı başlamayacak.
    - `Anasayfa` üzerinde uzun açıklamalar, gereksiz detay metinleri, `"YouTube"` kaynak etiketleri, ham zaman damgaları veya ölçülmemiş `0%` çubukları **ASLA bulunmayacak**; her kart ve şerit sade, görsel ve tek bakışta anlaşılır olacak.
17. **`Sahne Testi`'nde Altyazı, Türkçe Özet Şık, "Kilit İfade" / İpucu Kutusu, Süre Sınırı ve Dağınık Butonlar (`T-45` — KESİN KIRMIZI ÇİZGİ):**
    - `Sahne Testi`'nde video üstünde veya altında **ASLA altyazı, ipucu (`İpucu`/`Altyazı` tuşu), "Kilit İfade" / açıklama kutusu, spoiler sahne başlığı veya `%0` rozeti olmayacak**.
    - Seçenekler (`A`, `B`, `C`) Türkçe özet değil, her zaman **doğal İngilizce diyalog cümleleri (`textEn`)** olacak.
    - Sistem **süresiz** çalışacak (geri sayım, süre sınırı veya cevap sonrası zorunlu otomatik geçiş **ASLA olmayacak**).
    - Tüm ikincil ayarlar (Hız, Ses, Karıştır, Sahne Listesi/Filtre, İlerleme özeti) YouTube gibi tek bir **`⋮` üç nokta menüsüne** toplanacak; **yatay tam ekranda** video saf tam ekran oynayıp **bittikten sonra** 3 İngilizce seçenek süresiz olarak ekrana gelecek (`Tekrar İzle` + `Sonraki Sahne`).
18. **`Sahne Testi`'nde Uzun Çevrimdışı Açıklaması ve Oynatılamayan Sahnede Sürekli Otomatik Sahne Değiştirme (`T-46`):**
    - İnternet yokken veya bir sahne oynatılamadığında uzun açıklamalar yazılmayacak; yalnızca sade bir **`"Video oynatılamıyor"`** ifadesi yeterli olacak (hata durumunda kullanıcının seçebileceği sade `Tekrar Dene` / `Sonraki Sahne` seçenekleriyle).
    - Bir sahne oynatılamadığında uygulama kullanıcının kontrolü dışında sürekli art arda sahne değiştirmeyecek; aynı sahnede sakin ve kararlı kalacak, internet geri geldiğinde otomatik toparlayacak ve tekil video hataları sıcak oynatıcı destesini sıfırlamayacak.

---

## 3. Veri, Güvenilirlik ve Sistem Koruması — Asla Görmek İstemediklerim

1. **Sahte Veri, Sahte Puan ve Doğrulanmamış Video:**
   - Uydurma YouTube ID'leri, canlı `oEmbed HTTP 200` ile doğrulanmamış videolar, `🔴 LIVE / 24/7` canlı yayınlar, sahte zaman kodları, sahte telaffuz/akıcılık puanı veya ölçülmemiş beceriye `0%` atanması **YASAK**.
2. **Çalışan Altyapıyı ve Güvenlik Duvarlarını Bozmak:**
   - `loadDataWithBaseURL` geri dönüşü (`ERR_HTTP_RESPONSE_CODE_FAILURE`), bölgesel `google.com.tr` engelinin kırılması, `WebView` üzerinde `LAYER_TYPE_HARDWARE` zorlanması (`code -1` renderer crash), `onRenderProcessGone` korumasının kaldırılması veya Room `fallbackToDestructiveMigration` kullanılması **YASAK**.
3. **İzinsiz Hesap / Ücretli Servis / Repo Değişikliği:**
   - Kullanıcı onayı olmadan ücretli servis, zorunlu giriş/bulut API eklemek, `smitelagwar/english` veya `smitelagwar/ikinci-beyin` depolarında değişiklik yapmak, `applicationId` / `namespace` / `signingConfigs` / `debug.keystore` değiştirmek **YASAK**.

---

## 4. Ajan Çalışma Disiplini ve İletişim — Asla Görmek İstemediklerim

1. **Aceleci, Yarım Yamalak, Yüzeysel Çözümler:**
   - Hızlı cevap vermek uğruna derin düşünmeden, kök nedeni çözmeden veya test/derleme kapılarını geçmeden iş teslim etmek **istenmiyor**.
2. **Dürüstlükten Sapma ve Test Edilmemiş Şeye "Kusursuz" Demek:**
   - Konteynerde fiziksel telefon/ADB yokken canlı cihazda denenmiş gibi konuşmak veya teknik sınırları gizlemek **istenmiyor**.
3. **Aynı Hatanın / İstenmeyen Şeyin Tekrar Karşıma Çıkması:**
   - Kullanıcının daha önce açıkça reddettiği bir görsel öğeyi, hatayı veya davranışı unutarak tekrar üretmek **KESİNLİKLE İSTENMİYOR**.
4. **Gereksiz Onay Soruları ve Laf Kalabalığı:**
   - `"Devam"` protokolünde gereksiz "sıradaki aşamaya geçeyim mi?" soruları sormak, konuyu uzatmak veya gereksiz teknik jargona boğmak **istenmiyor**.
5. **YouTube'dan Olduğu Gibi İzlenen Flicks Klipleri İçin Telif Konusunu Açmak (`T-38` — KESİN KIRMIZI ÇİZGİ):**
   - `Flicks` hiçbir video veya ses dosyası indirmez; amacı YouTube'daki sahneleri resmî IFrame oynatıcı üzerinden olduğu gibi izlemektir. Kullanıcı bu konuda telif bahanesi/uyarısı/dersi duymayı **KESİNLİKLE İSTEMİYOR** — bir daha telif konusu açılmayacak, popüler filmler/diziler/animasyonlar doğrudan doğrulanmış canlı YouTube videoları ve senkron EN+TR altyazılarla eklenecek.
