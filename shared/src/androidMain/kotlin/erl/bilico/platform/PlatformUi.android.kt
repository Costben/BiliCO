package erl.bilico.platform

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import erl.bilico.ui.LocalRouteIsTop
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.tan

private val mainHandler = Handler(Looper.getMainLooper())

private fun runOnMain(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
}

actual fun uptimeMillis(): Long = SystemClock.uptimeMillis()

actual fun copyToClipboard(context: PlatformContext, text: String, label: String) {
    val cm = context.androidContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label.ifBlank { "BiliCO" }, text))
}

actual fun openExternalUrl(context: PlatformContext, url: String) {
    val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return
    val intent = Intent(Intent.ACTION_VIEW, parsed).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { (AndroidPlatformBridge.currentActivity() ?: context.androidContext).startActivity(intent) }
}

actual fun shareText(context: PlatformContext, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
    }
    val chooser = Intent.createChooser(send, title.ifBlank { "分享" }).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { (AndroidPlatformBridge.currentActivity() ?: context.androidContext).startActivity(chooser) }
}

actual suspend fun saveImageBytesToPhotos(context: PlatformContext, bytes: ByteArray): Result<Unit> =
    withContext(ioDispatcher) {
        runCatching {
            val fileName = "BiliCO_${System.currentTimeMillis()}.jpg"
            val resolver = context.androidContext.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/BiliCO")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建相册条目")
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("无法写入相册文件")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "BiliCO",
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { it.write(bytes) }
            }
            Unit
        }
    }

actual fun generateQrCodeBitmap(content: String, sizePx: Int): ImageBitmap? {
    if (content.isBlank() || sizePx <= 0) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1,
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }.asImageBitmap()
    }.getOrNull()
}

actual fun keepScreenOn(context: PlatformContext, enabled: Boolean) {
    runOnMain {
        val window = AndroidPlatformBridge.currentActivity()?.window ?: return@runOnMain
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

actual fun readScreenBrightness(): Float {
    val activity = AndroidPlatformBridge.currentActivity()
    val windowValue = activity?.window?.attributes?.screenBrightness ?: -1f
    if (windowValue in 0.01f..1f) return windowValue.coerceIn(0.02f, 1f)
    val ctx = activity ?: runCatching { AndroidPlatformBridge.requireAppContext() }.getOrNull() ?: return 0.5f
    val raw = runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
    return (raw / 255f).coerceIn(0.02f, 1f)
}

actual fun writeScreenBrightness(value: Float) {
    runOnMain {
        val window = AndroidPlatformBridge.currentActivity()?.window ?: return@runOnMain
        val target = if (value < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value.coerceIn(0.02f, 1f)
        if (window.attributes.screenBrightness == target) return@runOnMain
        window.attributes = window.attributes.apply { screenBrightness = target }
    }
}

actual fun readSystemVolume(): Float {
    val ctx = runCatching { AndroidPlatformBridge.requireAppContext() }.getOrNull() ?: return 0.5f
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.5f
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
    return (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
}

actual fun writeSystemVolume(value: Float) {
    val ctx = runCatching { AndroidPlatformBridge.requireAppContext() }.getOrNull() ?: return
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val target = (value.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
    if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != target) {
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
    }
}

private val SEAMLESS_ROTATION_VENDORS = setOf(
    "oppo",
    "oneplus",
    "realme",
    "vivo",
    "iqoo",
    "honor",
)

internal val isSeamlessRotationVendor: Boolean = run {
    val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
    val brand = Build.BRAND.orEmpty().lowercase()
    manufacturer in SEAMLESS_ROTATION_VENDORS || brand in SEAMLESS_ROTATION_VENDORS
}

actual val useNativeFullscreenRotation: Boolean = !isSeamlessRotationVendor

actual val platformRotatesFullscreenInPlace: Boolean = false

// 方向语义与 UIInterfaceOrientation / degreesToLandscapeOrientation 对齐：
// LandscapeRight (+90°) = 手机逆时针横屏（听筒在左，Android 标准 LANDSCAPE）；
// LandscapeLeft  (-90°) = 手机顺时针横屏（听筒在右，Android REVERSE_LANDSCAPE）。
actual fun setScreenOrientation(context: PlatformContext, orientation: PlatformOrientation) {
    runOnMain {
        val activity = AndroidPlatformBridge.currentActivity() ?: return@runOnMain
        activity.requestedOrientation = when (orientation) {
            PlatformOrientation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            PlatformOrientation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            PlatformOrientation.LandscapeRight -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            PlatformOrientation.LandscapeLeft -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            PlatformOrientation.Unspecified -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

internal actual fun predictUnspecifiedExitBehavior(
    context: PlatformContext,
    deviceSide: Int,
    sensorActive: Boolean,
): UnspecifiedExitBehavior {
    val activity = AndroidPlatformBridge.currentActivity() ?: return UnspecifiedExitBehavior.UNKNOWN
    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.rotation
    } else {
        @Suppress("DEPRECATION")
        activity.windowManager?.defaultDisplay?.rotation
    }
    val portraitNatural = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
    if (!portraitNatural) return UnspecifiedExitBehavior.STAY_LANDSCAPE
    val autoRotateOn = runCatching {
        Settings.System.getInt(activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    }.getOrDefault(false)
    if (!autoRotateOn) return UnspecifiedExitBehavior.RETURN_TO_PORTRAIT
    if (sensorActive) {
        return if (deviceSide == 0) {
            UnspecifiedExitBehavior.RETURN_TO_PORTRAIT
        } else {
            UnspecifiedExitBehavior.STAY_LANDSCAPE
        }
    }
    return UnspecifiedExitBehavior.UNKNOWN
}

actual fun currentWindowLandscapeOrientation(context: PlatformContext): PlatformOrientation? {
    val activity = AndroidPlatformBridge.currentActivity() ?: return null
    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.rotation
    } else {
        @Suppress("DEPRECATION")
        activity.windowManager?.defaultDisplay?.rotation
    }
    return when (rotation) {
        Surface.ROTATION_90 -> PlatformOrientation.LandscapeRight
        Surface.ROTATION_270 -> PlatformOrientation.LandscapeLeft
        else -> null
    }
}

internal actual fun isPlatformWindowLandscape(context: PlatformContext): Boolean {
    val decor = AndroidPlatformBridge.currentActivity()?.window?.decorView ?: return false
    return decor.width > 0 && decor.height > 0 && decor.width > decor.height
}

internal actual suspend fun awaitWindowLandscapeOrientation(
    context: PlatformContext,
    target: PlatformOrientation,
    timeoutMs: Long,
    onSettledImmediately: () -> Unit,
): Boolean {
    if (currentWindowLandscapeOrientation(context) == target) {
        onSettledImmediately()
        return true
    }
    val dm = context.androidContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    val targetDisplayId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        AndroidPlatformBridge.currentActivity()?.display?.displayId ?: Display.DEFAULT_DISPLAY
    } else {
        @Suppress("DEPRECATION")
        AndroidPlatformBridge.currentActivity()?.windowManager?.defaultDisplay?.displayId ?: Display.DEFAULT_DISPLAY
    }
    return withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            var finished = false
            var listener: DisplayManager.DisplayListener? = null
            val frameCheck = object : Runnable {
                override fun run() {
                    if (finished) return
                    if (currentWindowLandscapeOrientation(context) == target) {
                        finished = true
                        listener?.let { dm?.unregisterDisplayListener(it) }
                        onSettledImmediately()
                        if (cont.isActive) cont.resume(true)
                        return
                    }
                    mainHandler.postDelayed(this, 16L)
                }
            }
            if (dm != null) {
                val dl = object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) = Unit
                    override fun onDisplayRemoved(displayId: Int) = Unit
                    override fun onDisplayChanged(displayId: Int) {
                        if (displayId == targetDisplayId && !finished &&
                            currentWindowLandscapeOrientation(context) == target
                        ) {
                            finished = true
                            mainHandler.removeCallbacks(frameCheck)
                            dm.unregisterDisplayListener(this)
                            onSettledImmediately()
                            if (cont.isActive) cont.resume(true)
                        }
                    }
                }
                listener = dl
                dm.registerDisplayListener(dl, mainHandler)
            }
            mainHandler.post(frameCheck)
            cont.invokeOnCancellation {
                finished = true
                listener?.let { dm?.unregisterDisplayListener(it) }
                mainHandler.removeCallbacks(frameCheck)
            }
        }
    } ?: false
}

@SuppressLint("NewApi")
actual fun platformMaxScreenWidthDp(context: PlatformContext): Int {
    val ctx = context.androidContext
    val density = ctx.resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
    val shortSidePx = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = AndroidPlatformBridge.currentActivity()?.windowManager
                ?: ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val bounds = wm?.maximumWindowMetrics?.bounds
            if (bounds != null) minOf(bounds.width(), bounds.height()) else fallbackShortSidePx(ctx)
        } else {
            fallbackShortSidePx(ctx)
        }
    }.getOrElse { fallbackShortSidePx(ctx) }
    return (shortSidePx / density).toInt()
}

@Composable
actual fun rememberDuoWindowGeometry(): DuoWindowGeometry = DuoWindowGeometry()

private fun fallbackShortSidePx(context: Context): Int {
    val metrics = context.resources.displayMetrics
    return minOf(metrics.widthPixels, metrics.heightPixels)
}

actual fun setSystemBarsVisible(context: PlatformContext, visible: Boolean) {
    runOnMain {
        val window = AndroidPlatformBridge.currentActivity()?.window ?: return@runOnMain
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

actual fun setStatusBarDarkIcons(context: PlatformContext, darkIcons: Boolean?) {
    if (darkIcons == null) return
    runOnMain {
        val window = AndroidPlatformBridge.currentActivity()?.window ?: return@runOnMain
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = darkIcons
    }
}

actual fun currentAppVersionCode(context: PlatformContext): Long =
    runCatching {
        val pm = context.androidContext.packageManager
        val info = pm.getPackageInfo(context.androidContext.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }.getOrDefault(143L)

actual fun currentAppVersionName(context: PlatformContext): String =
    runCatching {
        val pm = context.androidContext.packageManager
        pm.getPackageInfo(context.androidContext.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "0.4.5-pre"

private val ChipTabCausticDark = Color(0x33FFFFFF)
private val ChipTabCausticBottomOffset = 4.299988.dp
private val ChipTabCausticSdfWidth = 9.22998.dp

private const val CHIP_TAB_CAUSTIC_AGSL = """
uniform float2 in_half;
uniform float in_corner;
uniform float in_bottom;
uniform float in_sdf;
uniform float4 in_color;
uniform float3 in_background;
float RBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}
half4 main(float2 pos) {
    float2 pos_optics = pos - in_half - float2(0.0, in_bottom * 0.5);
    float2 halfSizeOptics = in_half + float2(0.0, in_bottom * 0.5);
    float sdf = min(in_sdf, min(in_half.x, in_half.y));
    if (in_color.a <= 0.001 || sdf <= 0.0 || any(greaterThan(abs(pos_optics), halfSizeOptics))) {
        return half4(0.0);
    }
    halfSizeOptics = max(halfSizeOptics - sdf, float2(0.0));
    float cornerOptics = min(in_corner, min(halfSizeOptics.x, halfSizeOptics.y));
    float opticsSdf = RBox(pos_optics, halfSizeOptics, cornerOptics);
    float value = smoothstep(sdf, 0.0, opticsSdf);
    float fade = smoothstep(halfSizeOptics.y + sdf, -halfSizeOptics.y - sdf, -pos_optics.y);
    value *= fade > 0.0 ? pow(fade, 18.0) : 0.0;
    value = (value > 0.0 ? pow(value, 0.6) : 0.0) * 0.6 + 0.4 * value;
    float gray = clamp((dot(float3(0.299, 0.587, 0.114), in_background) - 0.45) * 0.6, 0.0, 1.0);
    float alpha = in_color.a * value * (1.0 - gray) * (1.0 - gray);
    return half4(in_color.rgb * alpha, alpha);
}
"""

@Composable
actual fun Modifier.chipTabCausticLight(): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val shader = remember { runCatching { RuntimeShader(CHIP_TAB_CAUSTIC_AGSL) }.getOrNull() }
        ?: return this
    val background = COUITheme.colorScheme.background
    return drawBehind {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        if (halfW <= 0f || halfH <= 0f) return@drawBehind
        val bottom = ChipTabCausticBottomOffset.toPx().toInt().toFloat()
        val sdf = ChipTabCausticSdfWidth.toPx().toInt().toFloat()
        val cornerPx = (size.minDimension / 2f) * 1.41421356f
        shader.setFloatUniform("in_half", halfW, halfH)
        shader.setFloatUniform("in_corner", cornerPx)
        shader.setFloatUniform("in_bottom", bottom)
        shader.setFloatUniform("in_sdf", sdf)
        shader.setFloatUniform(
            "in_color",
            ChipTabCausticDark.red,
            ChipTabCausticDark.green,
            ChipTabCausticDark.blue,
            ChipTabCausticDark.alpha,
        )
        shader.setFloatUniform("in_background", background.red, background.green, background.blue)
        drawRect(
            brush = ShaderBrush(shader),
            size = Size(size.width, size.height + bottom),
            blendMode = BlendMode.Plus,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun BiliWebView(
    url: String,
    initialCookies: Map<String, String>,
    userAgent: String,
    onCookiesChanged: (Map<String, String>) -> Unit,
    onUrlChanged: (String) -> Unit,
    onTitleChanged: (String) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val currentOnCookies by rememberUpdatedState(onCookiesChanged)
    val currentOnUrl by rememberUpdatedState(onUrlChanged)
    val currentOnTitle by rememberUpdatedState(onTitleChanged)
    val currentOnLoading by rememberUpdatedState(onLoadingChanged)

    AndroidView(
        factory = { ctx ->
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            initialCookies.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) {
                    cookieManager.setCookie(
                        "https://www.bilibili.com",
                        "$name=$value; Domain=.bilibili.com; Path=/",
                    )
                }
            }
            cookieManager.flush()

            WebView(ctx).apply {
                cookieManager.setAcceptThirdPartyCookies(this, true)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = userAgent
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) currentOnTitle(title)
                    }
                }
                webViewClient = object : WebViewClient() {
                    private fun syncCookies(pageUrl: String?) {
                        val targetUrl = pageUrl ?: "https://www.bilibili.com"
                        val raw = cookieManager.getCookie(targetUrl)
                            ?: cookieManager.getCookie("https://www.bilibili.com")
                            ?: return
                        val parsed = LinkedHashMap<String, String>()
                        raw.split(';').forEach { part ->
                            val idx = part.indexOf('=')
                            if (idx > 0) {
                                val k = part.substring(0, idx).trim()
                                val v = part.substring(idx + 1).trim()
                                if (k.isNotEmpty()) parsed[k] = v
                            }
                        }
                        if (parsed.isNotEmpty()) currentOnCookies(parsed)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean = false

                    override fun onPageStarted(
                        view: WebView?,
                        pageUrl: String?,
                        favicon: Bitmap?,
                    ) {
                        currentOnLoading(true)
                        pageUrl?.let(currentOnUrl)
                    }

                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                        currentOnLoading(false)
                        pageUrl?.let(currentOnUrl)
                        view?.title?.let(currentOnTitle)
                        syncCookies(pageUrl)
                    }
                }
                loadUrl(url)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.destroy()
        },
        modifier = modifier,
    )
}

private fun isAndroidSystemAutoRotateOn(context: Context): Boolean = runCatching {
    Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
}.getOrDefault(false)

private fun resolveAndroidDefaultAngleOffset(context: Context): Int {
    val activity = AndroidPlatformBridge.currentActivity() ?: return 0
    val config = activity.resources.configuration
    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.rotation
    } else {
        @Suppress("DEPRECATION")
        activity.windowManager?.defaultDisplay?.rotation
    } ?: return 0
    val defaultLandscape = ((rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180) &&
        config.orientation == Configuration.ORIENTATION_LANDSCAPE) ||
        ((rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) &&
            config.orientation == Configuration.ORIENTATION_PORTRAIT)
    return if (defaultLandscape) 270 else 0
}

@Composable
actual fun rememberDeviceOrientationReading(
    mode: Int,
    angleDegrees: Int,
    delayMs: Int,
): DeviceOrientationReading {
    val isTop = LocalRouteIsTop.current
    if (mode <= 0 || !isTop) return DeviceOrientationReading()
    val platformCtx = LocalPlatformContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clampedDegrees = angleDegrees.coerceIn(10, 90)
    val clampedDelayMs = delayMs.coerceIn(0, 1500).toLong()
    val delta = when (mode) {
        1 -> 15
        2 -> 25
        else -> 35
    }
    var reading by remember(mode, clampedDegrees, clampedDelayMs) { mutableStateOf(DeviceOrientationReading()) }
    DisposableEffect(platformCtx, lifecycleOwner, mode, clampedDegrees, clampedDelayMs) {
        val sm = platformCtx.androidContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose {}
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return@DisposableEffect onDispose {}
        val tanVal = tan(Math.toRadians(clampedDegrees.toDouble()))
        val tanAngle2 = tanVal * tanVal
        var mOrientation = -1
        var lastOrientation: DeviceSensorOrientation? = null
        var angleOffset = resolveAndroidDefaultAngleOffset(platformCtx.androidContext)
        var registered = false
        var sequence = 0L
        var pendingRunnable: Runnable? = null
        var pendingTarget: DeviceSensorOrientation? = null

        val cancelPending = {
            pendingRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRunnable = null
            pendingTarget = null
        }

        fun calculateSensorOrientation(rawAngle: Int): DeviceSensorOrientation? {
            if (rawAngle == -1) return null
            val adj = (rawAngle + angleOffset) % 360
            return when {
                adj <= delta || adj >= 360 - delta -> DeviceSensorOrientation.PortraitUp
                adj in (90 - delta)..(90 + delta) -> DeviceSensorOrientation.LandscapeLeft
                adj in (180 - delta)..(180 + delta) -> DeviceSensorOrientation.PortraitDown
                adj in (270 - delta)..(270 + delta) -> DeviceSensorOrientation.LandscapeRight
                else -> null
            }
        }

        fun commitOrientation(target: DeviceSensorOrientation) {
            lastOrientation = target
            sequence += 1L
            reading = DeviceOrientationReading(
                orientation = target,
                isSystemAutoRotate = isAndroidSystemAutoRotateOn(platformCtx.androidContext),
                sequence = sequence,
            )
        }

        fun handleOrientationAngle(rawAngle: Int) {
            val detected = calculateSensorOrientation(rawAngle)
            if (detected == null || detected == lastOrientation) {
                cancelPending()
                return
            }
            val prevOffset = angleOffset
            angleOffset = resolveAndroidDefaultAngleOffset(platformCtx.androidContext)
            if (prevOffset != angleOffset) {
                handleOrientationAngle(rawAngle)
                return
            }
            if (clampedDelayMs <= 0L) {
                cancelPending()
                commitOrientation(detected)
            } else if (pendingTarget != detected) {
                cancelPending()
                pendingTarget = detected
                val task = Runnable {
                    pendingRunnable = null
                    pendingTarget = null
                    commitOrientation(detected)
                }
                pendingRunnable = task
                mainHandler.postDelayed(task, clampedDelayMs)
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = -event.values[0]
                val y = -event.values[1]
                val z = -event.values[2]
                val magnitude = x * x + y * y
                val zSq = (z * z).toDouble()
                val aboveTilt = if (zSq > 0.0) {
                    (magnitude.toDouble() / zSq) >= tanAngle2
                } else {
                    magnitude > 0f
                }
                var deg = -1
                if (aboveTilt) {
                    val angle = Math.toDegrees(atan2(-y.toDouble(), x.toDouble()))
                    deg = 90 - angle.roundToInt()
                    while (deg >= 360) deg -= 360
                    while (deg < 0) deg += 360
                }
                if (deg != mOrientation) {
                    mOrientation = deg
                    handleOrientationAngle(deg)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        fun register() {
            if (registered) return
            mOrientation = -1
            lastOrientation = null
            angleOffset = resolveAndroidDefaultAngleOffset(platformCtx.androidContext)
            registered = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, mainHandler)
        }
        fun unregister() {
            if (!registered) return
            registered = false
            cancelPending()
            mOrientation = -1
            lastOrientation = null
            sm.unregisterListener(listener)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) register()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
    return reading
}

@Composable
actual fun rememberPhotoPicker(
    maxSelection: Int,
    onPicked: (List<PickedPhotoData>) -> Unit,
): () -> Unit {
    val platformCtx = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)

    fun readUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val picked = withContext(ioDispatcher) {
                val resolver = platformCtx.androidContext.contentResolver
                uris.mapIndexedNotNull { idx, uri ->
                    runCatching {
                        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                            ?.takeIf { it.isNotEmpty() } ?: return@runCatching null
                        val mime = resolver.getType(uri) ?: "image/jpeg"
                        var fileName = "image_$idx.jpg"
                        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    if (col >= 0) cursor.getString(col)?.takeIf { it.isNotBlank() }?.let { fileName = it }
                                }
                            }
                        PickedPhotoData(
                            id = "${randomUuid()}-$idx",
                            fileName = fileName,
                            mime = mime,
                            bytes = bytes,
                        )
                    }.getOrNull()
                }
            }
            if (picked.isNotEmpty()) currentOnPicked(picked)
        }
    }

    val singleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) readUris(listOf(uri))
    }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxSelection.coerceAtLeast(2)),
    ) { uris ->
        readUris(uris)
    }

    return {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (maxSelection <= 1) {
            singleLauncher.launch(request)
        } else {
            multiLauncher.launch(request)
        }
    }
}

actual fun coil3.Bitmap.toComposeImageBitmap(): ImageBitmap = this.asImageBitmap()
