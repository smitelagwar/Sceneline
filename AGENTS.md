# AGENTS.md — SceneLine (English Scene Studio) Kalıcı Ajan Sözleşmesi

Bu dosya, projeyi devralacak herhangi bir yapay zekâ ajanı (Google AI Studio, Codex, Antigravity veya masaüstü ajanı) için bağlayıcı çalışma sözleşmesidir.

## 0. ZORUNLU İKİNCİ BEYİN PROTOKOLÜ (`MASTER.md` + `ISTEMEDIKLERIM.md`)
- **HER KULLANICI KOMUTUNDAN ÖNCE (tek satır kod yazmadan önce):** `MASTER.md`, **`ISTEMEDIKLERIM.md`** ve `docs/brain/` altındaki 6 çekirdek dosyayı (`USER_PREFERENCES_AND_MINDSET.md`, `USER_INSTRUCTIONS_ARCHIVE.md`, `MISTAKES_AND_GUARDRAILS.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `VERIFICATION_AND_CHECKLIST.md`) oku. `ISTEMEDIKLERIM.md` içindeki hiçbir madde ihlal edilemez.
- **HER GÖREV SONUNDA:** Yeni "istemediklerim" maddeleri (`ISTEMEDIKLERIM.md`), kullanıcı talimatları, tercihler, mantık/hedef güncellemeleri, önlenen hatalar, kontrol kapıları ve yapılan işlerin gerekçeleri+doğrulama kanıtları ilgili dosyalara tutarlı biçimde işlenir. Aynı hatalar ve istenmeyenler asla tekrarlanmaz.

## 1. Proje Özeti ve Bağlayıcı Belgeler
- **Proje:** SceneLine (çalışma adı: English Scene Studio) — Native Android (Kotlin + Jetpack Compose + Material 3 + AndroidX Media3 + Room + DataStore) sahne odaklı İngilizce öğrenme laboratuvarı.
- **Ana Yol Haritası:** `docs/plan/00_BASLA.md` – `docs/plan/09_TASARIM_MARKA_LOGO_MOTION.md`. İçerikleri gerekçesiz değiştirilmez veya silinmez.
- **Bağlayıcı Tasarım Standardı:** `docs/plan/09_TASARIM_MARKA_LOGO_MOTION.md` ve `docs/design/` klasörü.
- **Öncelik Sırası:** Kullanıcı talebi > güvenlik, telif ve platform hak kuralları > kabul kriterleri > güncel testler ve ölçümler.

## 2. Temel Mimari Kurallar
- `namespace = "com.example"` korunur; `applicationId = "com.aistudio.sceneline.kxmrqv"` değiştirilmez.
- `signingConfigs` (`release`, `debugConfig`) ve `debug.keystore` dosyaları değiştirilmez.
- Temel öğrenme özellikleri **çevrimdışı, kotasız, girişsiz ve zorunlu bulut/Gemini API olmadan** çalışır.
- İki medya motoru kesin olarak ayrılır:
  - `LICENSED_MEDIA` (`Media3ScenePlayer`): Yalnız lisansı doğrulanmış açık/izinli dosyalar, çevrimdışı oynatma, hassas A–B döngüsü.
  - `ONLINE_YOUTUBE`: Yalnız resmî IFrame Player API; medya indirme veya ses ayırma yasaktır; oynatıcı arayüzü ve kontrol tercihleri `MASTER.md` ve `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md` (`T-04`, `T-06`) kurallarına göre çalışır.
- `3–10` saniye klip uzunluğu telif muafiyeti değildir. Lisans kanıtı olmadan katalog yayını yapılmaz.
- Room şemaları versiyonlanır (`app/schemas/`), `fallbackToDestructiveMigration` yasaktır.
- `smitelagwar/english` (salt okunur) ve `smitelagwar/ikinci-beyin` (özel) depolarında değişiklik yapılmaz.
- **Birinci Taraf İzin Kaydı (`2026-12-10`):** Kullanıcı, `https://github.com/smitelagwar/english` deposunun hak sahibi olduğunu beyan etmiş ve kendine ait kaynak kodları, kelime verileri, örnek cümleler, Türkçe anlamlar ve öğrenme algoritmalarının SceneLine'a uyarlanmasına / Kotlin'e aktarılmasına (salt okunur kaynak olarak) açık izin vermiştir. Bu izin üçüncü taraflara ait hakları kapsamaz; üçüncü taraf içerik/bağımlılık lisansları ayrıca denetlenir.

## 3. Aşama Disiplini
- Aşamalar (`docs/plan/07_ASAMALAR_VE_TESTLER.md`): `A0` → `A1` → `A2` → `A3` → `A4` → `A5` → `A6` → `A7`.
- Çalışmayan buton, sahte zaman kodu, sahte telaffuz/akıcılık puanı veya ölçülmemiş beceriye `0%` atanması yasaktır.
- Her aşama sonunda `docs/STATUS.md`, `docs/DECISIONS.md` ve `DEGISIKLIK_KAYDI.md` gerçek derleme ve test çıktılarıyla güncellenir.

## 4. Kalıcı "Devam" Otonom Geliştirme Protokolü
Kullanıcı yalnızca **`"Devam"`** yazdığında (yeni bir aşama numarası veya ayrıntılı prompt vermeden):
1. Önce `MASTER.md`, **`ISTEMEDIKLERIM.md`**, `docs/brain/` altındaki 6 çekirdek dosya, `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md` ve `DEGISIKLIK_KAYDI.md` dosyalarını oku.
2. Hangi aşamada veya hedefte kalındığını kendin belirle.
3. Mevcut aşamanın tamamlanmamış zorunlu eksiği varsa önce onu kapat; zorunlu kabul kriterleri karşılanmışsa **ek onay sorusu sormadan otomatik olarak sıradaki aşamaya geç**.
4. Sıradaki aşamanın tüm gereksinimlerini `MASTER.md`, `ISTEMEDIKLERIM.md`, `docs/brain/*.md` ve `docs/plan/00_BASLA.md` – `09_TASARIM_MARKA_LOGO_MOTION.md` belgelerinden kendin çıkar; araştırma, teknik karar, geliştirme, test ve doğrulamayı bağımsız gerçekleştir.
5. Her aşama bitiminde İkinci Beyin dosyalarını (`ISTEMEDIKLERIM.md`, `docs/brain/*.md`) ve proje hafızasını (`docs/STATUS.md`, `docs/DECISIONS.md`, `DEGISIKLIK_KAYDI.md`) gerçek çıktılarla güncelle; tamamlanan işi ve sıradaki adımı bildir. **"Sıradaki aşamaya geçmemi onaylıyor musunuz?"** gibi gereksiz onay soruları sorma.
6. **Sınırlar Korunur:** Kullanıcı onayı olmadan ücretli servis/bulut/API ekleme, harici sistemde yayınlama veya mevcut GitHub repolarını değiştirme yasağı `"Devam"` protokolünde de aynen geçerlidir.

