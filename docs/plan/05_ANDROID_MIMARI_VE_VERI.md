# Native Android mimarisi, veri, güvenlik ve performans

## Teknoloji seçimi

| Alan | Varsayılan seçim | Neden / sınır |
|---|---|---|
| UI | Kotlin, Jetpack Compose, Material3 | Native; özel sade bileşenler, adaptif layout |
| Mimari | ViewModel + immutable UI state, UDF, coroutines/Flow | Test edilebilir, state restore |
| Veri | Room + FTS4, DataStore preferences | Offline query, transaction, migration |
| Medya | AndroidX Media3 ExoPlayer, Compose veya PlayerView interop | Donanım decoder, seek, clipping; stabil sürüm |
| YouTube | Resmî IFrame Player API WebView adaptörü; wrapper spike | Wrapper resmi SDK değildir; policy/client identity uyumu şart |
| Ağ | OkHttp + kotlinx.serialization (gerekli olunca) | TLS, timeout, streaming; manifest/izinli medya |
| İş | WorkManager (kısa kalıcı işler), uygun Media3 download service/Android kullanıcı başlatmalı transfer API | Güncel Android foreground service kuralları; sonsuz background job yok |
| DI | İlk dikey dilimde manuel constructor DI, karmaşıklık gerekirse Hilt | Gereksiz Gradle/KSP yükü önlenir |
| TTS | Offline voice destekli Android TextToSpeech başlangıç; sherpa-onnx/Piper model opsiyonel | Orijinal klip sesi ile öğretmen sesi ayrı; online voice yasak |
| ASR | Opsiyonel sherpa-onnx veya whisper.cpp; Android'de kullanıcı kaydı | Model/ABI/lisans ve gerçek cihaz spike, tüm katalog hazırlığı Android'de değil |
| Test | JUnit, coroutine-test, Room instrumentation, Compose UI test, Macrobenchmark/Baseline Profile | Ölçülebilir hız ve regresyon |

Önerilen minSdk 26 (Android 8) veya bağımlılık/cihaz hedefi gerektirirse 28; gerçek kitle ihtiyacına göre ADR. targetSdk/compileSdk yayın anındaki Play gereklilikleri ve AI Studio desteklediği stabil SDK'ya göre doğrulanır. Sürüm numaralarını ezbere sabitleme; AGP/Kotlin/JDK/KSP uyum tablosu oluştur. ABI arm64-v8a cihaz öncelik, x86_64 emülatör; yerel model aşaması ABI availability test. Play AAB ve gerekirse debug APK, imza kullanıcı kontrolünde. Web/PWA değil.

## Repo düzeni

Başlangıçta tek `:app` modülü, package-by-feature. Build ve test stabil olunca gerektikçe Gradle modülüne ayır; ilk gün 20 modül oluşturma.

```text
app/src/main/java/.../
  core/{model,db,network,design,media,security}/
  feature/{home,discover,player,library,review,dictionary,progress,settings}/
  data/{lexicon,catalog,media,learning}/
  domain/{timing,learning,alignment,search}/
app/src/main/assets/{seed,lexicon}/
app/src/test/ ...
app/src/androidTest/ ...
tools/content/{discover.py,rights.py,transcribe.py,segment.py,translate.py,encode.py,validate.py,publish.py}
tools/lexicon/{import_lexicon.py,validate_lexicon.py}
docs/{STATUS.md,DECISIONS.md,benchmark.md,content-rights/}
AGENTS.md
DEGISIKLIK_KAYDI.md
```

## Player soyutlaması ve yaşam döngüsü

```kotlin
interface ScenePlayer {
    val state: StateFlow<PlayerState>
    val capabilities: PlayerCapabilities
    suspend fun prepare(source: SceneSource)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun release()
}
// PlayerCapabilities: offline, exactClip, wordTiming, allowedSpeed, nativeLoop,
// externalTranscriptAvailable; değerler kaynağın izinleri VE teknik yeteneklerinden türetilir.
```

İki implementasyon: `Media3ScenePlayer` ve `YouTubeScenePlayer`. Native Player main application looper üzerinde erişilir. YouTube yalnız resmi player bridge ile, dış URL intent fallback, resmi player boyut minimumları (en az 200x200 ve kontroller sığmalı), client identity/Referer ve Android WebView gereklilikleri kontrol edilir. Wrapper'ın desteklemediği şey varsa documented IFrame API ile minimal adaptör; native HTTP'den YouTube stream çıkarılmaz. WebView file access kapalı, yalnız güvenilen local player HTML/origin ve HTTPS allowlist, arbitrary navigation dışarı açılır, JS bridge dar ve tipli; mixed content yok. IFrame'ı viewport'tan gizleyerek playback yok. YouTube online görünür ve kullanıcı kontrollü; ads/captions/logo overlay ile kapatılmaz. 101/150/153 ve diğer playback hatalarını test et; asla hack ile aşma.

Native feed: tek player instance ekran scope'unda, `onStop`/navigation ile pause/release; orientation restore için sceneId/position persisted. Ses odağı ve kulaklık çıkarma, çağrı, uygulama arka planı, process death. Yalnız izinli medya için gelecekte media session/background playback, ilk sürümde yok. Oynatma state makinesi Idle → Loading → Ready → Playing/Paused/Buffering → Ended/Error; explicit seek ve generation ID; tek coroutine tick. `PlayerView` veya Media3 Compose Player stable sürüme göre; her recompose'da player yaratma.

## Room veri tabanı

| Tablo | Anahtar / kritik alanlar |
|---|---|
| LexiconEntry | stable upstream id, track, word, gloss, raw sourceVersion |
| LexiconExample | entryId + ordinal, en/tr/k/n/bad/good |
| LexiconSearchFts | normalize word/lemma/gloss/phrases, content mapping |
| Source | sourceId, provider, sourceUrl, videoId?, sourceRevision, rightsId |
| RightsRecord | evidenceUrl, attribution, license, approved permissions, checkedAt |
| Clip | clipId, sourceId, originalStart/End, mediaHash?, quality, estimatedLevel |
| Cue | cueId, clip/transcriptId, language, start/end, revision, timingSource |
| WordTiming | cueId+ordinal, start/end nullable, surface, confidence |
| CueLink | alignment many-to-many through join rows |
| ClipLexiconLink | clipId, cueId, lexiconId, range, match quality |
| Download | contentHash, file path, bytes, status, lastAccess, packageVersion |
| SavedExpression | user entry, lexiconId optional, cueId, source ref, own notes |
| ReviewEvent | UUID, targetId, skill, taskType, result, hint, time, contentRevision |
| ReviewState | targetId+skill, due/stability/difficulty, algorithmVersion |
| PlaybackHistory | clipId, pos, lastWatched, completion |

Foreign key, index clipId/startMs/dueMs/lexiconId. Rights and learning data separate; content deletion cascades media/cue but user review history references stable target without retaining disallowed text. Migration tests and versioned schema exports; destructiveMigration yasak. Network/DB/file IO Dispatchers.IO, parse/align Default; UI main. FTS tokenization Turkish/English, apostrophe and contractions; prefix search safely escaped; `LIKE` wildcards and SQL injection tests. Seed import transaction + count/hash; version update idempotent; user progress preserved.

## Offline, cache ve güncelleme

- APK küçük hazır seed; `assets` kaynaklarını import et; large media app-private files/cache, Room'da BLOB tutma. İndirilebilir içerik immutable SHA-256, length ve MIME kontrolü; temp + atomic rename. Download cancel/resume destekleniyorsa Range + ETag; aksi baştan al. Hash yanlışsa sil ve retry; max 3 exponential backoff, kullanıcı tekrar deneyebilir.
- Varsayılan medya kota 250 MB (öneri), kullanıcı yönetebilir. LRU sadece cache; pinned downloads otomatik silinmez. `getAllocatableBytes`, düşük depolama mesajı. Clear app data/uninstall kaybı açıklanır; offline internet yokken katalog ve kayıtlı lisanslı medya çalışır. YouTube için cache/download yapılmaz; online-only etiket.
- Manifest sürümlü, signature/hash verification; public key app içine gömülür, imza key CI secret. İlk pilot bundled data, yayın servisinin olmaması blocker değildir. Catalog update atomik; son iyi sürüm rollback. Offline yeni lisans durumu öğrenilemeyeceği için bağlantı geldiğinde rights recheck; revocation mekanizması.
- Kullanıcı verisini buluta göndermek yok. İsteğe bağlı ilerleme aktarımı SAF ile yerel export (yalnız kullanıcı isterse; video/metin hakları ayrıca). Otomatik web/Android eşitlemesi yok; mevcut web progress'in ID mapping'i uyumlu ama ayrı. Hesap/kişisel ikinci beyin bağlantısı ayrı onay ve tasarım gerektirir.

## Güvenlik ve izinler

INTERNET yalnız online kaynak/paket; RECORD_AUDIO yalnız shadowing açıldığında runtime izin. Geniş dosya erişimi, SMS, konum, kişisel hesap izinleri yok. Kayıtlar local private, saklama varsayılan kısa ve kullanıcı silebilir; arka planda mikrofon yok. TTS voice `isNetworkConnectionRequired` false; offline ses yoksa bildir, opsiyonel model indir. API token APK, log, commit içine gömülmez. HTTPS cleartext off; manifest URLs allowlist ve redirect validation; ZIP path traversal, decompression bomb, dosya/satır sayısı limitleri. JSON/SRT text sanitized; media decoder hatası yönetilir. Privacy policy, Play Data Safety (YouTube player'ın kendi veri paylaşımı ve mikrofon dahil), içerik yaş derecesi ve üçüncü taraf bildirimleri. Telemetri varsayılan kapalı, tanılamalar yerel ve PII'siz.

## Performans hedefleri ve ölçüm

Gerçek cihaz (ör. 4–6 GB RAM orta segment arm64) ve bir düşük segment cihaz seç, model/OS kaydet. Release benzeri R8 build. Hedefler başlangıç hipotezi: cold start p95 ≤1.5 s (seed yüklenmiş), offline klip ilk kare p95 ≤300 ms, offline replik geçişi ≤100 ms, scroll jank ≤5% (frame deadline), yerel sözlük sorgusu p95 ≤50 ms, aktif player+UI PSS ≤250 MB (ASR hariç), 20 dk oturumda OOM/ANR yok. İlk import ayrı ölçülür; ağ YouTube için TTFF/seek p50/p95 ayrı, internet koşullarıyla raporlanır, garanti yok. 60/90/120Hz uygun frame bütçesi. Baseline Profile ve Macrobenchmark ile en az 10 tekrar; cihaz ısısı, network, cache cold/warm ayrı. Katalog büyüklüğü 10k/50k cue ile stress. Aşırı prefetch yok: bir sonraki izinli klip küçük metadata ve gerekirse bir media buffer; YouTube player çoğaltılmaz. Model aşamasında güç/ısı ve RAM ölçümü, kullanıcı iptali. Performans hedefi tutmazsa kanıtla, iyileştir veya kapsamı düşür; "en hızlı" iddiası yok.
