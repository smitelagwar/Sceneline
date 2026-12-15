# SceneLine — Signature Logo Morph Specification

**Referans İlkesi:** `recent.design/i/l9xqu78-animated-app-icon-morphing` (Vadim Carazan — geometrik parçaların ayrışıp odaklanarak yeniden birleşmesi ilkesi; dört kanca biçimi ve mavi kare kopyalanmamıştır).

## Geometri ve Parça Rolleri (108×108 viewport)

| Parça | Renk (Dark / Light) | Rol | Başlangıç Durumu (t = 0 ms) | Final Durumu (t = 420 ms) |
|---|---|---|---|---|
| `cue_upper` | `#38C6B8` / `#0E7C74` | Aktif İngilizce replik | `translateX = -10`, `translateY = -5`, `alpha = 0.25` | `translateX = 0`, `translateY = 0`, `alpha = 1.0` |
| `cue_lower` | `#F4EFE6` / `#141920` | Bağlam / Türkçe karşılık | `translateX = +10`, `translateY = +5`, `alpha = 0.25` | `translateX = 0`, `translateY = 0`, `alpha = 1.0` |
| `cue_spark` | `#F0B44C` / `#B87314` | Aktif odak / sahne kesiti | `translateX = +6`, `translateY = -6`, `scale = 0.35`, `alpha = 0.0` | `translateX = 0`, `translateY = 0`, `scale = 1.0`, `alpha = 1.0` |

## Zamanlama Koreografisi (Toplam 420 ms)

1. **0–150 ms (Ayrık formlar → yaklaşım):** `cue_upper` ve `cue_lower` karşı yönlerden merkeze kayar (`FastOutSlowIn` / cubic-bezier `0.22, 1.0, 0.36, 1.0`).
2. **140–320 ms (Yaklaşım → hizalama ve kilitlenme):** İki 45° sahne kesiği paralel optik yarıkta hizalanır; `cue_spark` 45° kesik ekseninde belirerek köşeyi kilitler.
3. **320–420 ms (Yerleşme):** Yumuşak sönümleme; final form sabit, net ve okunabilir kalır.

## Android Uygulama Katmanları

1. **Sistem Splash (Android 12+):** `app/src/main/res/drawable/avd_splash_brand.xml` (`AnimatedVectorDrawable`), `Theme.SceneLine.Splash` üzerinden `androidx.core:core-splashscreen` ile yüklenir. Uygulamanın açılışını yapay olarak bekletmez; `onCreate` tamamlandığında sistem splash'ı hemen serbest bırakır.
2. **Uygulama İçi Marka Hareketi:** `SceneLineLogoMark` Composable'ı (`core/design/components/SceneLineLogoMark.kt`) `Animatable` + `Canvas` ile aynı 3 geometrik parçayı çizerek `reducedMotion` / sistem animasyon ölçeği `0` durumunda anında final formu gösterir.
3. **Launcher İkonu:** Standart Android launcher simgesi statiktir (`ic_launcher_foreground.xml` + `ic_launcher_background.xml` + `ic_launcher_monochrome.xml`); launcher ikonunun sürekli animasyonlu olacağı iddia edilmez.
