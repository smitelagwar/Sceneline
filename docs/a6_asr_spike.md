# A6 Yerel ASR Model Spike Raporu (`whisper.cpp` vs `sherpa-onnx` vs Android On-Device `SpeechRecognizer`)

- **Tarih:** 2026-12-11
- **Aşama:** A6 (Konuşma ve Gelişmiş Zamanlama)
- **Bağlayıcı İlke (`07_ASAMALAR_VE_TESTLER.md`):** Yerel ASR tamamen **isteğe bağlıdır**; model yoksa gölgeleme stüdyosu (mikrofon kaydı, ses dalgası, A/B referans karşılaştırma ve öz değerlendirme) %100 çalışır. ASR metin eşleşmesi **asla telaffuz veya akıcılık puanı** olarak sunulmaz.

---

## 1. Aday Karşılaştırma Matrisi

| Kriter | Android 13+ On-Device `SpeechRecognizer` | `whisper.cpp` (`ggml-tiny.en-q5_1`) | `sherpa-onnx` (Streaming Zipformer EN INT8) |
|---|---|---|---|
| **Lisans** | Android Platform API (ücretsiz) | **MIT** | **Apache-2.0** |
| **APK Boyutu Etkisi** | **0 MB** | ~2–4 MB JNI `.so` (`arm64-v8a` + `x86_64`) + ~31 MB harici ağırlık | ~12–18 MB ONNX Runtime `.so` + ~65 MB harici ağırlık |
| **Çevrimdışı Garanti** | Yalnız `isOnDeviceRecognitionAvailable == true` + `EXTRA_PREFER_OFFLINE` (buluta düşüş kapalı) | Tam çevrimdışı (ağırlık SHA-256 doğrulamalı) | Tam çevrimdışı |
| **Play Policy (DCL)** | Tam uyumlu | JNI `.so` derleme zamanında AAB/APK içinde paketlenmelidir; **asla runtime indirilemez**; yalnız `.bin` ağırlık indirilebilir | JNI `.so` derleme zamanında paketlenmelidir; yalnız `.onnx` ağırlık indirilebilir |
| **Hedef ABI** | Platform yönetimli | `arm64-v8a` (öncelik), `x86_64` (emülatör) | `arm64-v8a`, `x86_64` |
| **Minimum RAM Eşiği** | Cihaz yönetimli | `>= 3072 MB` (peak RSS ~180–240 MB) | `>= 4096 MB` (peak RSS ~250–350 MB) |
| **A6 Durumu** | **Aktif (Android 13+ cihaz içi paket varsa)** | **Ağırlık doğrulama/indirme katmanı hazır; JNI çıkarımı fiziksel cihaz ölçümü beklediği için kapalı (`jniRuntimeCompiled = false`)** | İkincil aday (boyut/RAM nedeniyle seçilmedi) |

---

## 2. Güvenlik, Donanım ve Dürüstlük Koruyucuları (Uygulandı)

1. **Termal & RAM & ABI Kapısı (`AndroidDeviceComputeMonitor`):**
   - `Build.SUPPORTED_ABIS` içinde `arm64-v8a` veya `x86_64` yoksa yerel model devre dışı bırakılır.
   - `ActivityManager.MemoryInfo.totalMem` `< 3072 MB` ise yerel model devre dışı bırakılır.
   - Android 10+ (`API 29+`) `PowerManager.currentThermalStatus >= THERMAL_STATUS_SEVERE` durumunda yerel ASR otomatik kilitlenir; kullanıcıya açık açıklama gösterilir.
2. **Play Policy Dynamic Code Loading (DCL) Engeli (`AsrModelManager`):**
   - `.so`, `.dex`, `.jar`, `.apk` uzantılı hiçbir dosya çalışma zamanında indirilemez.
   - Model ağırlıkları yalnızca HTTPS üzerinden, `Wi-Fi-only` tercihi ve disk boş alan tamponu denetlenerek indirilir; iptal edildiğinde `.part` korunur (`HTTP 206 Range` devam) ve SHA-256 uyuşmazlığında dosya otomatik silinir.
3. **Sahte Telaffuz Puanı Yasağı (`ShadowingTranscriptComparator`):**
   - ASR çıktısı `AnswerEvaluator.evaluateDictation` ile yalnızca kelime düzeyi `MATCH / SUBSTITUTION / DELETION / INSERTION` farklarını gösterir.
   - Ekranda açık uyarı yer alır: *"Yalnızca yerel konuşma-metin eşleşmesidir; telaffuz veya aksan puanı değildir."*
4. **Sahte Karaoke Yasağı (`CueTimelineIndex.activeWordOrdinalAt`):**
   - Canlı kelime takibi **yalnızca** `timingSource == FORCED_ALIGNMENT || MANUAL` ve geçerli `WordTiming(startMs, endMs)` varsa devreye girer. Mevcut SRT kliplerinde replik düzeyi takip korunur.

---

## 3. Fiziksel Cihaz Spike Prosedürü (NDK + Orta Segment ARM64 Cihaz)

Bu bulut konteynerinde Android NDK (`cmake`) ve fiziksel `arm64-v8a` cihaz / `adb` erişimi bulunmadığından `whisper.cpp` JNI derlemesi ve cihaz ölçümü **uydurulmamıştır**. Fiziksel cihazda etkinleştirme kapısı:

1. `whisper.cpp` (MIT, sabitlenmiş release tag) CMake hedefini `:app` modülüne yalnızca `arm64-v8a` ve `x86_64` için ekleyin (`android.defaultConfig.ndk.abiFilters`).
2. 4–6 GB RAM orta segment ARM64 cihazda 12 pilot replik üzerinde ölçüm alın:
   - **RTF (Real-Time Factor):** `<= 0.6x` (3 saniyelik replik `<= 1.8 s` çıkarım)
   - **Peak PSS artışı:** `<= 250 MB`
   - **Termal kararlılık:** 10 dakikalık ardışık gölgeleme oturumunda `THERMAL_STATUS_SEVERE` tetiklenmemesi
   - **WER:** Temiz İngilizce test setinde kabul edilebilir eşik
3. Tüm eşikler geçilirse `AsrModelManager` içinde `jniRuntimeCompiled = true` yapılıp `LocalAsrEngine` arayüzüne bağlanır; herhangi bir eşik başarısız olursa özellik kapalı kalır (`07_ASAMALAR_VE_TESTLER.md` §A6).
