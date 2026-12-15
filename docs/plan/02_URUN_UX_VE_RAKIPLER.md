# Ürün, öğrenme akışı ve arayüz

## Hedef deneyim

3–10 saniyelik kısa konuşma parçaları, 10–30 saniyelik bağlam sahneleri ve gerektiğinde kaynak videoya geri dönüş. Kullanıcıya her zaman yeterli bağlam sağla: kesit ortasından başlayan fiil veya eksik cümle varsa daha uzun kesit seç. Klip uzunluğu ürün kararıdır, telif sınırı değil.

### Navigasyon

Alt menü: **Bugün**, **Keşfet**, **Kütüphane**, **İlerleme**. Ayarlar profil/üst menüde. Telefon portre ana deneyim; yatayda video + transcript, tablette iki kolon. Keşfet sayfası Reels gibi sonsuz pasif kaydırma yerine kısa, kişiselleştirilmiş oturum; otomatik sesli autoplay yok. Bir dokunuşta bir sonraki klip; kartlar boyut değiştirmez. İndirilebilir ve online içerik etiketleri sadece anlamlı olduğunda görünür.

- Bugün: devam et, tekrar bekleyen sayısı, 5/10/15 dakikalık oturum, son çalışılan klip. Boş/ilk kullanımda hazır örnek. Zorunlu streak/XP/leaderboard yok.
- Keşfet: seviye, konu, aksan, konuşma hızı, süre, offline ve öğrenme hedefi; kelime ile arama, kaynak türü; filtre çekmecesi. Özel isim, belirsiz seviye ve eksik çeviriyi gizleme.
- Kütüphane: kaydedilen replikler, kelimeler, karıştırılan ifadeler, indirilmiş paketler; depolama yönetimi. Kaynak kaldırılırsa kelime öğrenme kaydı korunur, izinsiz transcript tutulmaz.
- İlerleme: öz değerlendirme ve ölçülmüş beceriler ayrı; kelime/bağlam/dinleme/dikte/üretim. Ölçülmemiş alan yüzde sıfır değildir.

### Oynatıcı ekranı

Video üstte, hemen altında aktif EN replik, isteğe bağlı TR, daha aşağı zaman kodlu transcript. Native izinli içerikte özel kontroller; YouTube'da resmi kontroller, reklamlar, marka, caption alanı açık ve görünür; öğrenme paneli oynatıcının dışında. Kaynağı, lisansı ve orijinal videoya bağlantıyı göster. Öğrenme paneli: normal/yavaş, önceki/sonraki, tekrar, anlam göster/gizle, kaydet. Özellik desteklenmiyorsa dürüst açıklama ve alternatif; disabled sahte düğme yığını yok.

### Ders motoru

1. İlk dinleme: EN/TR kapalı, "ne anladın?" veya anlam seçenekleri; YouTube resmi caption tercihleri kullanıcı kontrolünde, gizleme zorlanmaz.
2. İkinci dinleme: EN metin, kelimeyi seç, phrasal verb ve chunk açıklaması; TR isteğe bağlı.
3. Dikte: yazılan kelime/eksik artikel/çekim/kontraksiyon farkı; noktalama ve büyük harf esnek; anlamı değiştiren hatalar ayrı. ASR sonucu kullanıcı telaffuzunun kesin skoru değildir.
4. Shadowing: izinli klip veya özgün TTS referansı, mikrofon ile yerel kayıt, A/B dinleme, süre ve duraklar. Mikrofon yoksa pasif taklit; izin reddinde uygulama çalışır. YouTube sesini kaydetme/ayırma yok; destekliyse sadece kullanıcı sesini, kaynak sesi çalmıyorken kaydet.
5. Transfer: aynı ifadeyi yeni bir cümlede veya başka izinli sahnede tanı/üret; tek doğru referans yerine önceden doğrulanmış alternatifler. Oturum sonunda hangi beceride ne öğrenildiğini göster.

## Rakip karşılaştırma (özellik hedefi, bağımsız cihaz test sonucu değil)

| Rakip / kaynak | Mevcut belgelenmiş güçlü taraf | Bizim karşılığımız ve farkımız |
|---|---|---|
| FluentU | Gerçek video, interaktif caption, quiz | İzinli offline klip + mevcut CEFR sözlüğü + bağlam transferi |
| Lingopie | Film/TV, iki altyazı, hız, tekrar, flashcard | Çok kısa replik ve tam bağlam arasında geçiş, ayrı beceri verisi |
| eJOY | YouTube, çift altyazı, IPA, kelime kaydetme, video ders oyunları | Native izinli oynatıcı, transkript kanıtı ve offline çalışma, Türkçe morfoloji |
| Language Reactor | Video ve metin inceleme yaklaşımı; web referansı | Telefon odaklı native UX, kaynak türüne göre yetenekler |
| Cake | Kısa video ve konuşma pratiği yaklaşımı | Aktif hatırlama, özgün/izinli içerik, reklam/kota zorunluluğu olmaması |
| asbplayer | Replik ve cümle toplama, yerel medya | Aynı fikir + Android tek dokunuş sözlük/tekrar |
| Anki/FSRS | Aralıklı tekrar | Klip/kelime/işitme/üretim ayrı geçmişleri |

Rakiplerin tüm özelliklerinin veya içerik lisanslarının test edildiği iddia edilmez. Ajan her sürümde rakip ekranlarını güncel kaynaklardan kontrol edip `docs/benchmark.md` içinde desteklenen/planlanan/çıkarılan ayrımını yazar. Rakip UI'ını birebir kopyalama. Netflix kataloğu, sahip olunmayan ticari film hakları ve sınırsız üçüncü taraf altyazı erişimi ürün vaadi değildir.

## Gelişmiş ürün kapsamı (öncelikli sırada)

- Kelime → sahne araması: `afford` aratınca farklı anlam ve aksanlardaki izinli örnekleri göster. Kaynak metninde olmayan kelimeyi varmış gibi etiketleme. Eşdizim/lemma ayrımı; ör. held up → hold up.
- Kişisel kapsama analizi: metindeki token ve lemma kapsamı ayrı; özel isim, ölçülmemiş, sözlük dışı ayrı. CEFR tahmini resmî sınav sonucu değildir.
- Minimal pair, natural connected speech, intonation ve contraction notları; gerçek ses yoksa özgün ses ile açıkça etiketli ders.
- Klip koleksiyonları: gündelik konuşma, iş, seyahat, film dili, şantiye/teknik İngilizce. Türkçe konuşanların hatalarına göre karşılaştırmalar.
- Dallanmış diyalog, cümle kurma, gramer görselleştirme, okuma/uzun transcript; önce deterministik içerik; serbest üretim değerlendirmesi opt-in yerel model aşamasında.
- Puan: gerçek doğruluk, ipucu kullanımı, tekrar sayısı ve gecikme. Sahte % telaffuz, % akıcılık, otomatik CEFR sertifikası yok.
- Offline koleksiyon, Wi-Fi tercihli indirme, kota limiti, dosya kaldırma, kaynak lisans kaydı, isteğe bağlı kullanıcı kontrollü dışa aktarma. Eski web uygulamasında kaldırılan backup paneli bu üründe varsayılan ana arayüze geri taşınmaz.

## Tasarım kalite standardı

Tipografi 16sp civarı ana metin, video ve replik en güçlü hiyerarşi, dokunma alanı en az 48dp, TalkBack açıklamaları, yüksek kontrast, reduce motion, dinamik font ölçeği 200% test, renk dışında hata/doğru işaretleri. Animasyon anlam taşır: replik değişimi, çekmece, kaydetme geri bildirimi. Videonun üstünde sürekli animasyon yok. En fazla bir aktif decoder ve bir YouTube WebView; tüm feed aynı anda yüklenmez.
