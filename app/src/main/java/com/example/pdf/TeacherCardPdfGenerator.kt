package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.OutputStream

data class TeacherAccessCardData(
    val name: String,
    val username: String,
    val sixDigitToken: String,
    val badgeLabel: String = "GURU TETAP"
)

/**
 * Generates printable CR80 Landscape (85.6 mm x 54.0 mm) Teacher Access ID Cards as PDF
 * using Android's built-in PdfDocument API (zero external PDF library, works 100% offline).
 */
object TeacherCardPdfGenerator {

    // ISO/IEC 7810 ID-1 (CR80 standard ID card, landscape): 85.6mm x 54.0mm at 72 DPI
    private const val CARD_W = 243f
    private const val CARD_H = 153f

    // A4 Portrait at 72 DPI: 210mm x 297mm -> 595pt x 842pt (fits 2 cols x 4 rows = 8 cards/page)
    private const val A4_W = 595
    private const val A4_H = 842

    // SMK Bhakti Kencana Ciawi palette (strictly zero green)
    private val COLOR_CHARCOAL = Color.parseColor("#1E1913")
    private val COLOR_GOLD = Color.parseColor("#9A6000")
    private val COLOR_GOLD_SOFT = Color.parseColor("#FEF0B5")
    private val COLOR_GOLD_DARK = Color.parseColor("#7E4F00")
    private val COLOR_AMBER = Color.parseColor("#E8A800")
    private val COLOR_RED = Color.parseColor("#B91C22")
    private val COLOR_BLUE = Color.parseColor("#1554A3")
    private val COLOR_CANVAS = Color.parseColor("#FFFCF3")
    private val COLOR_BORDER = Color.parseColor("#C8B37A")
    private val COLOR_INK = Color.parseColor("#17120C")
    private val COLOR_MUTED = Color.parseColor("#473C2E")

    fun writeCardsPdf(
        context: Context,
        outputUri: Uri,
        cards: List<TeacherAccessCardData>,
        portalUrl: String,
        singleCardPageSize: Boolean = false
    ): Boolean {
        if (cards.isEmpty()) return false
        val out: OutputStream = context.contentResolver.openOutputStream(outputUri) ?: return false
        return out.use { stream ->
            writeCardsPdfToStream(stream, cards, portalUrl, singleCardPageSize)
        }
    }

    fun writeCardsPdfToStream(
        outputStream: OutputStream,
        cards: List<TeacherAccessCardData>,
        portalUrl: String,
        singleCardPageSize: Boolean = false
    ): Boolean {
        if (cards.isEmpty()) return false
        val cleanPortal = portalUrl.trim().trimEnd('/').ifBlank { "https://ifp.adminbkc.web.id" } + "/guru"
        val portalHost = cleanPortal.removePrefix("https://").removePrefix("http://")
        val qrBitmap = createQrBitmap(cleanPortal, 180)
        val doc = PdfDocument()

        try {
            if (singleCardPageSize) {
                cards.forEachIndexed { index, card ->
                    val pageInfo = PdfDocument.PageInfo.Builder(CARD_W.toInt(), CARD_H.toInt(), index + 1).create()
                    val page = doc.startPage(pageInfo)
                    drawLandscapeIdCard(page.canvas, 0f, 0f, card, portalHost, qrBitmap, drawCutGuide = false)
                    doc.finishPage(page)
                }
            } else {
                val perPage = 8
                val totalPages = (cards.size + perPage - 1) / perPage
                for (p in 0 until totalPages) {
                    val pageInfo = PdfDocument.PageInfo.Builder(A4_W, A4_H, p + 1).create()
                    val page = doc.startPage(pageInfo)
                    val canvas = page.canvas

                    // White sheet background + header note
                    canvas.drawColor(Color.WHITE)
                    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = COLOR_INK
                        textSize = 11f
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = COLOR_MUTED
                        textSize = 8.5f
                    }
                    canvas.drawText("KARTU AKSES GURU IFP — SMK BHAKTI KENCANA CIAWI", 44f, 30f, titlePaint)
                    canvas.drawText(
                        "Ukuran standar ID Card menyamping (85.6 × 54 mm) · Potong mengikuti garis putus-putus · Hal ${p + 1}/$totalPages",
                        44f,
                        43f,
                        subPaint
                    )

                    val start = p * perPage
                    val end = minOf(cards.size, start + perPage)
                    for (i in start until end) {
                        val localIdx = i - start
                        val col = localIdx % 2
                        val row = localIdx / 2
                        val x = 44f + col * (CARD_W + 21f)
                        val y = 60f + row * (CARD_H + 22f)
                        drawLandscapeIdCard(canvas, x, y, cards[i], portalHost, qrBitmap, drawCutGuide = true)
                    }
                    doc.finishPage(page)
                }
            }
            doc.writeTo(outputStream)
            outputStream.flush()
            return true
        } finally {
            doc.close()
            qrBitmap?.recycle()
        }
    }

    private fun drawLandscapeIdCard(
        canvas: Canvas,
        x: Float,
        y: Float,
        card: TeacherAccessCardData,
        portalHost: String,
        qrBitmap: Bitmap?,
        drawCutGuide: Boolean
    ) {
        canvas.save()
        canvas.translate(x, y)

        if (drawCutGuide) {
            val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.7f
                pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
            }
            canvas.drawRect(-3f, -3f, CARD_W + 3f, CARD_H + 3f, cutPaint)
        }

        val cardRect = RectF(0f, 0f, CARD_W, CARD_H)
        val radius = 8f

        // Base cream card fill
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_CANVAS
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint)

        // Clip inside rounded card for crisp header/footer stripes
        val clipPath = android.graphics.Path().apply {
            addRoundRect(cardRect, radius, radius, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Top Charcoal Header (31pt tall)
        val headerH = 31f
        val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CHARCOAL }
        canvas.drawRect(0f, 0f, CARD_W, headerH, hdrPaint)

        // Crimson accent bar under header
        val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_RED }
        canvas.drawRect(0f, headerH, CARD_W, headerH + 2.4f, redPaint)

        // Emblem badge on header left
        val emblemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD }
        val emblemRect = RectF(9f, 6f, 28f, 25f)
        canvas.drawRoundRect(emblemRect, 4f, 4f, emblemPaint)
        val emblemStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        canvas.drawRoundRect(emblemRect, 4f, 4f, emblemStroke)
        val ifpTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("IFP", emblemRect.centerX(), emblemRect.centerY() + 2.7f, ifpTxtPaint)

        // School title + subtitle
        val schoolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD_SOFT
            textSize = 7.6f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subHdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 5.8f
        }
        canvas.drawText("SMK BHAKTI KENCANA CIAWI", 34f, 14.5f, schoolPaint)
        canvas.drawText("KARTU AKSES PANEL IFP 75\"", 34f, 23f, subHdrPaint)

        // Right pill tag (GURU TETAP / BERJANGKA)
        val tagText = card.badgeLabel.uppercase().take(12)
        val tagTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 5.6f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tagW = (tagTxtPaint.measureText(tagText) + 10f).coerceAtLeast(44f)
        val tagRect = RectF(CARD_W - tagW - 8f, 9f, CARD_W - 8f, 22f)
        canvas.drawRoundRect(tagRect, 3.5f, 3.5f, emblemPaint)
        canvas.drawRoundRect(tagRect, 3.5f, 3.5f, emblemStroke)
        canvas.drawText(tagText, tagRect.centerX(), tagRect.centerY() + 2f, tagTxtPaint)

        // Left body column (width ~168pt)
        val bodyTop = headerH + 8f
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD
            textSize = 5.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("IDENTITAS PENGAJAR", 10f, bodyTop + 5f, lblPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val displayName = ellipsizeText(card.name.trim().ifBlank { "Guru SMK BKC" }, namePaint, 158f)
        canvas.drawText(displayName, 10f, bodyTop + 18.5f, namePaint)

        val userPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.2f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val cleanUser = card.username.trim().removePrefix("@").ifBlank { "-" }
        canvas.drawText("@$cleanUser", 10f, bodyTop + 29f, userPaint)

        // Token highlight box
        val tokBox = RectF(10f, bodyTop + 36f, 168f, bodyTop + 76f)
        val tokFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD_SOFT }
        val tokBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
        }
        canvas.drawRoundRect(tokBox, 5f, 5f, tokFill)
        canvas.drawRoundRect(tokBox, 5f, 5f, tokBorder)

        val tokLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD_DARK
            textSize = 5.4f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("TOKEN AKSES 6 DIGIT (ONLINE & OFFLINE)", tokBox.left + 6f, tokBox.top + 11f, tokLblPaint)

        val cleanDigits = card.sixDigitToken.filter { it.isDigit() }.take(6)
        val tokValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (cleanDigits.length == 6) COLOR_INK else COLOR_GOLD_DARK
            textSize = if (cleanDigits.length == 6) 14.5f else 8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val tokenDisplay = if (cleanDigits.length == 6) {
            cleanDigits.toCharArray().joinToString(" ")
        } else {
            "____ ____ ____ (Isi / Reset)"
        }
        canvas.drawText(tokenDisplay, tokBox.left + 6f, tokBox.top + 30.5f, tokValPaint)

        // Footer instruction text
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 5.4f
        }
        val footText = ellipsizeText("$portalHost · Jaga kerahasiaan token", footPaint, 160f)
        canvas.drawText(footText, 10f, CARD_H - 10f, footPaint)

        // Dashed vertical divider before QR zone
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
            pathEffect = DashPathEffect(floatArrayOf(2.5f, 2f), 0f)
        }
        canvas.drawLine(176f, headerH + 8f, 176f, CARD_H - 10f, divPaint)

        // Right QR Code Box
        val qrSize = 52f
        val qrLeft = 183f
        val qrTop = headerH + 17f
        val qrFrame = RectF(qrLeft - 2.5f, qrTop - 2.5f, qrLeft + qrSize + 2.5f, qrTop + qrSize + 2.5f)
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val qrStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRoundRect(qrFrame, 4f, 4f, whiteFill)
        canvas.drawRoundRect(qrFrame, 4f, 4f, qrStroke)
        if (qrBitmap != null) {
            val dst = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
            canvas.drawBitmap(qrBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        val qrCapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE
            textSize = 5.8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("Scan Portal Guru", qrFrame.centerX(), qrFrame.bottom + 10f, qrCapPaint)

        // Bottom Gold-Red Stripe
        val bGold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD }
        val bAmber = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
        canvas.drawRect(0f, CARD_H - 3.5f, CARD_W * 0.45f, CARD_H, bGold)
        canvas.drawRect(CARD_W * 0.45f, CARD_H - 3.5f, CARD_W * 0.72f, CARD_H, bAmber)
        canvas.drawRect(CARD_W * 0.72f, CARD_H - 3.5f, CARD_W, CARD_H, redPaint)

        canvas.restore()

        // Outer border
        val outerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        canvas.drawRoundRect(cardRect, radius, radius, outerBorder)
        canvas.restore()
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var trimmed = text
        while (trimmed.length > 3 && paint.measureText("$trimmed…") > maxWidth) {
            trimmed = trimmed.dropLast(1)
        }
        return "$trimmed…"
    }

    private fun createQrBitmap(content: String, sizePx: Int): Bitmap? {
        return runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) COLOR_INK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }
}
