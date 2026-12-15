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
