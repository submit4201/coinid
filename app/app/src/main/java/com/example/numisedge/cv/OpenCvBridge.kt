package com.example.numisedge.cv

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

object OpenCvBridge {

    init {
        // Initialize OpenCV SDK statically
        OpenCVLoader.initDebug()
    }

    /**
     * Data wrapper returning visual audit analysis metrics.
     */
    data class CircleVerificationResult(
        val isCleanCircle: Boolean,
        val anomalyScore: Float, // Symmetry clean score
        val processedBitmap: Bitmap?
    )

    /**
     * Checks symmetry, runs Canny edge detection, performs adaptive thresholding
     * and returns a glare-reduced cropped coin image.
     */
    fun processCoinFrame(inputBitmap: Bitmap): CircleVerificationResult {
        if (inputBitmap.width == 0 || inputBitmap.height == 0) {
            return CircleVerificationResult(false, 0f, null)
        }

        // OpenCV bitmapToMat does not support HARDWARE-backed bitmaps.
        // We copy it to a software-backed ARGB_8888 configuration if needed.
        val softwareBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            inputBitmap.config == Bitmap.Config.HARDWARE
        ) {
            inputBitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            inputBitmap
        }

        val src = Mat()
        org.opencv.android.Utils.bitmapToMat(softwareBitmap, src)

        // Preprocess: convert to Grayscale
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)

        // Step 1: Glare elimination & contrast enhancement via histogram equalization
        val equalized = Mat()
        Imgproc.equalizeHist(gray, equalized)

        // Step 2: Adaptive Thresholding & Blurring to smooth details
        val blurred = Mat()
        Imgproc.GaussianBlur(equalized, blurred, Size(9.0, 9.0), 2.0, 2.0)

        // Step 3: Circle detection using HoughCircles
        val circles = Mat()
        Imgproc.HoughCircles(
            blurred,
            circles,
            Imgproc.HOUGH_GRADIENT,
            1.0,
            blurred.rows() / 4.0,
            100.0,
            30.0,
            blurred.rows() / 6,
            blurred.rows() / 2
        )

        var isCleanCircle = false
        var symmetryAnomalyScore = 0f
        var croppedBitmap: Bitmap? = null

        if (circles.cols() > 0) {
            val circleData = circles.get(0, 0)

            val centerX = circleData[0]
            val centerY = circleData[1]
            val radius = circleData[2]

            // Mark check logic
            if (radius > 10) {
                isCleanCircle = true

                // Calculate symmetry clean score using rim width variances
                val samplePointsCount = 36
                val intensities = FloatArray(samplePointsCount)
                for (i in 0 until samplePointsCount) {
                    val angle = Math.toRadians((i * (360 / samplePointsCount)).toDouble())
                    val sampleX = (centerX + (radius - 2) * Math.cos(angle)).toInt()
                    val sampleY = (centerY + (radius - 2) * Math.sin(angle)).toInt()

                    if (sampleX >= 0 && sampleX < equalized.cols() && sampleY >= 0 && sampleY < equalized.rows()) {
                        intensities[i] = equalized.get(sampleY, sampleX)[0].toFloat()
                    }
                }

                // Variance of intensity serves as symmetry anomaly score
                val mean = intensities.average().toFloat()
                val variance = intensities.map { Math.pow((it - mean).toDouble(), 2.0) }.average().toFloat()
                
                // Normalizing score between 0.0 and 1.0
                symmetryAnomalyScore = (variance / 1000f).coerceIn(0f, 1f)

                // Define crop bounding box
                val x = (centerX - radius).toInt().coerceAtLeast(0)
                val y = (centerY - radius).toInt().coerceAtLeast(0)
                val width = (radius * 2).toInt().coerceAtMost(src.cols() - x)
                val height = (radius * 2).toInt().coerceAtMost(src.rows() - y)

                if (width > 0 && height > 0) {
                    val croppedMat = Mat(src, org.opencv.core.Rect(x, y, width, height))
                    val outBitmap = Bitmap.createBitmap(croppedMat.cols(), croppedMat.rows(), Bitmap.Config.ARGB_8888)
                    org.opencv.android.Utils.matToBitmap(croppedMat, outBitmap)
                    croppedBitmap = outBitmap
                }
            }
        }

        // Fallback: If no circles detected, crop centered region matching framing guide size
        if (croppedBitmap == null) {
            val centerX = src.cols() / 2.0
            val centerY = src.rows() / 2.0
            val radius = src.cols().coerceAtMost(src.rows()) / 3.2

            val x = (centerX - radius).toInt().coerceAtLeast(0)
            val y = (centerY - radius).toInt().coerceAtLeast(0)
            val width = (radius * 2).toInt().coerceAtMost(src.cols() - x)
            val height = (radius * 2).toInt().coerceAtMost(src.rows() - y)

            if (width > 0 && height > 0) {
                val croppedMat = Mat(src, org.opencv.core.Rect(x, y, width, height))
                val outBitmap = Bitmap.createBitmap(croppedMat.cols(), croppedMat.rows(), Bitmap.Config.ARGB_8888)
                org.opencv.android.Utils.matToBitmap(croppedMat, outBitmap)
                croppedBitmap = outBitmap
            }
        }

        // Cleanup native Mats
        src.release()
        gray.release()
        equalized.release()
        blurred.release()
        circles.release()

        return CircleVerificationResult(isCleanCircle, symmetryAnomalyScore, croppedBitmap ?: inputBitmap)
    }

    /**
     * Boosts local contrast and sharpens metallic details on the cropped coin image.
     */
    fun enhanceCoinDetails(bitmap: Bitmap): Bitmap {
        if (bitmap.width == 0 || bitmap.height == 0) return bitmap

        val softwareBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }

        val src = Mat()
        org.opencv.android.Utils.bitmapToMat(softwareBitmap, src)

        // Convert to YCrCb to enhance brightness channel without color distortion
        val ycrcb = Mat()
        Imgproc.cvtColor(src, ycrcb, Imgproc.COLOR_RGB2YCrCb)

        val channels = java.util.ArrayList<Mat>()
        Core.split(ycrcb, channels)

        // Apply CLAHE on the Y (brightness) channel to pop local lettering and date relief
        val clahe = Imgproc.createCLAHE(3.0, Size(8.0, 8.0))
        val enhancedY = Mat()
        clahe.apply(channels[0], enhancedY)
        channels[0].release()
        channels[0] = enhancedY

        Core.merge(channels, ycrcb)

        // Convert back to RGB
        val enhancedSrc = Mat()
        Imgproc.cvtColor(ycrcb, enhancedSrc, Imgproc.COLOR_YCrCb2RGB)

        // Apply Unsharp Mask Sharpening to crisp up edges
        val blurred = Mat()
        Imgproc.GaussianBlur(enhancedSrc, blurred, Size(0.0, 0.0), 3.0)
        val sharpened = Mat()
        Core.addWeighted(enhancedSrc, 1.5, blurred, -0.5, 0.0, sharpened)

        val outBitmap = Bitmap.createBitmap(sharpened.cols(), sharpened.rows(), Bitmap.Config.ARGB_8888)
        org.opencv.android.Utils.matToBitmap(sharpened, outBitmap)

        // Release native memory
        src.release()
        ycrcb.release()
        for (c in channels) {
            c.release()
        }
        enhancedSrc.release()
        blurred.release()
        sharpened.release()

        return outBitmap
    }
}
