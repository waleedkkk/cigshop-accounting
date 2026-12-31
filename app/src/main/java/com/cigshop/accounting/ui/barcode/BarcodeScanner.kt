package com.cigshop.accounting.ui.barcode

import android.media.MediaPlayer
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import com.cigshop.accounting.feature.settings.SettingsStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun BarcodeScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BarcodeScannerDialogFull(
        onResult = { sku, _ -> onResult(sku) },
        onDismiss = onDismiss
    )
}

@Composable
fun BarcodeScannerDialogFull(
    isSaleMode: Boolean = false,
    resolveProductName: ((String) -> String?)? = null,
    resolveProductUnit: ((String) -> String?)? = null,
    resolveProductPrice: ((String) -> String?)? = null,
    onResult: (String, Int) -> Unit,
    onQuantityChanged: ((String, Int) -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDenied = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var lastScannedSku by remember { mutableStateOf("") }
    var quantity by remember { mutableIntStateOf(1) }
    var torchOn by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var zoomLevel by remember { mutableFloatStateOf(0f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("مسح الباركود")
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "إغلاق") }
            }
        },
        text = {
            Column {
                if (hasCameraPermission) {
                    Box(modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp))) {
                        CameraPreview(
                            onBarcodeDetected = { barcode ->
                                val isDuplicate = SettingsStore.ignoreDuplicateBarcode && barcode == lastScannedSku
                                if (!isDuplicate) {
                                    lastScannedSku = barcode
                                    quantity = 1
                                    onResult(barcode, 1)
                                }
                            },
                            torchOn = torchOn,
                            useFrontCamera = useFrontCamera,
                            onCameraReady = { camera -> cameraRef = camera },
                            modifier = Modifier.fillMaxSize()
                        )
                        // أزرار التحكم بالكاميرا (أسفل المعاينة)
                        Row(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (!useFrontCamera) {
                                FilledIconButton(
                                    onClick = {
                                        torchOn = !torchOn
                                        cameraRef?.cameraControl?.enableTorch(torchOn)
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (torchOn) Color(0xFFFFD700) else Color.Black.copy(alpha = 0.55f),
                                        contentColor = if (torchOn) Color.Black else Color.White
                                    ),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                        contentDescription = if (torchOn) "إطفاء الكشاف" else "تشغيل الكشاف"
                                    )
                                }
                            }
                            FilledIconButton(
                                onClick = {
                                    torchOn = false
                                    useFrontCamera = !useFrontCamera
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.55f),
                                    contentColor = Color.White
                                ),
                                shape = CircleShape
                            ) {
                                Icon(Icons.Default.FlipCameraAndroid, contentDescription = "تبديل الكاميرا")
                            }
                        }
                    }
                    // شريط التكبير
                    Slider(
                        value = zoomLevel,
                        onValueChange = { level ->
                            zoomLevel = level
                            cameraRef?.cameraControl?.setLinearZoom(level)
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    if (lastScannedSku.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        // رقم الباركود
                        Text(
                            lastScannedSku,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        // اسم المنتج والسعر
                        val name = resolveProductName?.invoke(lastScannedSku)
                        val price = resolveProductPrice?.invoke(lastScannedSku)
                        if (!name.isNullOrBlank() && name != lastScannedSku) {
                            Spacer(Modifier.height(4.dp))
                            val displayText = if (!price.isNullOrBlank() && price != "0") "$name  •  $price ₪" else name
                            Text(
                                displayText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        if (isSaleMode) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                IconButton(onClick = {
                                    if (quantity > 1) { quantity--; onQuantityChanged?.invoke(lastScannedSku, quantity) }
                                }) { Text("➖") }
                                Text("$quantity", style = MaterialTheme.typography.titleMedium)
                                IconButton(onClick = {
                                    quantity++; onQuantityChanged?.invoke(lastScannedSku, quantity)
                                }) { Text("➕") }
                            }
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("يجب السماح بإذن الكاميرا لمسح الباركود")
                        if (permissionDenied) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                })
                            }) { Text("⚙️ فتح إعدادات التطبيق") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("تم ✓") }
        },
        dismissButton = {
            TextButton(onClick = {
                onCancel?.invoke()
                onDismiss()
            }) { Text("إلغاء") }
        }
    )
}

@Composable
private fun CameraPreview(
    onBarcodeDetected: (String) -> Unit,
    torchOn: Boolean,
    useFrontCamera: Boolean,
    onCameraReady: (Camera) -> Unit,
    modifier: Modifier = Modifier
) {
    InlineBarcodeCameraPreview(
        onBarcodeDetected = onBarcodeDetected,
        torchOn = torchOn,
        useFrontCamera = useFrontCamera,
        cooldownMs = 500L,
        ignoreDuplicate = SettingsStore.ignoreDuplicateBarcode,
        onCameraReady = onCameraReady,
        modifier = modifier
    )
}

@Composable
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
fun InlineBarcodeCameraPreview(
    onBarcodeDetected: (String) -> Unit,
    torchOn: Boolean,
    useFrontCamera: Boolean,
    cooldownMs: Long = 1200L,
    ignoreDuplicate: Boolean = false,
    onCameraReady: (Camera) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val detected = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scannerOptions = remember {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_QR_CODE
            )
            .build()
    }
    val scanner = remember { BarcodeScanning.getClient(scannerOptions) }
    val lastRead = remember { java.util.concurrent.atomic.AtomicReference("") }
    val readCount = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    val confirmedBarcode = remember { java.util.concurrent.atomic.AtomicReference("") }
    val currentOnDetected by rememberUpdatedState(onBarcodeDetected)
    val currentIgnoreDuplicate by rememberUpdatedState(ignoreDuplicate)
    val currentCooldownMs by rememberUpdatedState(cooldownMs)
    val REQUIRED_READS = 3

    LaunchedEffect(useFrontCamera) { detected.set(false) }

    DisposableEffect(useFrontCamera) {
        onDispose {
            try { ProcessCameraProvider.getInstance(context).get().unbindAll() } catch (_: Exception) { }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            executor.shutdown()
            scanner.close()
            try { ProcessCameraProvider.getInstance(context).get().unbindAll() } catch (_: Exception) { }
        }
    }

    key(useFrontCamera) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    try {
                        val cameraProvider = future.get()
                        val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                        val previewBuilder = Preview.Builder()
                        if (SettingsStore.cameraAutoFocus) {
                            androidx.camera.camera2.interop.Camera2Interop.Extender(previewBuilder)
                                .setCaptureRequestOption(android.hardware.camera2.CaptureRequest.CONTROL_AF_MODE, android.hardware.camera2.CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                        }
                        val preview = previewBuilder.build().also { it.surfaceProvider = previewView.surfaceProvider }
                        val analysis = ImageAnalysis.Builder()
                            .setTargetResolution(Size(1280, 720))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build().also { ia ->
                                ia.setAnalyzer(executor) { imageProxy ->
                                    val mediaImage = imageProxy.image
                                    if (mediaImage != null && !detected.get()) {
                                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                        scanner.process(image)
                                            .addOnSuccessListener { barcodes ->
                                                val bc = barcodes.firstOrNull { it.valueType == Barcode.TYPE_PRODUCT }
                                                    ?: barcodes.firstOrNull { it.rawValue != null }
                                                if (bc?.rawValue != null && !detected.get()) {
                                                    val value = bc.rawValue!!
                                                    if (value == lastRead.get()) {
                                                        val count = readCount.incrementAndGet()
                                                        if (count >= REQUIRED_READS && detected.compareAndSet(false, true)) {
                                                            val isRepeat = currentIgnoreDuplicate && value == confirmedBarcode.get()
                                                            if (!isRepeat) {
                                                                confirmedBarcode.set(value)
                                                                try { MediaPlayer.create(ctx, com.cigshop.accounting.R.raw.store_scanner_beep)?.apply { setOnCompletionListener { release() }; start() } } catch (_: Exception) {}
                                                                currentOnDetected(value)
                                                            }
                                                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                                                lastRead.set("")
                                                                readCount.set(0)
                                                                detected.set(false)
                                                            }, currentCooldownMs)
                                                        }
                                                    } else {
                                                        lastRead.set(value)
                                                        readCount.set(1)
                                                    }
                                                }
                                            }
                                            .addOnFailureListener { }
                                            .addOnCompleteListener { imageProxy.close() }
                                    } else imageProxy.close()
                                }
                            }
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                        onCameraReady(camera)
                        camera.cameraControl.enableTorch(torchOn)
                    } catch (e: Exception) {
                        android.util.Log.e("BarcodeScanner", "Camera bind failed", e)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = modifier
        )
    }
}
