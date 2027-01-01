package com.example.autoplay

/**
 * Quyết định khi nào vòng tự chơi được phép chạm vào màn hình.
 * Viết bằng Kotlin thuần (không phụ thuộc Android) để kiểm thử được.
 */
class BotSafetyGate(
    private val framesToLock: Int = 2,
    private val unknownRoundsBeforeBlindTap: Int = 3,
    private val maxBlindTaps: Int = 8,
) {
    enum class UnknownAction { WAIT, BLIND_TAP, STOP }

    var lockedPackage: String? = null
        private set

    private var candidate: String? = null
    private var candidateFrames = 0
    private var unknownRounds = 0
    private var blindTaps = 0

    fun reset() {
        lockedPackage = null
        candidate = null
        candidateFrames = 0
        onProgress()
    }

    /** Đã làm được một thao tác chắc chắn (vd: bấm đúng nút có chữ). */
    fun onProgress() {
        unknownRounds = 0
        blindTaps = 0
    }

    /** Khung hình nhận ra là màn hình game. Trả về true nếu được phép thao tác trên [pkg]. */
    fun onRecognizedFrame(pkg: String): Boolean {
        onProgress()
        lockedPackage?.let { return it == pkg }
        if (isBlockedPackage(pkg)) {
            candidate = null
            return false
        }
        candidateFrames = if (pkg == candidate) candidateFrames + 1 else 1
        candidate = pkg
        if (candidateFrames < framesToLock) return false
        lockedPackage = pkg
        return true
    }

    /** Android 7-10 không chụp màn hình được: khóa theo ứng dụng đang mở, trừ app hệ thống. */
    fun lockWithoutVision(pkg: String): Boolean {
        lockedPackage?.let { return it == pkg }
        if (isBlockedPackage(pkg)) return false
        lockedPackage = pkg
        return true
    }

    /** Khung hình không nhận ra. Chỉ cho chạm mù sau khi đã khóa game và chờ đủ lâu. */
    fun onUnknownFrame(): UnknownAction {
        if (lockedPackage == null) {
            candidate = null
            return UnknownAction.WAIT
        }
        unknownRounds++
        if (unknownRounds < unknownRoundsBeforeBlindTap) return UnknownAction.WAIT
        unknownRounds = 0
        if (blindTaps >= maxBlindTaps) return UnknownAction.STOP
        blindTaps++
        return UnknownAction.BLIND_TAP
    }

    companion object {
        private val BLOCKED_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.vending",
            "com.google.android.gms",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
        )

        // Dấu hiệu hộp thoại tiêu tiền thật. Nếu game hiển thị tiền ảo bằng "₫" thì bỏ mục đó.
        private val REAL_MONEY_HINTS = listOf(
            "google play", "thanh toán", "payment", "subscription",
            "đăng ký gói", "in-app purchase", "mua trong ứng dụng", "₫", "vnđ",
        )

        fun isBlockedPackage(pkg: String): Boolean = pkg.isBlank() || pkg in BLOCKED_PACKAGES

        fun looksLikeRealMoneyPrompt(texts: List<String>): Boolean =
            texts.any { text ->
                val lower = text.lowercase()
                REAL_MONEY_HINTS.any { it in lower }
            }
    }
}
