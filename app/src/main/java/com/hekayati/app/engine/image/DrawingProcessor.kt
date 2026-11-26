package com.hekayati.app.engine.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Paper photo → clean drawing → cut-out character. All on-device with OpenCV.
 * Every function is blocking: call from Dispatchers.Default.
 */
object DrawingProcessor {

    const val WORK_SIDE = 1600 // long side used for all processing

    // ---------- decoding ----------

    fun decode(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap =
        decode(ImageDecoder.createSource(context.contentResolver, uri), maxSide)

    fun decode(file: File, maxSide: Int = 2048): Bitmap =
        decode(ImageDecoder.createSource(file), maxSide)

    /** ImageDecoder also applies the photo's EXIF rotation for us. */
    private fun decode(source: ImageDecoder.Source, maxSide: Int): Bitmap {
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val longSide = max(w, h)
            if (longSide > maxSide) {
                val k = maxSide.toFloat() / longSide
                decoder.setTargetSize((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
        }
        return if (bmp.config == Bitmap.Config.ARGB_8888) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
    }

    // ---------- step 2a: find the sheet of paper ----------

    /** Returns the 4 paper corners (TL, TR, BR, BL) in bitmap pixels, or null. */
    fun detectPaper(bmp: Bitmap): List<PointF>? {
        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        val scale = 500.0 / max(bmp.width, bmp.height)
        val small = Mat()
        Imgproc.resize(rgba, small, Size(bmp.width * scale, bmp.height * scale))
        val gray = Mat()
        Imgproc.cvtColor(small, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
        val edges = Mat()
        Imgproc.Canny(gray, edges, 40.0, 120.0)
        Imgproc.dilate(edges, edges, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)))

        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        val minArea = small.rows() * small.cols() * 0.2

        var result: List<PointF>? = null
        for (c in contours.sortedByDescending { Imgproc.contourArea(it) }.take(8)) {
            if (Imgproc.contourArea(c) < minArea) break
            val c2f = MatOfPoint2f(*c.toArray())
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(c2f, approx, 0.02 * Imgproc.arcLength(c2f, true), true)
            if (approx.total() == 4L && Imgproc.isContourConvex(MatOfPoint(*approx.toArray()))) {
                result = orderCorners(approx.toArray().map { PointF((it.x / scale).toFloat(), (it.y / scale).toFloat()) })
                break
            }
        }
        listOf(rgba, small, gray, edges).forEach { it.release() }
        return result
    }

    fun fullFrame(bmp: Bitmap): List<PointF> {
        val w = bmp.width - 1f
        val h = bmp.height - 1f
        return listOf(PointF(0f, 0f), PointF(w, 0f), PointF(w, h), PointF(0f, h))
    }

    private fun orderCorners(p: List<PointF>): List<PointF> {
        val tl = p.minBy { it.x + it.y }
        val br = p.maxBy { it.x + it.y }
        val tr = p.minBy { it.y - it.x }
        val bl = p.maxBy { it.y - it.x }
        return listOf(tl, tr, br, bl)
    }

    // ---------- step 2b: flatten the perspective ----------

    fun warp(bmp: Bitmap, corners: List<PointF>): Bitmap {
        val (tl, tr, br, bl) = corners
        var w = max(dist(tl, tr), dist(bl, br))
        var h = max(dist(tl, bl), dist(tr, br))
        val k = min(1.0, WORK_SIDE / max(w, h))
        w = (w * k).coerceAtLeast(16.0)
        h = (h * k).coerceAtLeast(16.0)

        val src = MatOfPoint2f(tl.cv(), tr.cv(), br.cv(), bl.cv())
        val dst = MatOfPoint2f(Point(0.0, 0.0), Point(w - 1, 0.0), Point(w - 1, h - 1), Point(0.0, h - 1))
        val m = Imgproc.getPerspectiveTransform(src, dst)
        val input = Mat()
        Utils.bitmapToMat(bmp, input)
        val out = Mat()
        Imgproc.warpPerspective(input, out, m, Size(w, h), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE)
        val result = Bitmap.createBitmap(out.cols(), out.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(out, result)
        listOf(input, out, m).forEach { it.release() }
        return result
    }

    fun rotate90(bmp: Bitmap, times: Int): Bitmap {
        val turns = ((times % 4) + 4) % 4
        if (turns == 0) return bmp
        val m = Matrix().apply { postRotate(90f * turns) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    // ---------- step 2c: white paper, strong colors ----------

    /**
     * Divides the image by an estimate of the empty paper (ink removed by a large
     * dilation, then smoothed). This erases soft shadows and yellow light.
     */
    fun whiten(bmp: Bitmap, boostColors: Boolean = true): Bitmap {
        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)

        // Estimate the paper on a quarter-size copy (fast), then scale back up.
        val small = Mat()
        Imgproc.resize(rgb, small, Size(rgb.cols() / 4.0, rgb.rows() / 4.0), 0.0, 0.0, Imgproc.INTER_AREA)
        // The window must be wider than the biggest coloured fill, otherwise a
        // solid crayon area is mistaken for paper and comes out hollow.
        val k = ((max(small.cols(), small.rows()) / 8) or 1).coerceAtLeast(7).toDouble()
        Imgproc.dilate(small, small, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k, k)))
        Imgproc.GaussianBlur(small, small, Size(0.0, 0.0), k / 2)
        val paper = Mat()
        Imgproc.resize(small, paper, rgb.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)

        val out = Mat()
        Core.divide(rgb, paper, out, 255.0)
        out.convertTo(out, -1, 1.15, -30.0) // deepen the lines a little

        if (boostColors) {
            val hsv = Mat()
            Imgproc.cvtColor(out, hsv, Imgproc.COLOR_RGB2HSV)
            val channels = ArrayList<Mat>()
            Core.split(hsv, channels)
            channels[1].convertTo(channels[1], -1, 1.3, 0.0)
            Core.merge(channels, hsv)
            Imgproc.cvtColor(hsv, out, Imgproc.COLOR_HSV2RGB)
            hsv.release()
            channels.forEach { it.release() }
        }

        Imgproc.cvtColor(out, rgba, Imgproc.COLOR_RGB2RGBA)
        val result = Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rgba, result)
        listOf(rgba, rgb, small, paper, out).forEach { it.release() }
        return result
    }

    // ---------- step 3: separate the character ----------

    /**
     * Builds an ALPHA_8 mask: opaque on the character, transparent on the paper.
     * Lines + coloured areas are found, gaps are closed, then everything enclosed
     * by the outline is filled (so an uncoloured body still counts).
     */
    fun autoMask(bmp: Bitmap): Bitmap {
        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val shortSide = min(bmp.width, bmp.height)

        // Pencil and pen lines.
        val ink = Mat()
        val block = ((shortSide / 30) or 1).coerceAtLeast(15)
        Imgproc.adaptiveThreshold(gray, ink, 255.0, Imgproc.ADAPTIVE_THRESH_MEAN_C, Imgproc.THRESH_BINARY_INV, block, 15.0)

        // Coloured areas (crayons, markers) even without an outline.
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        val hsv = Mat()
        Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
        val sat = Mat()
        Core.extractChannel(hsv, sat, 1)
        val colored = Mat()
        Imgproc.threshold(sat, colored, 50.0, 255.0, Imgproc.THRESH_BINARY)

        // Large dark fills.
        val dark = Mat()
        Imgproc.threshold(gray, dark, 120.0, 255.0, Imgproc.THRESH_BINARY_INV)

        val fg = Mat()
        Core.bitwise_or(ink, colored, fg)
        Core.bitwise_or(fg, dark, fg)
        Imgproc.morphologyEx(fg, fg, Imgproc.MORPH_OPEN, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(3.0, 3.0)))
        val ck = ((shortSide / 150) or 1).coerceAtLeast(5).toDouble()
        Imgproc.morphologyEx(fg, fg, Imgproc.MORPH_CLOSE, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(ck, ck)))

        // Flood the outside from the border; whatever the flood can't reach is the character.
        val padded = Mat()
        Core.copyMakeBorder(fg, padded, 1, 1, 1, 1, Core.BORDER_CONSTANT, Scalar(0.0))
        val floodMask = Mat.zeros(padded.rows() + 2, padded.cols() + 2, CvType.CV_8UC1)
        Imgproc.floodFill(padded, floodMask, Point(0.0, 0.0), Scalar(128.0))
        val filledPadded = Mat()
        Core.compare(padded, Scalar(128.0), filledPadded, Core.CMP_NE)
        val filled = filledPadded.submat(1, filledPadded.rows() - 1, 1, filledPadded.cols() - 1).clone()

        // Keep the big pieces, drop specks of dust.
        val labels = Mat()
        val stats = Mat()
        val centroids = Mat()
        val n = Imgproc.connectedComponentsWithStats(filled, labels, stats, centroids, 8, CvType.CV_32S)
        val total = filled.rows().toDouble() * filled.cols()
        var maxArea = 0.0
        for (i in 1 until n) maxArea = max(maxArea, stats.get(i, Imgproc.CC_STAT_AREA)[0])

        val out = Mat.zeros(filled.size(), CvType.CV_8UC1)
        if (maxArea < total * 0.01) {
            out.setTo(Scalar(255.0)) // nothing found: keep everything, the child can erase
        } else {
            val tmp = Mat()
            for (i in 1 until n) {
                val area = stats.get(i, Imgproc.CC_STAT_AREA)[0]
                if (area >= maxArea * 0.15 && area >= total * 0.0005) {
                    Core.compare(labels, Scalar(i.toDouble()), tmp, Core.CMP_EQ)
                    Core.bitwise_or(out, tmp, out)
                }
            }
            tmp.release()
        }
        Imgproc.GaussianBlur(out, out, Size(3.0, 3.0), 0.0) // soft edge

        val mask = matToAlphaBitmap(out)
        listOf(rgba, gray, ink, rgb, hsv, sat, colored, dark, fg, padded, floodMask, filledPadded, filled, labels, stats, centroids, out)
            .forEach { it.release() }
        return mask
    }

    private fun matToAlphaBitmap(m: Mat): Bitmap {
        val w = m.cols()
        val h = m.rows()
        val bytes = ByteArray(w * h)
        m.get(0, 0, bytes)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val rowBytes = bmp.rowBytes
        val buffer = if (rowBytes == w) {
            bytes
        } else {
            ByteArray(rowBytes * h).also { padded ->
                for (y in 0 until h) System.arraycopy(bytes, y * w, padded, y * rowBytes, w)
            }
        }
        bmp.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(buffer))
        return bmp
    }

    // ---------- step 3b: final transparent PNG ----------

    /** Applies the mask, crops to the character and limits size. Null if the mask is empty. */
    fun composeCutout(image: Bitmap, mask: Bitmap, maxSide: Int = 1024): Bitmap? {
        val w = image.width
        val h = image.height
        val alpha = IntArray(w * h)
        mask.getPixels(alpha, 0, w, 0, 0, w, h)
        var x0 = w
        var y0 = h
        var x1 = -1
        var y1 = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((alpha[row + x] ushr 24) > 24) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
            }
        }
        if (x1 < 0) return null
        val pad = 6
        val crop = Rect((x0 - pad).coerceAtLeast(0), (y0 - pad).coerceAtLeast(0), (x1 + pad + 1).coerceAtMost(w), (y1 + pad + 1).coerceAtMost(h))
        val k = min(1f, maxSide.toFloat() / max(crop.width(), crop.height()))
        val outW = (crop.width() * k).roundToInt().coerceAtLeast(1)
        val outH = (crop.height() * k).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val dst = Rect(0, 0, outW, outH)
        val filter = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(image, crop, dst, filter)
        val dstIn = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        canvas.drawBitmap(mask, crop, dst, dstIn)
        return out
    }

    private fun dist(a: PointF, b: PointF): Double = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
    private fun PointF.cv() = Point(x.toDouble(), y.toDouble())
}
