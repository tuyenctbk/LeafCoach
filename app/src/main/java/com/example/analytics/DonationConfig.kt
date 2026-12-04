package com.example.analytics

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object DonationConfig {
    const val PAYPAL_USERNAME = "leafcoach"
    const val KOFI_USERNAME = "leafcoach"

    val PAYPAL_PRESET_AMOUNTS = listOf(3, 5, 10)

    fun buildPayPalUrl(amountUsd: Int?): String {
        val base = "https://paypal.me/$PAYPAL_USERNAME"
        return if (amountUsd != null && amountUsd > 0) "$base/${amountUsd}USD" else base
    }

    fun buildKofiUrl(): String = "https://ko-fi.com/$KOFI_USERNAME"
}

object QrCodeGenerator {
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.parseColor("#0E2E1F"),
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix[x, y]) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}
