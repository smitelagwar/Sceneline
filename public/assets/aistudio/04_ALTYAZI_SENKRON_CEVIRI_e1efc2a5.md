# Altyazı, çeviri, kelime zamanlaması ve senkronizasyon

## Tasarım ilkesi

Üç ayrı zaman alanı: kaynak video zamanı (`sourceMs`), fiziksel kesilmiş medya zamanı (`clipMs`), kullanıcı oynatma konumu (`positionMs`). İzinli, yeniden kodlanmış klipte `clipMs = sourceMs - originalStartMs`, fakat encoder başlangıç offseti/PTS ölçülerek normalize edilir. YouTube referansında `positionMs` kaynak videonun mutlak zamanıdır. Hız değişimi zaman kodunu değiştirmez. Duvar saati yerine oynatıcının medya saati tek gerçek kaynaktır.

### Altyazı üretim sırası

1. Aynı medya sürümüne ait izinli EN SRT/VTT varsa al; yoksa yalnız izinli dosyada ses analizi. YouTube için edit yetkisi olmayan caption API'ye veya undocumented endpoint'e güvenme.
2. FFmpeg ile 16 kHz mono PCM WAV çıkar (orijinal görüntü/sesi koru; analiz kopyası ayrı). Uzun kaydı VAD ile böl, chunk offsetlerini koru, 0.5–1 saniye overlap; duplicate satırları zaman ve metinle gider.
3. faster-whisper small.en / medium.en gibi adayları gerçek pilotla karşılaştır; CPU int8 ve GPU uyumlu float16 seç. Noise/müzik/hızlı aksan için doğrulanmış daha büyük model ancak gerekliyse. `language=en`, VAD, segment ve word timestamps açık; her sonucu model/sürüm ve parametreyle kaydet. Sessizlikte hallucination filtreleri, confidence düşükse ikinci geçiş veya karantina. ASR güveni doğruluk garantisi değil.
4. WhisperX forced alignment ile kelime zamanları; gerçek sesle metin uyuşmazlığında SRT'yi düzelt veya kelime bazını devre dışı bırak. Aksan, contraction, isim, overlap ve arka plan sesi hata kaynağı. `word.start/end` yoksa null. Tam zaman yoksa yalnız replik göster; kelime aralıklarını eşit bölerek sahte karaoke yok.
5. Türkçe çeviri: EN ID ve bağlam (önceki/sonraki 2–3 replik) ile doğal Türkçe. Literal anlam notu, kalıp/argo/register ve resmi/gündelik ayrımı isteğe bağlı. Kaynak metni ve zaman kodu değişmez. Ajan çeviriyi geliştirirken ters çeviri/ikinci değerlendirme ile anlam kaybını kontrol eder; model çıktısını "doğrulanmış insan çevirisi" diye sunma.
6. İçerik QA: ses dinleme, bağlam, hece kesilmesi, timebase, çeviri, iki dilli hizalama, küfür/yaş etiketi. İkinci ajan gerçekten sese erişemiyorsa `UNVERIFIED_AUDIO` durumu ve pilot dışı yayın engeli. Model tarafından üretilen bütün içerik otomatik PASS olmaz.

## Yapay zekâya çeviri istemi

> Yalnız lisanslı verilen replikleri çevir. Her kayıt için aynı `id` ve tam EN metin korunacak. Önceki/sonraki replik bağlamını kullan. Türkçe doğal, kısa ve anlamı koruyan bir dilde olsun. Özel ad, negation, tense, modal, idiom, hitap ve argo anlamını kaybetme. Çevirisi bilinmeyen yerde tahmin uydurma; `needsReview=true` yap. Kayıt sırasını değiştirme. Yalnız JSON: `{id, tr, notes:[{spanEn, meaningTr, register}], needsReview}`. Zaman üretme. `spanEn` kaynak EN metninde gerçekten var olmalı.

JSON schema validation: id kümesi ve sıra tam; her ID benzersiz; TR boş değil; EN span gerçekten metinde var; insan veya ajan düzeltmeleri revision ile kaydedilir. Replik başı 1–2 kısa anlam notu; bütün kelimeleri renkli yapma.

## Veri sözleşmesi

```kotlin
// Kavramsal sözleşme; Room entity'leri ayrı, immutable UI model ayrı.
data class Cue(val id: String, val transcriptId: String,
    val startMs: Long, val endMs: Long, val text: String,
    val language: String, val speaker: String?, val source: TimingSource)
data class WordTiming(val cueId: String, val ordinal: Int,
    val display: String, val startMs: Long?, val endMs: Long?,
    val lexiconIds: List<String>, val confidence: Float?)
data class CueLink(val enIds: List<String>, val trIds: List<String>,
    val method: String, val confidence: Float?)
enum class TimingSource { SRT, VTT, ASR, FORCED_ALIGNMENT, MANUAL }
```

Canonical EN cue ve TR translation ayrı. Kaynak altyazı bloğu ile eğitim cümlesi aynı değildir; bir sentence birden fazla cue içerebilir, cue içinde iki konuşmacı olabilir. Orijinal ham SRT/VTT saklanabilir (hak izinliyse); normalize edilmiş veri revision ile üretilir. UTF-8 BOM, CRLF, SRT virgül/VTT nokta, çok satır, WEBVTT NOTE/STYLE, HTML-like formatting, negatif/geçersiz süreler, overlap, boş cue, karaoke tag ve markup güvenli işlenir. Kontrolsüz HTML çalıştırma. Desteklenmeyen biçim açık hata. Kelime sınırları Unicode codepoint/UTF-16 offset farkları test edilir.

### İngilizce/Türkçe eşleme

Kendimiz çevirdiğimiz içerikte ID'ler aynı ve zaman miras alınır. İki bağımsız altyazı varsa satır numarasıyla eşleme yok. Normalize timeline, örtüşme oranı (intersection/union veya kısa cue süresi), sıra ve komşu cümle kullan; 1:1, 1:N, N:1 eşleşme. Düşük güvenilirlikte ayrı altyazı satırı ve manuel editor. Sadece anlam modelini kullanarak sahte kesin eşleme yapılmaz. Mevcut `turkish-alignment.ts` kelime eşleştirmesi için referans; çeviri motoru değil.

### Oynatım algoritması

- `PlayerClock` native media `currentPosition` veya IFrame `getCurrentTime` callback. Replik araması sorted starts + active interval index; overlap durumunda birden çok cue döndür. Çok uzun overlap için interval tree veya prefix maxEnd; binary search yalnız en son başlangıca bakıp diğerini kaçırmamalı.
- Native için aktif oynatımda yaklaşık 30–50 ms tick (ölçümle ayarla); pause/seek/discontinuity/ended olayında anında güncelle. UI yalnız activeCueIds veya activeWordOrdinal değişince recompose; progress slider ayrı state. Arka plan/ekran kapanınca tick durur. Her tick Room yazımı yok.
- YouTube callback hassasiyeti garanti değil; başlangıç keyframe, reklam, buffering, playback speed ve callback gecikmesi olabilir. `endSeconds` resmi API ile kontrol; seek sonrası end parametresi davranışını yeniden test et. Hassas karaoke/AB doğruluğu vadetme. Reklamları kesmeye yönelik kontrol yok. Sağlıklı callback yoksa timestamp paneli yalnız manuel referans olarak gösterilir.
- A–B: seek A, play, B sınırında pause veya tekrar; kullanıcı değiştirirse eski coroutine iptal; nesil token ile eski callback yok say. Native fiziksel kesilmiş klipte MediaItem clipping/playlist repeat kullan; daha uzun klipte seek ve tolerance. Reklam veya YouTube limitlerinde loop özellikleri kısıtlıdır.
- Kaydırma: transcript auto-follow, kullanıcı manuel kaydırınca askıya al; "şimdiki repliğe dön" butonu. Repliğe basınca seek; video oynarken kelime sheet açılırsa isteğe bağlı pause; sheet kapanınca kullanıcının önceki niyetiyle devam.

### Manuel düzeltme ve drift

`t_corrected = a * t_original + b` (a>0). b ms; EN/TR ayrı offset. İki anchor ile a=(v2-v1)/(s2-s1), b=v1-a*s1; daha çok anchor monoton piecewise linear. End > start, timeline sınırına göre clamp; source verisi immutable, düzeltme revision. Farklı kurgu varsa otomatik remap yerine doğru sürüm veya yeni ASR. ffsubsync/ALASS yalnız izinli medya için worker opsiyonu. Test: ±2 s, 24/25 fps drift, sahne kesisi, overlapping cue, seek sonrası doğru state.

## Kabul hedefleri (ölçülecek, hazır sonuç değil)

- Native player/replik UI zaman farkı p95 ≤100 ms (referans medya saati; ASR doğruluğundan ayrı); hazır doğrulanmış cue sınırı insan referansına p95 ≤250 ms hedefi. Kelime timing için 30+ elle işaretli kelimede p95 ≤200 ms hedefi; karşılanmazsa kelime vurgusu kapatılır. Gerçek ses QA ve UI senkronizasyonu farklı ölçümler.
- Pilot 50 klipte tüm ID ve sınırlar geçerli, negatif süre yok, TR anlamı değiştiren kritik hata yok. Rastgele örneklem yerine ilk pilotun tamamını kontrol et; büyüyen katalogda risk temelli ve rastgele örneklem + otomatik gate.
- Oynatma 0.75×/1×/1.25×, seek, pause/resume, offline, lifecycle, reklam/silinen YouTube senaryoları ayrı. YouTube zaman hassasiyeti native hedefleriyle kıyaslanmaz.
