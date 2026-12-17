# Kontrol Edilmesi Gereken Şeyler ve Zorunlu Doğrulama Kapıları (`VERIFICATION_AND_CHECKLIST.md`)

Bu dosya, her görevden önce, kod yazarken ve görevi teslim etmeden önce **tek tek kontrol edilmesi zorunlu** teknik, görsel, UX ve dürüstlük kapılarını listeler.

---

## 1. Kod Yazmadan Önce Kontrol (Pre-Flight)

- [ ] `MASTER.md`, **`ISTEMEDIKLERIM.md`** ve `docs/brain/` altındaki tüm 6 beyin dosyası okundu mu?
- [ ] Yapılacak değişiklik, **`ISTEMEDIKLERIM.md`** içindeki kullanıcının kırmızı çizgilerinden herhangi birini ihlal ediyor mu?
- [ ] İstenen değişiklik, `MISTAKES_AND_GUARDRAILS.md` içindeki 14 kritik güvenlik duvarından herhangi birini ihlal ediyor mu (yeni `LazyColumn`/`LazyRow` listelerinde `key` + `contentType`, yeni UI/model sınıflarında `@Immutable`, oynatıcıda `chromeUiState` izolasyonu, 0 altyazısız sahne, 0 `Modifier.composed`, non-wildcard `baselineProfiles/startup-prof.txt`, `WebView` dokunma yalıtımı ve `Flicks` `Layer 0` + `currentPage` + `DeckBudget` hız kilidi dâhil)?
- [ ] `namespace = "com.example"`, `applicationId = "com.aistudio.sceneline.kxmrqv"`, `signingConfigs`, `debug.keystore` ve `metadata.json` (`MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`) dokunulmadan korunuyor mu?
- [ ] Yeni kütüphane eklenecekse gerçekten gerekli mi, yoksa mevcut bağımlılıklarla temizce yapılabilir mi?

---

## 2. Oynatıcı & WebView Özel Güvenlik Kontrolü (WebView'e Dokunulduysa ZORUNLU)

- [ ] HTML **asla `loadDataWithBaseURL` ile yüklenmiyor**; yalnızca bellek içi HTTPS `https://com.aistudio.sceneline.kxmrqv/player.html?v=<seq>` HTTP `200` olarak `shouldInterceptRequest` içinden servis ediliyor.
- [ ] Bölgesel Google alan adları (`google.com.tr` vb.) izinli, sahte alan adları (`evil-google.com.tr`, `google.com.evil.com`) engelli.
- [ ] Alt çerçeve (`!request.isForMainFrame`) yönlendirmeleri `isAllowedSubframeNavigation` ile ayrılmış; `blob:https://...` ve güvenli `data:image/...` kaynakları açık.
- [ ] `WebView` üzerinde **`LAYER_TYPE_HARDWARE` zorlanmıyor** (`View.LAYER_TYPE_NONE` korunuyor).
- [ ] `WebViewClient.onRenderProcessGone` override edilmiş ve **her zaman `true` dönüyor**; `key(webViewEpoch)` ile otomatik WebView yenilemesi aktif.
- [ ] `pause()` yalnızca JS duraklatması yapıyor; `webView.onPause()` yalnızca `onHostPaused()` içinde çağrılıyor; dönüşte `onHostResumed()` çalışıyor.
- [ ] `AndroidView.onRelease` bloğu çift `destroy()` yapmıyor; tek sahipli `safelyDestroyWebView` kullanılıyor.
- [ ] Tam ekran geçişinde `WebView` yeniden yüklenmiyor (`movableContentOf` + `MainActivity` `android:configChanges`).
- [ ] **Flicks Hız Kilidi (`T-35`):** `persistentWebView(webViewEpoch)` `Layer 0`'da `key(uiState.streamRevision)` ve `VerticalPager`/`HorizontalPager` **dışında** tek kez monte ediliyor; pager'lar `currentPage` üzerinden teslim ediyor; `LOADING_SPINNER_DEBOUNCE_MS = 450L` korunuyor; `NetworkQualityTier` → `DeckBudget` (`HIGH 5/3`, `BALANCED 4/2`, `DATA_SAVER 2/1`, kısıtlı/emülatör/çökme sonrası her zaman `SAFE 1/0`) bozulmuyor.

---

## 3. Kullanıcı Deneyimi (UX) ve Sıfır Hile Kontrolü (UI Değiştiyse ZORUNLU)

- [ ] **Sıfır Ham YouTube Dakikası:** Hem oynatıcı zamanlayıcısında hem alt transkript listesinde hem sahne kartında **asla** YouTube'un orijinal dakikası (`23:56`, `17s–26s`) görünmüyor; yalnızca `0:00 → kesit süresi` göreceli zaman kullanılıyor.
- [ ] **Sıfır Boş / Dekoratif Buton:** Ekranda görünen her tuş, menü satırı ve anahtar gerçek ViewModel/Player aksiyonuna bağlı.
- [ ] **Önceki / Sonraki Replik:** `±15 sn` yerine cümleler arası zeki atlama çalışıyor (`>1.2 sn` içerideyse mevcut cümleyi baştan alır, değilse önceki cümleye gider).
- [ ] **Dokunma Hedefleri & Erişilebilirlik:** Tüm etkileşimli butonlar en az `48.dp` dokunma alanına, anlamlı `contentDescription` metnine ve benzersiz `testTag` etiketine sahip.
- [ ] **Türkçe Metinler:** Tüm kullanıcıya görünen metinler `res/values/strings.xml` içinde, doğal ve tutarlı Türkçe.
- [ ] **İstisnasız %100 EN + TR Altyazı (`T-23`):** Katalogdaki tüm sahneler `VERIFIED_OPEN_LICENSE` + `cueCount >= 1` + boş olmayan `textEn` ve `textTr` taşır (`0` altyazısız sahne); asset kataloğu değiştiğinde DB dosya adı sürümü yükseltilip eski salt-okunur sürüm temizlenir.
- [ ] **Altyazı Kartı Repliğe Zıplama & Yer İmi Yokluğu (`T-25`):** Tüm 3 oynatıcı ekranındaki alt transkript kartlarında sağ yer imi (`Bookmark`) ikonu yok; karttaki `InteractiveEnglishSubtitleText` `onWordTap = null` ile tek dokunuşu yutmuyor ve karta dokunulunca oynatım anında `cue.startMs`'ye atlayıp oynuyor.
- [ ] **Çentik & Sistem Çubuğu Güvenliği:** Yatay tam ekranda `windowInsetsPadding(displayCutout.only(Horizontal))` + `statusBarsPadding()` / `navigationBarsPadding()` ve alt sayfalarda `navigationBarsPadding()` uygulanmış.

---

## 4. Otomatik Derleme ve Test Kapıları (Teslimden Önce ZORUNLU)

Kod değişikliği yapılan her görevde şu komutlar çalıştırılır ve gerçek çıktıları doğrulanır:

1. **Birim + Robolectric Testleri & Release Kotlin Derlemesi (0 Hata, 0 Uyarı):**
   ```bash
   ./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain
   ```
2. **Applet Derleme Doğrulaması:**
   - `compile_applet` → `Build succeeded`
3. **Büyük mimari / ProGuard / WebView / Room değişikliğinde ek Release R8 & ART kontrolü:**
   ```bash
   ./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain
   ```
4. **Sıfır Uyarı Kontrolü:** Derleme çıktısında tek bir `w:` Kotlin derleyici uyarısı bile bırakılmaz.

---

## 5. Fiziksel Cihazda Doğrulanması Gereken Maddeler (Konteyner Sınırı — Dürüst Bildirim)

Bu ortamda fiziksel Android cihaz / ADB / canlı ekran görüntüsü olmadığı için aşağıdaki maddeler yalnızca kullanıcının telefonunda veya Streaming Emulator'de doğrulanabilir ve kullanıcıya açıkça dürüstçe bildirilir:
- Gerçek mobil/Wi-Fi ağında YouTube oynatım başlangıcı, otomatik oynatma ve sahneler arası kesintisiz geçiş.
- Yatay tam ekrana dönme / geri çıkma sırasında ses-görüntü akıcılığı ve sistem çubuklarının gizlenmesi.
- HD kalite seçimi sonrası YouTube ABR'nin gerçek ağ hızına göre verdiği aktif çözünürlük.
- Altyazı okunabilirliği, çift dokunma replik atlama hissi ve kelime dokunuşu → sözlük açılışı.
- Ekran kilidi modunda yanlışlıkla dokunmaların engellenmesi.

---

## 6. Görev Sonu İkinci Beyin Tutarlılık Kontrolü (Final Kapısı)

Teslim yanıtını yazmadan hemen önce:
- [ ] `ISTEMEDIKLERIM.md` ve `docs/brain/` dosyaları arasında **çelişen veya bayatlamış eski ifade** kalmadı (ör. kaldırılmış bir ayar başka bir dosyada hâlâ aktifmiş gibi yazmıyor; test sayıları tutarlı).
- [ ] Yeni bir "istemiyorum / bir daha görmeyeyim" kuralı çıktıysa → `ISTEMEDIKLERIM.md` eklendi.
- [ ] Yeni talimat → `USER_INSTRUCTIONS_ARCHIVE.md` eklendi.
- [ ] Yeni tercih/mantık → `USER_PREFERENCES_AND_MINDSET.md` eklendi.
- [ ] Yeni hata/kırılganlık → `MISTAKES_AND_GUARDRAILS.md` eklendi.
- [ ] Kilometre taşı değiştiyse → `GOALS_AND_ROADMAP.md` güncellendi.
- [ ] İş + gerekçe + gerçek test çıktısı → `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md` güncellendi.
