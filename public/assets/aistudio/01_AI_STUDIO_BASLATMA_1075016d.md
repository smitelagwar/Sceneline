# AI Studio — ana geliştirme istemi ve ajan çalışma sözleşmesi

## AI Studio'ya ilk verilecek istem (bu bölümün tamamını kopyala)

> Yeni bir native Android uygulaması geliştiriyoruz. Mevcut web projesinin Android portu değil, Kotlin ve Jetpack Compose ile sıfırdan geliştirilen kişisel İngilizce film/klip laboratuvarı olacak. Çalışma adı English Scene Studio. Bütün plan dosyalarını oku, özellikle 00, 03, 05, 06 ve 07'yi. Ürün hedefi gerçek kısa konuşma kesitlerinden İngilizce öğrenmek; Türkçe karşılık, doğal söyleyiş, kelime/kalıp kartları, kişiselleştirilmiş tekrar ve ölçülebilir beceriler. Kullanıcı bilgisayarından video, ses, altyazı veya sözlük dosyası vermeyecek. İçeriği ajan olarak sen keşfet, doğrula ve hazırla; erişemediğin araçları veya izinleri saklama. Kullanıcının `https://github.com/smitelagwar/english` reposunu salt okunur incele; `public/data/ingilizce-lexicon.v1.json` ve ilgili veri şemasını doğrula. 9.452 kayıtlık mevcut veriyi ve örnek cümleleri yeniden kullan; sahte liste oluşturma. Kaynağın hash'ini ve lisans durumunu kaydet. Kişisel ikinci beyin reposu `smitelagwar/ikinci-beyin` yalnız yetkili erişimle ve kişisel veriyi uygulamaya gömmeden referans alınabilir.
>
> Android native Kotlin, Compose, coroutines/Flow, Room, DataStore, Media3, WorkManager (gereken yerde). Zorunlu sunucu, giriş, ücretli API veya runtime Gemini kullanma. YouTube sadece resmi IFrame üzerinden; indirme, ses ayırma, reklam/kontrol gizleme, izinsiz caption scraping yapma. 3–10 saniye kesit telif muafiyeti sayılmaz. İzinli medya için ayrı oynatıcı ve offline paketler; içeriği mümkünse Wikimedia Commons ve özgün diyalog üretiminden başlat. Altyazı verisi yoksa izinli medyayı transkribe et veya ajan araçlarına delege edilecek somut iş bırak. Sahte zaman kodu, sahte oynatıcı, sahte skor, sahte video thumbnail ve çalışmayan buton kabul edilmez.
>
> İlk olarak 07 numaralı belgedeki A0/A1 aşamalarını yap. Android Gradle projesini kur, mevcut AI Studio ortamının build/emulator/asset indirme/komut çalıştırma/versiyon kontrolü yeteneklerini fiilen kontrol et. `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md`, `DEGISIKLIK_KAYDI.md` oluştur. Testi yapılabilir bir çekirdek dikey dilim geliştir: gerçek lisanslı/özgün klip + doğrulanmış İngilizce/Türkçe replik + native player + tekrar + sözlük/öğrenme kaydı. Önce minimal çalışan çözüm, sonra kalite. Birden fazla aşamayı gizlice uygulama. Her aşama sonunda komutları, gerçek çıktıyı, değişiklikleri, lisans kayıtlarını, eksikleri ve sonraki adımı raporla. Ortam izin vermiyorsa test edilmedi de. Emülatörün başarılı olması gerçek cihaz performans kanıtı değildir. Bir sonraki aşamaya geçmek için kullanıcının talimatını bekle.

## Ajanın kalıcı proje sözleşmesi (AGENTS.md olarak aktar)

- Kaynak sırası: kullanıcı talebi > planın güvenlik/hak kuralları > kabul kriterleri > güncel kaynak ve testler. Çelişkiyi `DECISIONS.md`'ye kaydet.
- Mimari değişiklikten önce kısa ADR: sorun, alternatif, seçim, geri dönüş, test. Stabil bağımlılık seç, sürümleri `libs.versions.toml` içinde sabitle, güncel Gradle/AGP/JDK/Kotlin uyumluluğunu doğrula; dinamik `+` ve rastgele eski kod parçaları yok.
- Her aşamada küçük değişiklik, derleme, unit test, emulator testi, gerekirse gerçek cihaz testi. Başarısız testleri saklama veya kaldırma; fixture ile gerçek içerik ayrılır.
- UI gereksiz rozet/gradient/cam efekti/büyük kart yığını içermez. Erişilebilirlik, font scaling, Türkçe karakter, dark/light, landscape, tablet ve geri davranışı test edilir.
- Kaynak/katalog lisans belgesi olmadan klip yayımlama. YouTube koşullarını teknik olarak aşma. API Data saklama ve yenileme kurallarını güncel dokümandan kontrol et; app içi lisans kaydı ile platform metadata önbelleğini ayır.
- Kişisel ikinci beyin içeriğini, tokenları, API anahtarlarını, imza anahtarını, mikrofon kayıtlarını public GitHub'a koyma. Otomatik push/deploy/yayın önceden onay ister. Kullanıcıya dosya sağlama görevi verme; sadece gerekli hesap/onay ve gerçek cihaz kurulum/ölçüm adımlarını açıkla.
- Çalışan eski aşamaları yeni tasarım için baştan yazma. Git diff ve regresyon kontrolü. `docs/STATUS.md` her adımda gerçek durumu tutar.

## Devir kaydı biçimi

```markdown
## YYYY-MM-DD HH:mm · Aşama / commit
- Hedef:
- Değiştirilen dosyalar:
- Kararlar ve nedenleri:
- Kaynaklar / lisanslar / hash:
- Çalıştırılan komutlar ve gerçek sonuç:
- Emülatör / cihaz / Android sürümü:
- Test edilmeyenler ve blokaj:
- Geri dönüş yolu:
- Sıradaki tek görev:
```

## AI Studio ortamı yetersiz kalırsa

Ajan kendiliğinden bulut API eklemez. Native kod/fixture/test yazıp kaynak kontrolüne hazırlar. İçerik işlemesi için `tools/content/` altında Python CLI ve CI workflow oluşturur, kurulum/çalıştırma komutlarını belgeler. AI Studio gerçekten komut çalıştırabiliyorsa orada çalıştırır. Daha sonra yetkili masaüstü ajanı veya GitHub Actions aynı deterministik işlem hattını çalıştırabilir. GitHub bağlantısı, harici depolama oluşturma, ücretli video üretimi ve Play yayınlama otomatik olarak yapılabilecek varsayılmaz.
