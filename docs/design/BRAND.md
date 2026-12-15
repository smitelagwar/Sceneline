# SceneLine — Marka Kimliği ve Logo Geliştirme Raporu

**Tarih:** 2026-12-10  
**Durum:** A0 Marka Temeli Tamamlandı (Ticari yayın öncesi hukukî marka tescil kontrolü gereklidir).

## 1. İsimlendirme Kararı
- **Geçici Çalışma Adı:** English Scene Studio
- **Önerilen Ürün Adı:** **SceneLine**
- **Gerekçe:** Film sahnesi (*scene*) ile zaman kodlu konuşma satırını (*line* / altyazı repliği) tek, akılda kalıcı ve 9 karakterlik bir kelimede birleştirir. Android ana ekranında kesilmez, Google Play ≤30 karakter ve promosyon yasağı politikalarına tam uyumludur.

## 2. Üç Özgün Vektör Logo Konsepti (`docs/design/concepts/`)

| Kriter (Ağırlık) | Konsept A: Aperture Pulse (`concept_a_aperture_pulse.svg`) | Konsept B: Dual Cue Join (`concept_b_dual_cue_join.svg`) | Konsept C: Echo Iris (`concept_c_echo_iris.svg`) |
|---|---|---|---|
| Özgünlük (%25) | 8/10 — Sinema kadrajı + ses ritmi | **9.5/10** — İki 45° kesimli replik çubuğu + odak kıvılcımı, klişesiz | 8/10 — Kesik odak halkaları |
| Küçük Boyut Okunabilirliği (%25) | 7.5/10 — 3 ince çubuk 24px'te daralır | **9.5/10** — Kalın 16dp bloklar, 24px'te bile keskin siluet | 7/10 — İki halka 24px'te birleşmeye meyilli |
| Ürünle Anlam İlişkisi (%20) | 8/10 — Sinema ve ses | **9.5/10** — Çift dilli altyazı (EN↔TR) + film kesiği + aktif odak | 7.5/10 — Soyut tekrar |
| Geometrik Tutarlılık (%15) | 8.5/10 — Simetrik | **9.5/10** — 4dp ızgara, 45° paralel optik yarık | 8.5/10 — Dairesel |
| Adaptive Icon / Motion Uygunluğu (%15) | 8/10 | **9.5/10** — 3 bağımsız parça doğal birleşme koreografisine ideal | 8/10 |
| **Ağırlıklı Tasarım Değerlendirmesi** | **7.95** | **9.50 (SEÇİLEN)** | **7.70** |

> *Not:* Bu puanlama `09` belgesindeki tasarım karşılaştırma rubriğidir; pazar veya kullanıcı araştırması ölçümü değildir.

## 3. İki İyileştirme Turu
1. **Tur 1 (Güvenli Alan Matematiği):** İlk taslakta `x ∈ [26, 82], y ∈ [31, 77]` köşe yarıçapı `36.2dp` çıkıp 66×66dp dairesel maske sınırını (`33dp`) aşıyordu. İşaret `x ∈ [30, 78], y ∈ [34, 74]` alanına yeniden oranlandı (`r_max = 31.24dp < 33dp`).
2. **Tur 2 (Görsel Denetim Düzeltmesi):** İlk `512×512` PNG çıktısı `view_file` ile görsel olarak incelendiğinde arka plandaki yatay çizginin ImageMagick renk sırası farkı nedeniyle belirgin mavi çizgiye dönüştüğü saptandı. Arka plan saf sinema kömürü gradyanına (`#0E1116` → `#182430`) sadeleştirildi ve marka kütlesi yeniden doğrulandı.

## 4. Üretilen Varlıklar
- Master SVG'ler: `brand/logo-mark.svg`, `brand/logo-monochrome.svg`, `brand/wordmark.svg`, `brand/morph-spec.md`, `brand/store-icon-512.png`
- Konseptler ve küçük boyut önizlemeleri: `docs/design/concepts/*.svg`, `docs/design/concepts/previews/sceneline_{24,32,48,72,96}px.png`, `sceneline_96px_gray.png`
- Native Android Adaptive + Monochrome + Splash: `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`, `avd_splash_brand.xml`, `mipmap-anydpi-v26/ic_launcher*.xml`, `mipmap-{mdpi..xxxhdpi}/ic_launcher*.png` (şablon `.webp` dosyaları temizlendi).
