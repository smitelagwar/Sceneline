package com.example.domain.youtube

/**
 * Structured error model for the official YouTube IFrame Player API and connectivity states.
 * Never attempts to bypass blocked embeds (101/150) or client identity checks (153).
 */
enum class YouTubeErrorKind {
    OFFLINE,
    CONNECTION_LOST,
    INVALID_PARAMETER,          // IFrame API code 2
    HTML5_PLAYER_ERROR,         // IFrame API code 5
    VIDEO_NOT_FOUND_OR_PRIVATE, // IFrame API code 100
    EMBED_DISABLED_BY_OWNER,    // IFrame API code 101 / 150
    PLAYER_CONFIGURATION_ERROR, // IFrame API code 153 (Referer / Client identity)
    WEBVIEW_UNAVAILABLE,
    UNKNOWN,
}

data class YouTubePlayerError(
    val kind: YouTubeErrorKind,
    val code: Int? = null,
    val titleTr: String,
    val messageTr: String,
    val canRetryInApp: Boolean,
    val offerExternalWatchLink: Boolean,
)

object YouTubeErrorMapper {

    fun offlineError(): YouTubePlayerError = YouTubePlayerError(
        kind = YouTubeErrorKind.OFFLINE,
        code = null,
        titleTr = "İnternet bağlantısı gerekiyor",
        messageTr = "YouTube referans videoları yalnızca çevrimiçi izlenebilir ve cihaza indirilemez. Çevrimdışı lisanslı sahneler ve 9.452 kayıtlık sözlük internetsiz çalışmayı sürdürür.",
        canRetryInApp = true,
        offerExternalWatchLink = false,
    )

    fun connectionLostError(): YouTubePlayerError = YouTubePlayerError(
        kind = YouTubeErrorKind.CONNECTION_LOST,
        code = null,
        titleTr = "Bağlantı kesildi",
        messageTr = "İnternet bağlantısı koptuğu için YouTube oynatımı duraklatıldı. Bağlantı geri geldiğinde yeniden deneyebilir veya çevrimdışı sahnelere dönebilirsiniz.",
        canRetryInApp = true,
        offerExternalWatchLink = true,
    )

    fun webViewUnavailableError(): YouTubePlayerError = YouTubePlayerError(
        kind = YouTubeErrorKind.WEBVIEW_UNAVAILABLE,
        code = null,
        titleTr = "Sistem WebView kullanılamıyor",
        messageTr = "Bu cihazda Android System WebView başlatılamadı. Videoyu doğrudan YouTube uygulamasında veya tarayıcıda açabilirsiniz.",
        canRetryInApp = false,
        offerExternalWatchLink = true,
    )

    fun webViewLoadError(detail: String? = null, code: Int? = null): YouTubePlayerError = YouTubePlayerError(
        kind = YouTubeErrorKind.CONNECTION_LOST,
        code = code,
        titleTr = if (code != null) {
            "YouTube oynatıcısına erişilemedi (Kod $code)"
        } else {
            "YouTube oynatıcısına erişilemedi"
        },
        messageTr = buildString {
            append("YouTube IFrame oynatıcı yüklenemedi. ")
            if (!detail.isNullOrBlank()) {
                append("Ayrıntı: ")
                append(detail.trim().take(120))
                append(". ")
            }
            append("Yeniden deneyebilir, videoyu YouTube'da açabilir veya 12 çevrimdışı sahneye geçebilirsiniz.")
        },
        canRetryInApp = true,
        offerExternalWatchLink = true,
    )

    fun fromIFrameErrorCode(code: Int): YouTubePlayerError = when (code) {
        2 -> YouTubePlayerError(
            kind = YouTubeErrorKind.INVALID_PARAMETER,
            code = 2,
            titleTr = "Geçersiz video kimliği (Hata 2)",
            messageTr = "YouTube oynatıcı geçersiz bir video parametresi bildirdi. Bağlantıyı doğrudan YouTube'da kontrol edebilirsiniz.",
            canRetryInApp = false,
            offerExternalWatchLink = true,
        )
        5 -> YouTubePlayerError(
            kind = YouTubeErrorKind.HTML5_PLAYER_ERROR,
            code = 5,
            titleTr = "HTML5 oynatıcı hatası (Hata 5)",
            messageTr = "Resmî HTML5 oynatıcı bu videoyu WebView içinde yürütemedi. Yeniden deneyebilir veya videoyu YouTube'da açabilirsiniz.",
            canRetryInApp = true,
            offerExternalWatchLink = true,
        )
        100 -> YouTubePlayerError(
            kind = YouTubeErrorKind.VIDEO_NOT_FOUND_OR_PRIVATE,
            code = 100,
            titleTr = "Video bulunamadı veya gizli (Hata 100)",
            messageTr = "Bu video kaldırılmış ya da gizli duruma alınmış olabilir.",
            canRetryInApp = false,
            offerExternalWatchLink = true,
        )
        101, 150 -> YouTubePlayerError(
            kind = YouTubeErrorKind.EMBED_DISABLED_BY_OWNER,
            code = code,
            titleTr = "Gömülü oynatma kısıtlı (Hata $code)",
            messageTr = "Hak sahibi veya bölge/yaş politikası bu videonun uygulama içinde gömülü oynatılmasına izin vermiyor. Videoyu resmî YouTube bağlantısından izleyebilirsiniz.",
            canRetryInApp = false,
            offerExternalWatchLink = true,
        )
        153 -> YouTubePlayerError(
            kind = YouTubeErrorKind.PLAYER_CONFIGURATION_ERROR,
            code = 153,
            titleTr = "Oynatıcı kimlik yapılandırma hatası (Hata 153)",
            messageTr = "YouTube gömülü oynatıcı istemci kimliği/Referer doğrulaması başarısız oldu. Yeniden deneyebilir veya videoyu doğrudan YouTube'da açabilirsiniz.",
            canRetryInApp = true,
            offerExternalWatchLink = true,
        )
        else -> YouTubePlayerError(
            kind = YouTubeErrorKind.UNKNOWN,
            code = code,
            titleTr = "YouTube oynatma hatası (Hata $code)",
            messageTr = "Video şu anda gömülü oynatıcıda başlatılamadı. Yeniden deneyebilir veya YouTube'da açabilirsiniz.",
            canRetryInApp = true,
            offerExternalWatchLink = true,
        )
    }
}
