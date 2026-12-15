# SceneLine — Tasarım Sistemi ve Motion Kararları

## 1. Renk Sistemi (`SceneTheme.kt`)
- **Zemin ve Katmanlar:** Koyu temada sahne kömürü (`#0E1116` arka plan, `#151A22` yüzey, `#1E2530` yükseltilmiş yüzey); açık temada sıcak editoryal kağıt (`#F7F5F0` arka plan, `#FFFFFF` yüzey).
- **İmza Vurgu (Marka):** Signal Teal (`#38C6B8` koyu / `#0E7C74` açık).
- **Aktif Replik Vurgusu (Ayrıştırılmış):** Cinema Amber (`#F0B44C` koyu / `#B36D0D` açık) — marka rengiyle çakışmaz, aktif replik sınırını ve döngü durumunu anında ayırır.
- **Semantik Durumlar:** Başarı Emerald (`#34C77B` / `#147D4B`), Hata Coral (`#F06464` / `#C43434`), Ölçülmedi Slate (`#8390A0` / `#667282`).

## 2. Tipografi (`res/font/` — Yerel Paketli TTF, SIL OFL 1.1)
- **Display & Aktif İngilizce Replik:** `Plus Jakarta Sans` (`22sp` aktif EN replik, `20–28sp` başlıklar).
- **Gövde & Türkçe Çeviri:** `Inter` (`16sp` aktif TR çeviri, `14–16sp` gövde, tam Türkçe `İ ı Ş ş Ğ ğ Ç ç Ö ö Ü ü` desteği).
- **Zaman Kodları ve Hız:** `JetBrains Mono` (`fontFeatureSettings = "tnum"` ile oynatma sırasında yatay titreşimsiz tabular rakamlar).

## 3. Motion Sistemi (`SceneMotion.kt` & `MOTION.md`)
- `tapFeedbackMs = 95ms`, `cueHighlightMs = 120ms`, `screenTransitionMs = 220ms`, `sheetTransitionMs = 260ms`, `logoMorphTotalMs = 420ms`.
- `reducedMotion = true` ayarında tüm animasyonlar `snap()` ile anında son duruma geçer; işlev kaybı olmaz.
- **Anti-AI-Slop Denetimi:** Sürekli dönen arka plan efektleri, cam efekti, sahte grafik/XP rozetleri ve video üstüne binen kalabalık kontrol yığınları yasaklanmıştır.
