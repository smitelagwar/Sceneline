# Medya temini, haklar ve otomatik içerik fabrikası

## 1. Kaynak politikası — yayın öncesi kesin kapı

**3–5–10 saniyelik bir kesit, otomatik telif serbestliği sağlamaz.** Türkiye FSEK istisnaları sınırlıdır; eğitim uygulaması olmak veya kaynak belirtmek tek başına izin değildir. YouTube Terms ve Developer Policies medya indirme/depolama/değiştirme, oynatıcı müdahalesi ve API Data kullanımı bakımından ayrıca bağlayıcıdır. Plan hukuki görüş değildir; geniş ticari katalog/yayın öncesi hak uzmanı incelemesi gerekir.

| Durum | Yapılacak | Yapılmayacak |
|---|---|---|
| Standard YouTube, embed izinli | Resmî player içinde video ID ve start/end; kaynak bağlantısı; bağımsız özgün ders notu | İndir, kes, yeniden host et, altyazı scrape et, sesi ayır, reklamları atla/gizle |
| YouTube CC BY etiketi | Keşif sinyali; hak sahibini, medya/altyazı ve müzik haklarını doğrula; bağımsız izinli download kaynağı ara | CC etiketiyle YouTube indirme koşullarının kalktığını varsay |
| Doğrudan CC0/CC BY dosyası | Lisans, kaynak, sürüm ve atıf doğrula; izin varsa kes/çevir/dağıt | Üçüncü taraf müzik/kişilik/marka haklarını otomatik geçerli say |
| CC BY-SA | Uyarlama lisans koşulunu incele, türev paketin lisansını uygun tut | Kapalı lisansla yeniden dağıt |
| ND, NC, belirsiz veya ticari film | Varsayılan karantina; yazılı izin varsa kapsamıyla ilerle; embed uygunsa ayrı | Sahne küçük diye yayımla, çeviriyi izinli san |
| Özgün AI içeriği | Özgün senaryo, lisansı uygun ses/görüntü, üretim kaydı; sentetik etiket | Film karakteri/aktör taklidi, izinsiz ses klonlama, marka ihlali |

YouTube resmi embed içindeki caption kullanıcıya gösterilebilir, fakat IFrame API üçüncü taraf videonun tam altyazı metnini indiren bir yöntem değildir. `captions.download` video altyazısını düzenleme izni ister. Eğitim panelinde tam EN/TR replik metni ancak ayrı izinli kaynak (hak sahibi, açık lisanslı transkript, kendi orijinal ders içeriği) varsa kullanılır. Ajan rastgele video konuşmalarını otomatik çekerek veri seti kuramaz. İzin yoksa referans video + özgün açıklama, tam ders yerine gösterilir. YouTube'a bağlı öğrenme etkinliği videoyu izlemek için zorunlu geçit olamaz; kullanıcı playback kontrollerini özgürce kullanır.

## 2. Ajanın video bulacağı kaynaklar

**İlk pilot:** Blender Studio Sprite Fright, Wikimedia'da doğrudan medya + EN SRT. Kaynak dosyanın CC BY 4.0 olduğunu doğruladık; tam video ile altyazının aynı sürümünü seç. Altyazının kendi lisansını ve atıf bilgilerini de ayrıca kontrol et. Kaynakta korku içeriği var; çocuklara yönelik varsayılan paket için uygun olmayabilir. Pilot teknik test içindir.

- https://commons.wikimedia.org/wiki/File:Sprite_Fright_-_Blender_Open_Movie-full_movie.webm
- https://commons.wikimedia.org/wiki/TimedText:Sprite_Fright_-_Blender_Open_Movie-full_movie.webm.en.srt
- https://studio.blender.org/films/ — açık filmler; her eserin ayrı koşulu, diyalog yoğunluğu.
- https://commons.wikimedia.org/ — MediaWiki API/Commons search ile video ve lisans metadata keşfi. Dosya sayfası lisans ve özgün URL kanıtı.
- https://archive.org/details/movies ve https://archive.org/details/prelinger — arşiv; her dosyada özgün hak kaynağını doğrula. Arşivde bulunmak kamu malı demek değil.
- https://www.youtube.com/ — keşif için resmi web araması veya yetkilendirilmiş Data API. Resmi kanal, `embeddable`, süre, ülke/kitle kısıtı ve dil doğrulama. API anahtarı veya OAuth gerekiyorsa ajan yetkisi yoksa manuel keşif/curated ID listesi ile başlar; anahtar uygulamaya gömülmez. Rastgele iframe ID'leri uydurma.
- Özgün diyalog: ajan, CEFR sözlüğünden hedef ifadeler seçerek 5–15 sn senaryolar yazar; lisansı uygun yerel TTS (ör. Piper/sherpa-onnx model lisansı ayrıca) ile ses ve basit animasyon/kinetik görsel üretir. Bunlar gerçek film olarak etiketlenmez. Ücretli video üretim servisi zorunlu değil.

İlk içerik hedefleri: A1–B2 öncelikli, 12 teknik pilot klip → 50 doğrulanmış ders → 200 klip → 1.000+ ancak kalite/izin kapasitesi varsa. 50 klip için 50 farklı film gerekmiyor; 5–10 diyalog yoğun izinli eser yeterli olabilir. Aynı filmi kopya kliplerle doldurma; çeşitli aksan ve bağlam hedefle. Bu adetler hedef, mevcut içerik sayısı değil.

## 3. İçerik fabrikası (uygulamadan ayrı)

`tools/content/` altında Python CLI + testler + manifest. AI Studio çalıştırabiliyorsa kendisi, değilse GitHub Actions veya masaüstü ajanı. Ağır iş Android'de veya AI Studio'nun emülatör UI thread'inde yapılmaz. Her iş idempotent ve checkpoint'li. Ajan yalnız izinli girdiler üzerinde çalışır.

1. `discover`: kaynak adayları, URL, eser sahibi, video türü, dil, süre, lisans delili ve zaman. Her aday `DISCOVERED`.
2. `verify-rights`: indirme/işleme/çeviri/dağıtım/atıf yetkileri ayrı boolean; gerekirse `REVIEW_REQUIRED`. Eserin kendisi, ses, altyazı ve poster haklarını ayrı doğrula. İzinleri kanıtlayan URL ve tarih olmadan `APPROVED` yok.
3. `ingest`: yalnız izinli doğrudan dosyayı al. SHA-256, MIME ve ffprobe; orijinal sürüm/çözünürlük/süre/track metadata. YouTube için dosya yok; yalnız referans ve izinli bağımsız ders verisi.
4. `transcribe`: hazır lisanslı İngilizce SRT tercih; yoksa faster-whisper; kısa ses parçaları, VAD, confidence ve hata kaydı. 04 numaralı dosyaya uy.
5. `segment`: tam düşünce içeren 3–10 sn konuşma; sınırda nefes payı 150–350 ms; gerekirse 10–20 sn. 3/5/10 sn sabit doğrama değil. Gürültü, küfür, kesik hece, müzik baskısı, aynı anda konuşanlar işaretlenir. VAD + noktalama + anlam segmenti; birden çok replikte bağlam korunur.
6. `translate`: bağlamlı EN/TR, kelime ve chunk etiketleri, doğal çeviri; doğrulama. İçerik üretiminde izinli medyayı işleyebilen ajan/yerel model; Gemini API zorunlu değil.
7. `encode`: izinli medya için FFmpeg; MP4 H.264 + AAC LC, yuv420p, 480p/720p, 24/30fps veya kaynak framerate, faststart. Re-encode ile doğru kesit, keyframe öncesi yanlış replik riskini azalt. Ses seviyesini dengeli tut, clipping ve yapay hız değişiminden kaçın.
8. `validate`: klip süresi, codec, decode, manifest hash, altyazı sınırı, sessizlik, transcript/dil, izin ve güvenlik. İkinci bağımsız ajan çeviri ve zaman denetimi; ses gerçekten dinlenmeden yüksek güven etiketi yok. Belirsiz içerik karantinada.
9. `publish`: immutable media hash ve versiyonlu JSON paket; yalnız PASS. İlk offline demo APK asset veya küçük indirilebilir paket. Büyük medya GitHub git geçmişine konmaz. Dağıtım seçilirse kullanıcının onayladığı HTTPS object storage/CDN; ücretsiz plan/kota ve maliyet doğrulaması. Sunucu yoksa demo APK asset ile çalışır, geniş katalog hazırmış gibi gösterilmez.
10. `recheck`: YouTube embed ve hak durumu düzenli kontrol; silinen içerik devre dışı, hak iptali durumunda yeni indirme kapatılır; yerel paketleri güvenli biçimde invalidate et. Kullanıcı ilerlemesi korunur; hakka tabi medya/metin kaldırılır.

### Örnek izinli medya FFmpeg komutu

```bash
# INPUT yalnız izinli bağımsız dosya; START/DURATION analizden türetilir.
ffmpeg -ss "$START" -i "$INPUT" -t "$DURATION" -map 0:v:0 -map 0:a:0 \
  -vf 'scale=-2:720' -c:v libx264 -preset medium -crf 23 -pix_fmt yuv420p \
  -c:a aac -b:a 96k -movflags +faststart "$OUTPUT"
```

Kaynak 720p'den küçükse büyütme; portrait içerik için boyut sınırını uyarlayan filtre; ses kanalı olmayan dosya ders olarak kabul edilmez. Kod, YouTube URL'sini bu komuta geçirmemelidir. FFmpeg dağıtım lisansını ayrıca değerlendir; bu araç üretim worker'ında kalır, APK'ya eklenmez.

## 4. Katalog şeması (örnek, gerçek hak kaydı değil)

```json
{
  "schemaVersion": 1,
  "clipId": "clip_uuid",
  "sourceId": "source_uuid",
  "provider": "LICENSED_MEDIA",
  "sourceUrl": "https://example.invalid/source",
  "sourceRevision": "sha256:...",
  "originalStartMs": 6200,
  "originalEndMs": 11200,
  "media": {"url": "https://example.invalid/clip.mp4", "sha256": "...", "bytes": 0},
  "rights": {"state":"REVIEW_REQUIRED", "license":"UNVERIFIED", "evidenceUrl":null, "checkedAt":null, "canDownload":false, "canAdapt":false, "canDistribute":false, "canTranslate":false},
  "transcriptId":"transcript_uuid",
  "cefrEstimate":"A2",
  "qualityState":"DRAFT"
}
```

YouTube türü `videoId`, `originalStartMs`, `originalEndMs` saklar; `media.url` ve offline download alanı bulunmaz. API-derived metadata platformun güncel saklama/yenileme kurallarına tabi. İçerik ve katalogda erişim anahtarı, imzalı geçici URL veya kullanıcının kişisel verisi yok. `READY` yalnız doğrulanmış hak + QA sonucu; test fixture için ayrı `TEST_ONLY`.

## 5. Boyut ve maliyet

1.0 Mbps toplam bit hızında 5 sn yaklaşık 0.625 MB, 10 sn 1.25 MB, 1.000 adet 10 sn klip yaklaşık 1.25 GB (ek yük ve poster hariç). Kullanıcıya başlangıçta 10–30 MB demo hedefi, varsayılan 250 MB indirilebilir medya kotası (değiştirilebilir), Wi-Fi-only ve paketin boyutu gösterilir. 1000 klibi APK'ya gömme. Lisanslı katalog için CDN maliyeti trafikle artar; sıfır maliyet garanti edilmez. YouTube izleme internet tüketir ve offline kopya yapılamaz.
