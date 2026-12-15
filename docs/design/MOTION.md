# SceneLine — Motion Engineering Specification

## 1. Hareket İlkeleri
- Her animasyon mekânsal süreklilik veya durum değişikliği bildirir; video zaman kodunu veya kullanıcı dokunuşunu bekletmez.
- Sistem animasyon ölçeği veya uygulama içi **Hareketi Azalt (`reducedMotion`)** ayarı etkinse `SceneMotionTokens` tüm animasyonları `snap()` / `0 ms` yapar.

## 2. Uygulanan Hareket Bileşenleri (A0 & A1)
| Bileşen | Dosya | Süre / Eğri | Amaç |
|---|---|---|---|
| Android 12+ Sistem Splash | `res/drawable/avd_splash_brand.xml` | 420 ms, `fast_out_slow_in` | Üst/alt replik çubuklarının kilitlenmesi ve odak kıvılcımının açılması (açılışı geciktirmez) |
| Uygulama İçi Logo Morph | `SceneLineLogoMark.kt` | 420 ms, `CubicBezierEasing(0.22, 1.0, 0.36, 1.0)` | Bugün ekranında tek seferlik imza girişi (`reducedMotion` ile anında sabit) |
| Replik Vurgusu & Aktif Kart | `PlayerScreen.kt` | 120 ms, `animateColorAsState` + `AnimatedContent` | Layout sıçraması olmadan aktif EN/TR replik geçişi |
| Ekran Geçişleri | `SceneNavigation.kt` | 220 ms, `fadeIn`/`fadeOut` | Sekmeler ve oynatıcı arasında sakin geçiş |
| "Aktif repliğe dön" Pill | `PlayerScreen.kt` | 120 ms, `AnimatedVisibility` | Kullanıcı manuel kaydırdığında görünür, dokununca aktif repliğe döner |

## 3. Teknik Karar
Lottie ve Rive projeye eklenmemiştir (`ADR-04`). Mevcut tüm hareketler sıfır ek bağımlılıkla native Compose + AVD üzerinde çalışır.
