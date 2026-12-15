# Mevcut English reposunun entegrasyonu ve öğrenme motoru

## Doğrulanmış kaynaklar

- Canlı web: https://muhendislik-site.vercel.app/ingilizce
- Uygulama kaynak deposu: https://github.com/smitelagwar/english (main, public)
- Veri: `public/data/ingilizce-lexicon.v1.json` — 9.452 CEFR A1–C2, PV (phrasal verbs), GK (gündelik kalıp), ED (eşdizim) kaydı; proje günlüğüne göre yaklaşık 33 bin örnek cümle. Tam JSON bu plan oluşturulurken sayılmadı; import aşamasında gerçek sayılar çıkarılacak.
- Şema: `src/lib/ingilizce/types.ts` (bu dosya okundu). `LexiconBundle`: v, builtAt, total, counts, sections, items. `LexiconItem`: id, t, c, w, tr, p?, s, ex?, ext?, exs?, tip?, pt?, tg?. `LexiconExample`: k (`ex`, `q`, `warn`, `sense`, `dial`), en, tr, l?, n?, bad?, good?. Alanların anlamını mevcut loader ve UI üzerinden teyit et; tahminle dönüştürme.
- `DEGISIKLIK_KAYDI.md` (okundu): offline/kotasız, öğretmen telaffuzu, sade UI, gerçek test. Eski `biliyorum/bilmiyorum/none` durumları ve legacy mapping var. Bu durumlar ölçülmüş beceri değil, kullanıcı beyanı.
- İkinci beyin: https://github.com/smitelagwar/ikinci-beyin (özel); `projects/ingilizce/README.md`, `Defter.md`, `Kurallar.md`, seviye listeleri. Kişisel kayıtlar uygulama seed'i değildir. Yalnız genel öğretim tercihleri referans: hata olunca doğal düzeltme, kısa Türkçe açıklama, farklı bağlamda tekrar; tanıma ve üretimi ayır. Yeni uygulamanın private repo erişimi gerekmiyor. Dosyalara değişiklik yapılmayacak.

## Kayıpsız aktarım sözleşmesi

Ajan public repo'dan belirli commit'e bağlı veriyi alır; HEAD'e göre her build'te değişen veri indirme. `source_commit`, `sha256`, `source_url`, `retrieved_at`, `license_status` ve dönüşüm sürümü kaydedilir. Repo public olması yeniden dağıtım lisansı değildir; kullanıcı kendi eserlerini kullanmayı talep ediyor, fakat içindeki üçüncü taraf sözlük/örnek kaynakları ayrıca incelenmeli. Yetkisiz veri dağıtılmasın. Lisans belirsizliği varsa kişisel prototip ve yayın kapsamı ayrılır; gerekirse hakları açık özgün seed ile geçici test. Tam veri aktarımı olmadan "9.452 kelime eklendi" denmez.

`tools/lexicon/import_lexicon.py --source ... --commit ... --out ...` çıktısı: canonical JSON veya prepackaged SQLite, rapor, hash. Alanları silme; Kotlin `@SerialName` ile eşle; upstream ID anahtar. İçeriği değiştirmek gerektiğinde source raw ve normalized alan ayrı; Unicode NFC, lowercase Locale.ROOT İngilizce, Türkçe arama için Locale tr ve diacritics fallback. Aynı kelimenin farklı sense ve POS'u doğru ayrılır. Kayıt sayısı, track counts, ID uniqueness, örnek cümle sayısı, null alanlar, schema version doğrulanır. Unknown field log; desteklenmeyen schema karantinada. Stable ID değişmedikçe user progress korunur. Yenileme transaction ve rollback, yeni sürümden silinen kayıt orphan olarak korunur.

### Mevcut koddan taşınacak algoritmalar (TypeScript çalıştırma değil, Kotlin portu)

| Kaynak | Yeni uygulamada |
|---|---|
| `word-lookup.ts`, `supplemental-glossary.ts` | Token ve kelime/lemma arama |
| `phrase-chunks.ts`, `phrase-expressions*.ts` | Longest match, phrase/kalıp tanıma, contraction |
| `turkish-alignment.ts` | EN/TR span eşleme, morfoloji; yalnız güvenilir eşleşme |
| `phrase-drill.ts`, `audio-quiz.ts` | Cloze, yanıltıcı seçenek, homophone kontrolü |
| `speech-pronunciation.ts` | Telaffuz normalizasyonu; native TTS adaptörüyle yeniden test |
| `types.ts`, `lexicon-loader.ts` | ID ve veri şeması |
| `tests/ingilizce/engine.test.ts` | Golden fixture'lar, test vektörleri; izin varsa yeniden kullanım |

Web UI, Motion, OPFS, IndexedDB, Piper WASM runtime ve React bağımlılıkları native projeye alınmaz. Port işleminde davranış testi: `get held up` → `hold up` (uygun sense), `I'm`/`I am`, possessive `'s`, `didn't`, `looked forward to`, `record` noun/verb, Türkçe ek zincirleri, false positive short tokens (at/the/in). Kelimeyi `includes` ile arama yok; token/span, lemma ve bağlam kullan. Belirsiz anlamda alternatifleri göster. Cümlede görünmeyen kelimeyi etiketleme. Phrasal verb ayrılabilir biçimler için sınırlı pattern ve golden test; güven düşükse otomatik kart üretme.

## Öğrenme motoru

`ReviewEvent` append-only; hedef `lexiconId+sense` veya özgün expression ID; skill (`READ_RECOGNITION`, `LISTEN_RECOGNITION`, `CONTEXT`, `DICTATION`, `PRODUCTION`, `SHADOWING_SELF`); evidence source, correctness, hint level, latency, date, clipId, contentVersion. Video izleme tamamlandı diye mastery verme. Öz beyan ayrı. Dikte için Levenshtein token alignment, insertion/deletion/substitution; noktalama, capitalization, accepted contractions ayrı; kabul edilmiş alternatif JSON. Anlam testinde soru seçenekleri gerçek bağlama uygun; birden fazla doğru seçenek varsa soru yayımlanmaz. Serbest üretimde doğrulanmamış model skoru yok.

### FSRS

İlk prototipte basit due-date ve iki durumlu self-report; A4'te https://github.com/open-spaced-repetition/FSRS-Kotlin değerlendir. Repo FSRS v6 Kotlin implementasyonu sunuyor; lisans, API, doğruluk ve test vektörleri incelenmeden doğrudan ekleme. Scheduler skill bazlı target için ayrı durum; aşırı kart çoğalmasını önlemek üzere ilk iki beceri tanıma ve aktif hatırlama ile başla. Rating Again/Hard/Good/Easy; ipucu kullanımı rating üst sınırını düşürebilir, kesin mapping testle kalibre edilir. Kullanıcı kendini değerlendirebilir. Varsayılan hedef retention 0.9 aday değer; gerçek kullanım ölçümü, yeni kayıt azlığında varsayılan parametre. Timezone, clock rollback, DST, aynı gün tekrar, missed days, migration test. FSRS algoritma sürümü kayıtlı; kişisel parametre eğitimi için yeterli veri yoksa varsayılan kullan.

### Kişiselleştirme

Günlük kuyruk: overdue → zayıf ama sık görülen ifadeler → yeni hedef. Bir klipte çok sayıda bilinmeyen varsa önce kısa sözlük hazırlığı; fazla kolay ise bir üst seviye/aksan. İlk seviye seçimi A1–C2 öz beyanı veya kısa adaptif test; kesin CEFR seviyesi çıkarma. Kapsama = bilinen token sayısı / değerlendirilebilir token; özel isim, OOV ve ölçülmemiş ayrı. Kişisel bilinen listesi yeni app'te boş; web verisinin otomatik senkronize olduğu söylenmez. Kullanıcı isterse web ilerlemesi için ayrı, izinli import sonradan tasarlanır. Hedef örnekleri: afford, avoid, borrow/lend, want vs want to; uygulama kullanıcının önceki kişisel hata kaydını herkese açık seed yapmaz, bunlar genel ders örneği olabilir.
