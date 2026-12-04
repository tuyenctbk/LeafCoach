package com.example.ui.components

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.util.CameraLightMeterEngine
import com.example.util.CameraLightTelemetry
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "CameraLightPreview"
private const val SAMPLE_INTERVAL_MS = 160L

/**
 * Live CameraX viewfinder with real-time Camera2 exposure metadata + Y-plane luminance
 * metering. Displays a center-weighted reticle, live HUD readout, lens toggle, and lock button.
 */
@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun CameraLightPreviewView(
    useFrontCamera: Boolean,
    isReadingLocked: Boolean,
    telemetry: CameraLightTelemetry,
    showFootCandles: Boolean,
    onToggleLens: () -> Unit,
    onToggleLock: () -> Unit,
    onTelemetryUpdate: (CameraLightTelemetry) -> Unit,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnUpdate by rememberUpdatedState(onTelemetryUpdate)
    val latestOnError by rememberUpdatedState(onCameraError)
    val latestLocked by rememberUpdatedState(isReadingLocked)

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    var activeLensSupported by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        val latestAperture = AtomicReference<Float?>(null)
        val latestExposureNs = AtomicReference<Long?>(null)
        val latestIso = AtomicReference<Int?>(null)
        val lastEmitMs = AtomicLong(0L)
        val smoothedLuxRef = AtomicReference<Int?>(null)
        var reusableYBuffer = ByteArray(0)
        var boundProvider: ProcessCameraProvider? = null

        val captureCallback = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult
            ) {
                result.get(CaptureResult.LENS_APERTURE)?.let { if (it > 0f) latestAperture.set(it) }
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { if (it > 0L) latestExposureNs.set(it) }
                result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { if (it > 0) latestIso.set(it) }
            }
        }

        cameraProviderFuture.addListener(
            {
                try {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider

                    val requestedSelector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val resolvedSelector = when {
                        provider.hasCamera(requestedSelector) -> requestedSelector
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> {
                            activeLensSupported = false
                            latestOnError(context.getString(R.string.light_cam_none))
                            return@addListener
                        }
                    }

                    val previewBuilder = Preview.Builder()
                    Camera2Interop.Extender(previewBuilder)
                        .setSessionCaptureCallback(captureCallback)
                    val preview = previewBuilder.build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            if (latestLocked) return@setAnalyzer
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs.get() < SAMPLE_INTERVAL_MS) return@setAnalyzer
                            lastEmitMs.set(now)

                            val yPlane = imageProxy.planes.firstOrNull() ?: return@setAnalyzer
                            val buffer = yPlane.buffer
                            val size = buffer.remaining()
                            if (reusableYBuffer.size < size) {
                                reusableYBuffer = ByteArray(size)
                            }
                            buffer.get(reusableYBuffer, 0, size)

                            val avgLuma = CameraLightMeterEngine.computeCenterWeightedLuma(
                                yBytes = reusableYBuffer,
                                width = imageProxy.width,
                                height = imageProxy.height,
                                rowStride = yPlane.rowStride
                            )

                            val aperture = latestAperture.get()
                            val exposureNs = latestExposureNs.get()
                            val iso = latestIso.get()
                            val hasExposureMeta = aperture != null && exposureNs != null && iso != null

                            val rawLux = if (aperture != null && exposureNs != null && iso != null) {
                                CameraLightMeterEngine.estimateLuxFromExposure(
                                    aperture = aperture,
                                    exposureTimeNs = exposureNs,
                                    iso = iso,
                                    avgLumaNormalized = avgLuma
                                )
                            } else {
                                CameraLightMeterEngine.estimateLuxFromLuma(avgLuma)
                            }

                            val smoothedLux = CameraLightMeterEngine.smoothLux(
                                previousLux = smoothedLuxRef.get(),
                                newLux = rawLux
                            )
                            smoothedLuxRef.set(smoothedLux)

                            val snapshot = CameraLightTelemetry(
                                lux = smoothedLux,
                                footCandles = CameraLightMeterEngine.luxToFootCandles(smoothedLux),
                                avgLumaNormalized = avgLuma,
                                iso = iso,
                                exposureTimeNs = exposureNs,
                                aperture = aperture,
                                usedExposureMetadata = hasExposureMeta
                            )
                            mainHandler.post { latestOnUpdate(snapshot) }
                        } finally {
                            imageProxy.close()
                        }
                    }

                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, resolvedSelector, preview, imageAnalysis)
                    activeLensSupported = true
                } catch (e: Exception) {
                    Log.w(TAG, "CameraX bind failed", e)
                    latestOnError(context.getString(R.string.light_cam_unavailable))
                }
            },
            ContextCompat.getMainExecutor(context)
        )

        onDispose {
            runCatching { boundProvider?.unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
            .testTag("camera_light_preview_box")
    ) {
        if (activeLensSupported) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle scrim at top & bottom for crisp HUD readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.45f),
                        0.30f to Color.Transparent,
                        0.68f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.62f)
                    )
                )
        )

        // Center-weighted botanical metering reticle matching the 50% analysis zone
        val reticleColor = if (isReadingLocked) Color(0xFFFFD166) else Color.White.copy(alpha = 0.85f)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boxW = size.width * 0.44f
            val boxH = size.height * 0.46f
            val left = (size.width - boxW) / 2f
            val top = (size.height - boxH) / 2f
            drawRoundRect(
                color = reticleColor.copy(alpha = 0.55f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )
            // Center crosshair ticks
            val cx = size.width / 2f
            val cy = size.height / 2f
            val arm = 8.dp.toPx()
            drawLine(reticleColor, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 1.5.dp.toPx())
            drawLine(reticleColor, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 1.5.dp.toPx())
        }

        // Top HUD: Metering mode pill & lens / lock buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = when {
                        isReadingLocked -> stringResource(R.string.light_hud_locked)
                        telemetry.usedExposureMetadata -> stringResource(R.string.light_hud_optics)
                        else -> stringResource(R.string.light_hud_luma)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isReadingLocked) Color(0xFFFFD166) else Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("camera_lock_reading_button")
                ) {
                    Surface(
                        color = if (isReadingLocked) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isReadingLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = if (isReadingLocked) "Resume live reading" else "Hold reading",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleLens,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("camera_flip_lens_button")
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Cameraswitch,
                                contentDescription = if (useFrontCamera) "Switch to rear camera" else "Switch to front camera",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom HUD: Live optical readout & shutter/ISO telemetry
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Camera reading ${telemetry.lux} lux, ${telemetry.footCandles} foot candles"
                }
            ) {
                Text(
                    text = if (showFootCandles) "${telemetry.footCandles} fc" else "${telemetry.lux} lx",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = if (showFootCandles) "${telemetry.lux} lx" else "${telemetry.footCandles} foot-candles",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f)
                )
            }

            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp)
            ) {
                val metaLabel = if (telemetry.usedExposureMetadata) {
                    val fStop = telemetry.aperture?.let { "f/${String.format("%.1f", it)}" } ?: "f/--"
                    val shutter = CameraLightMeterEngine.formatShutterSpeed(telemetry.exposureTimeNs)
                    val isoStr = telemetry.iso?.let { "ISO $it" } ?: "ISO --"
                    "$fStop · $shutter · $isoStr"
                } else {
                    val pct = (telemetry.avgLumaNormalized * 100f).toInt()
                    "${if (useFrontCamera) "Front" else "Rear"} · Luma $pct%"
                }
                Text(
                    text = metaLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
