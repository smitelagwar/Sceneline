# SceneLine — Görsel ve Ekran Denetim Raporu (A0 & A1)

**Tarih:** 2026-12-10

## 1. Gerçekleştirilen Görsel Denetimler
1. **Marka İkonu (`brand/store-icon-512.png` & `mipmap-xxxhdpi/ic_launcher_round.png`):**
   - *İlk tur inceleme:* `view_file` ile piksel düzeyinde incelendi; arka plandaki yatay çizginin renk sırası nedeniyle belirgin mavi şeride dönüştüğü saptandı.
   - *İyileştirme:* Çizgi kaldırıldı, koyu sahne kömürü gradyanı (`#0E1116` → `#182430`) uygulandı, non-adaptive ikon kütlesi dengelendi ve yeniden incelenerek doğrulandı.
2. **Gerçek Video Kareleri (`assets/seed/thumbs/*.jpg`):**
   - `sf_scene_01_snail.jpg`, `sf_scene_02_forest_project.jpg` ve `sf_scene_03_wagtail.jpg` dosyaları `view_file` ile incelendi; üçü de net, yüksek kaliteli Blender Studio *Sprite Fright* (CC BY 4.0) sahne kareleridir.

## 2. Kod & Ergonomi Denetimi (A0/A1)
- **48dp Dokunma Hedefleri:** Oynatıcıdaki tüm kontrol butonları (`Replay`, `Prev`, `Play/Pause 56dp`, `Next`, `Loop`, `Bookmark`, `Back`, `Info`) en az 48dp olarak tanımlandı.
- **Adaptif Düzen:** `SceneNavigation` `600dp+` ekranlarda `NavigationRail`, altında `NavigationBar` kullanır; `PlayerScreen` `640dp+` yatay/tablet ekranlarda iki kolonlu split-pane düzenine geçer.
- **Edge-to-Edge & Insets:** `enableEdgeToEdge()`, `WindowInsets.safeDrawing`, `WindowInsets.navigationBars`, `statusBarsPadding()`, `navigationBarsPadding()` uygulandı.
- **Dürüst Metrikler:** `ProgressScreen` ölçülmemiş beceriler (`Dikte`, `Üretim ve Konuşma`) için `0%` yerine açıkça `Ölçülmedi` gösterir.

## 3. Ortam Kısıtı (Dürüst Bildirim)
- Bu bulut derleme ortamında **Android Emulator / ADB erişimi bulunmamaktadır**. Dolayısıyla canlı emülatör ekran görüntüsü, gerçek cihaz Macrobenchmark (cold start, jank, PSS) ve fiziksel TalkBack/ekran döndürme testi bu ajan ortamında çalıştırılamamıştır.
- Kullanıcı AI Studio'daki **Streaming Android Emulator** üzerinden canlı görsel doğrulamayı yapabilir; masaüstü/fiziksel cihaz test adımları `docs/STATUS.md` içinde belgelenmiştir.
