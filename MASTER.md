# MASTER.md — SceneLine İkinci Beyin İşletim Sistemi ve Zorunlu Protokol

> **DEĞİŞMEZ BAĞLAYICI KURAL:** Bu depo üzerinde çalışacak **her yapay zekâ ajanı** (Google AI Studio, Codex, Antigravity veya herhangi bir masaüstü ajanı), kullanıcıdan gelen **HER komutta tek satır kod yazmadan ÖNCE** bu dosyayı, **`ISTEMEDIKLERIM.md`** dosyasını ve aşağıdaki 6 beyin dosyasını okumak; **HER görevi bitirmeden ÖNCE** ise bu dosyaları yeni tercihler, istenmeyenler, talimatlar, kararlar, yapılan işler, gerekçeler ve hata dersleriyle güncellemek **ZORUNDADIR**.
>
> Bu sistemin amacı: **Kullanıcının mantığını, zevkini, kırmızı çizgilerini, kalite standardını ve geçmiş kararlarını asla unutmamak; istenmeyen hiçbir şeyi veya yaşanmış hiçbir hatayı ikinci kez tekrarlamamak.**

---

## 1. İkinci Beyin Dosya Haritası (Hangi Bilgi Nereye Gider?)

Her bilginin tek ve net bir adresi vardır (dağınıklık ve çelişki yasaktır):

| Sıra | Dosya | İçerik & Sorumluluk | Ne Zaman Güncellenir? |
|---|---|---|---|
| **0** | **`MASTER.md`** *(bu dosya)* | Giriş kapısı, zorunlu okuma/yazma protokolü, altın kurallar ve çelişki çözüm sırası | Çekirdek çalışma protokolü veya altın kurallar değiştiğinde |
| **0b** | **`ISTEMEDIKLERIM.md`** *(ZORUNLU VETO LİSTESİ)* | Kullanıcının **kesinlikle bir daha görmek istemediği** tüm arayüz, oynatıcı, içerik, teknik ve iletişim yasakları | Kullanıcı yeni bir "bunu istemiyorum / bir daha görmeyeyim" kuralı verdiğinde |
| **1** | **`docs/brain/USER_PREFERENCES_AND_MINDSET.md`** | Kullanıcının ürün vizyonu, tasarım zevki, öğrenme mantığı, kalite anlayışı ve iletişim tarzı | Kullanıcı yeni bir tercih, zevk veya kalite beklentisi belirttiğinde |
| **2** | **`docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`** | Kullanıcının geçmişten bugüne verdiği tüm önemli talimatların kronolojik arşivi (`T-01`, `T-02`...) | Kullanıcı yeni bir yönlendirme, kural veya özellik talimatı verdiğinde |
| **3** | **`docs/brain/MISTAKES_AND_GUARDRAILS.md`** | Gerçekten yaşanmış hatalar, kök nedenleri ve bir daha ASLA tekrarlanmaması gereken teknik yasaklar | Herhangi bir hata/çökme/regresyon yakalandığında veya yeni koruma kuralı eklendiğinde |
| **4** | **`docs/brain/GOALS_AND_ROADMAP.md`** | Tamamlanan kilometre taşları, aktif görev ve kullanıcının sıradaki hedefleri | Bir kilometre taşı bittiğinde veya yeni hedef/aşama eklendiğinde |
| **5** | **`docs/brain/WORK_LOG_AND_RATIONALE.md`** | Yapılan işlerin **"Ne istendi → Neden istendi → Ne yapıldı → Nasıl doğrulandı"** günlüğü | **HER görev sonunda (zorunlu)** |
| **6** | **`docs/brain/VERIFICATION_AND_CHECKLIST.md`** | Kod öncesi, WebView, UX, derleme/test, gerçek cihaz ve tutarlılık kontrol kapıları | Yeni bir kontrol kapısı veya test kuralı doğduğunda |
| **Ref** | `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md`, `DEGISIKLIK_KAYDI.md` | Teknik proje sözleşmesi, güncel test/derleme durumu ve mimari karar kayıtları | Her kod/mimari görev sonunda `WORK_LOG` ile senkron güncellenir |

---

## 2. Her Komuttan Önce Zorunlu Okuma Protokolü (READ BEFORE ACTING)

Kullanıcıdan gelen **her yeni mesajda** (küçük düzeltme, büyük özellik, hata çözümü veya `"Devam"` fark etmeksizin) kod yazmaya başlamadan önce:

1. `MASTER.md` dosyasını oku.
2. **`ISTEMEDIKLERIM.md` dosyasını oku** (kullanıcının kesin veto listesi — hiçbir madde ihlal edilemez).
3. `docs/brain/` altındaki 6 dosyayı (`USER_PREFERENCES_AND_MINDSET.md`, `USER_INSTRUCTIONS_ARCHIVE.md`, `MISTAKES_AND_GUARDRAILS.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `VERIFICATION_AND_CHECKLIST.md`) oku.
4. Kendi içinde şu 5 soruyu netleştir:
   - *Kullanıcı bunu gerçekte NEDEN istiyor ve beklentisinin kalite çıtası ne?*
   - *Yapacağım şey `ISTEMEDIKLERIM.md` içindeki herhangi bir kırmızı çizgiyi tetikliyor mu?*
   - *Bu görev, geçmişte yaşanmış hangi hataya (`MISTAKES_AND_GUARDRAILS.md`) dokunma riski taşıyor?*
   - *Çalışan hangi sistemi kesinlikle bozmamam gerekiyor?*
   - *Görevi bitirdiğimde hangi somut test/derleme kapılarını geçmeliyim?*

### Çelişki Çözüm Önceliği
Eski bir plan belgesi (`docs/plan/*.md`) ile kullanıcının daha sonra verdiği açık bir talimat çakışırsa öncelik sırası şudur:
1. **Güvenlik, sistem bütünlüğü ve platform politikaları**
2. **Kullanıcının kesin veto listesi (`ISTEMEDIKLERIM.md`) ve en güncel açık talimatı (`docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`)**
3. **Çalışan sistemlerin korunması ve regresyon yasakları** (`docs/brain/MISTAKES_AND_GUARDRAILS.md`)
4. **Kabul kriterleri ve plan belgeleri** (`docs/plan/*.md`)

---

## 3. Değişmez Altın Kurallar (Hızlı Özet)

1. **Çalışan Sistemi Bozma:** Gerçek telefonda doğrulanan bellek içi HTTPS `shouldInterceptRequest` oynatıcı hattı (`https://com.aistudio.sceneline.kxmrqv/player.html?v=...`), bölgesel Google izin listesi (`google.com.tr` vb.), `View.LAYER_TYPE_NONE` ve `onRenderProcessGone` otomatik kurtarma hattı gerekçesiz değiştirilmez; dokunulursa doğrudan `WebViewClient` testiyle kanıtlanır.
2. **Yavaş ve Derin Düşün — Sıfır Hile, Sıfır Boş Buton:** Hızlı çıktı uğruna yarım yamalak iş yapılmaz. Asla sahte veri, sahte YouTube ID, sahte kalite/altyazı veya çalışmayan ("dead-end") buton eklenmez. Platform/API/ortam sınırları (ör. YouTube ABR, konteynerde fiziksel telefon/ADB olmaması) kullanıcıya dürüstçe söylenir.
3. **Netflix / Prime Video / Vidstack Kalitesinde Sinema Oynatıcısı:**
   - YouTube'un kendi alt çubuğu, tam ekran tuşu ve kendi altyazıları kapalı (`controls=0`, `fs=0`, `cc_load_policy=0`, `unloadModule('captions')`); tüm kontrol yerel SceneLine HUD'unda.
   - Klasik `±15 sn` yerine **Önceki Replik / Sonraki Replik** (cümleler arası geçiş + sol/sağ çift dokunma).
   - Altyazı menüsü (EN+TR / EN / Kapalı + boyut + arka plan), Ayarlar menüsü (`⋮` → HD Kalite, Hız, Ses/Sessiz, Döngü, Oto-Geçiş, Ekran Kilidi) ve kesintisiz yatay tam ekran (WebView yeniden yüklenmeden) eksiksiz çalışır.
   - **Göreceli Kesit Zamanı Zorunludur:** Bir kesit YouTube'da `23:56` dakikasında olsa bile kullanıcıya **asla `23:56` veya `17s–26s` gösterilmez**; hem oynatıcı hem alt transkript **`0:00 → kesit süresi`** olarak sayar.
4. **Kapsamlı Çok Türlü İçerik Havuzu:** A1'den C1'e gerçek filmler, diziler, animasyonlar, oyunlar, belgeseller, gerçek YouTuber'lar ve Shorts'lardan yalnızca canlı `oEmbed HTTP 200` doğrulamalı, canlı yayınlardan arındırılmış gerçek videolar kullanılır (`docs/content/youtube_video_pool.v1.json`).
5. **Teknik Kimlik ve Şema Korunur:** `namespace = "com.example"`, `applicationId = "com.aistudio.sceneline.kxmrqv"`, `signingConfigs`, `debug.keystore`, `metadata.json` içindeki `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` ve Room şema versiyonlaması (`fallbackToDestructiveMigration` yasak) değiştirilmez.

---

## 4. Her Görev Sonunda Zorunlu Güncelleme ve Tutarlılık Protokolü (UPDATE AFTER ACTING)

Her görev tamamlandığında **final yanıtını yazmadan ÖNCE** aşağıdaki matris eksiksiz uygulanır:

- [ ] **Yeni bir "istemiyorum / bir daha görmeyeyim" kuralı** ortaya çıktıysa → **`ISTEMEDIKLERIM.md`** güncellendi.
- [ ] **Verilen yeni talimat** varsa → `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md` içine yeni `T-XX` maddesi eklendi.
- [ ] **Yeni kullanıcı tercihi / kalite kuralı / mantık** ortaya çıktıysa → `docs/brain/USER_PREFERENCES_AND_MINDSET.md` güncellendi.
- [ ] **Yeni bir hata yakalandıysa veya yeni bir kırılganlık önlendiyse** → `docs/brain/MISTAKES_AND_GUARDRAILS.md` dosyasına kök neden + kalıcı yasak + test kuralı eklendi.
- [ ] **Yeni bir doğrulama kapısı** eklendiyse → `docs/brain/VERIFICATION_AND_CHECKLIST.md` güncellendi.
- [ ] **Hedef/kilometre taşı durumu değiştiyse** → `docs/brain/GOALS_AND_ROADMAP.md` güncellendi.
- [ ] **Yapılan iş + NEDEN istendiği + gerçek doğrulama çıktısı** → `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md` ve `DEGISIKLIK_KAYDI.md` güncellendi.
- [ ] **Tutarlılık Denetimi:** Değişen bir kural veya sayı (ör. kaldırılmış bir ayar, artan test sayısı) diğer beyin dosyalarında eski/çelişkili hâliyle bırakılmadı.
- [ ] **Doğrulama:** Kod değiştiyse `docs/brain/VERIFICATION_AND_CHECKLIST.md` §4 kapıları (**0 hata, 0 Kotlin uyarısı**) geçirildi.
