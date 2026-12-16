package com.kejipad.app.ui

import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kejipad.app.ui.components.GeoGebraCommandHelper
import com.kejipad.app.ui.components.GeoGebraOfflineManager
import com.kejipad.app.ui.theme.KeJiPadTheme
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * 独立宿主 Activity 承载 GeoGebra 数学实验室：
 * 直接使用原生 FrameLayout + MATCH_PARENT WebView 挂载，规避 Compose Dialog 子窗口对 Chromium Canvas/WebGL 的合成白屏问题。
 */
class GeoGebraLabActivity : ComponentActivity() {

    companion object {
        private const val TAG = "GeoGebraWebView"
        private const val EXTRA_COMMANDS = "extra_commands"
        private const val EXTRA_MODE = "extra_mode"

        fun launch(context: Context, initialCommands: List<String>, initialMode: String = "graphing") {
            val intent = Intent(context, GeoGebraLabActivity::class.java).apply {
                putStringArrayListExtra(EXTRA_COMMANDS, ArrayList(initialCommands))
                putExtra(EXTRA_MODE, initialMode)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }

    private var webContainer: FrameLayout? = null
    private var webView: WebView? = null
    private var overlayView: ComposeView? = null

    private var appMode by mutableStateOf("graphing")
    private var useOffline by mutableStateOf(true)
    private var engineReady by mutableStateOf(false)
    private var loadError by mutableStateOf<String?>(null)
    private var initialInjected by mutableStateOf(false)
    private var reloadSeq by mutableIntStateOf(0)
    private var commandDraft by mutableStateOf("r = 1 - cos(theta)")
    private var executedList by mutableStateOf(listOf("r = 1 - cos(theta)"))

    private var downloadingOffline by mutableStateOf(false)
    private var downloadProgress by mutableFloatStateOf(0f)
    private var downloadMsg by mutableStateOf("")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initCmds = intent?.getStringArrayListExtra(EXTRA_COMMANDS)
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val initMode = intent?.getStringExtra(EXTRA_MODE)?.trim().orEmpty().ifBlank { "graphing" }
        appMode = initMode
        useOffline = GeoGebraOfflineManager.isOfflineReady(this)
        commandDraft = initCmds.firstOrNull() ?: "r = 1 - cos(theta)"
        executedList = initCmds.ifEmpty { listOf("r = 1 - cos(theta)") }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.WHITE)
        }

        val topBar = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setContent {
                KeJiPadTheme {
                    val scope = rememberCoroutineScope()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Functions, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "GeoGebra 数学实验室",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (useOffline) keJiColors.success.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (useOffline) "内置离线内核" else "在线内核",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (useOffline) keJiColors.success.onTint(0.12f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf("graphing" to "2D函数/极坐标", "3d" to "3D空间曲面", "classic" to "经典全能").forEach { (id, lbl) ->
                                    val active = appMode == id
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Control),
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.clickable {
                                            if (appMode != id) {
                                                appMode = id
                                                reloadGeoGebraPage()
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                if (!useOffline) {
                                    OutlinedButton(
                                        onClick = {
                                            if (downloadingOffline) return@OutlinedButton
                                            downloadingOffline = true
                                            scope.launch {
                                                val res = GeoGebraOfflineManager.downloadAndInstallOfflineBundle(this@GeoGebraLabActivity) { p, msg ->
                                                    downloadProgress = p
                                                    downloadMsg = msg
                                                }
                                                downloadingOffline = false
                                                res.onSuccess {
                                                    useOffline = true
                                                    reloadGeoGebraPage()
                                                    Toast.makeText(this@GeoGebraLabActivity, "GeoGebra 离线引擎安装完成", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(this@GeoGebraLabActivity, "离线包安装失败：${err.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        enabled = !downloadingOffline,
                                        shape = RoundedCornerShape(KeJiRadius.Control)
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (downloadingOffline) "下载中…" else "离线包", style = MaterialTheme.typography.labelSmall)
                                    }
                                }

                                IconButton(onClick = {
                                    webView?.evaluateJavascript("clearBoard();", null)
                                    executedList = emptyList()
                                }) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = "清空画板")
                                }
                                IconButton(
                                    onClick = { finish() },
                                    modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "关闭")
                                }
                            }
                        }
                        if (downloadingOffline) {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                                Text(downloadMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        val container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setBackgroundColor(android.graphics.Color.WHITE)
        }
        webContainer = container

        val overlay = ComposeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setContent {
                KeJiPadTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!engineReady && loadError == null) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                tonalElevation = 0.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("正在初始化 GeoGebra 交互图板…", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        loadError?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.align(Alignment.Center).padding(20.dp)
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        overlayView = overlay

        val bottomBar = ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setContent {
                KeJiPadTheme {
                    val focusManager = LocalFocusManager.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "心脏线" to listOf("r = 1 - cos(theta)"),
                                    "参数滑块" to listOf("k = Slider(0, 3, 0.1)", "r = k * (1 - cos(theta))"),
                                    "隐函数椭圆" to listOf("x^2/4 + y^2/9 = 1"),
                                    "积分阴影区域" to listOf("y >= x^2 && y <= 2*x"),
                                    "3D马鞍面" to listOf("z = x^2 - y^2")
                                ).forEach { (lbl, presetCmds) ->
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Control),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.clickable {
                                            commandDraft = presetCmds.last()
                                            if (lbl == "3D马鞍面" && appMode != "3d") {
                                                appMode = "3d"
                                                executedList = presetCmds
                                                reloadGeoGebraPage()
                                            } else {
                                                executedList = (executedList + presetCmds).distinct()
                                                pushCommandsToWebView(presetCmds)
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            val submitCommand: () -> Unit = {
                                val c = commandDraft.trim()
                                if (c.isNotBlank()) {
                                    focusManager.clearFocus()
                                    if (appMode == "graphing" && GeoGebraCommandHelper.is3dCommand(c)) {
                                        appMode = "3d"
                                        executedList = (executedList + c).distinct()
                                        reloadGeoGebraPage()
                                    } else {
                                        executedList = (executedList + c).distinct()
                                        pushCommandsToWebView(listOf(c))
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = commandDraft,
                                    onValueChange = { commandDraft = it },
                                    placeholder = { Text("输入公式或指令，如：x^2+y^2=4、y>x^2 && y<2x、z=x^2-y^2", style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { submitCommand() }),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(KeJiRadius.Card)
                                )
                                Button(
                                    onClick = submitCommand,
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("绘制")
                                }
                            }
                        }
                    }
                }
            }
        }

        root.addView(topBar)
        root.addView(container)
        root.addView(bottomBar)
        setContentView(root)

        attachFreshWebView()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun attachFreshWebView() {
        val container = webContainer ?: return
        webView?.let { old ->
            container.removeView(old)
            runCatching {
                old.stopLoading()
                old.destroy()
            }
        }
        container.removeAllViews()

        val wv = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.WHITE)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            addJavascriptInterface(object {
                @JavascriptInterface
                fun onReady() {
                    Log.d(TAG, "Activity Bridge onReady! executedList=$executedList")
                    post {
                        engineReady = true
                        loadError = null
                        updateOverlayVisibility()
                        if (!initialInjected) {
                            initialInjected = true
                            pushCommandsToWebView(executedList)
                        }
                    }
                }

                @JavascriptInterface
                fun onCommandResult(ok: Boolean, cmd: String) {
                    Log.d(TAG, "Activity Bridge onCommandResult ok=$ok cmd=$cmd")
                    if (!ok) {
                        post {
                            Toast.makeText(
                                this@GeoGebraLabActivity,
                                "指令未识别：$cmd（可点右上角切换「经典全能」或检查括号）",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }

                @JavascriptInterface
                fun onError(msg: String) {
                    post {
                        loadError = msg
                        updateOverlayVisibility()
                    }
                }
            }, "KeJiBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null) {
                        Log.d(TAG, "${consoleMessage.messageLevel()}: ${consoleMessage.message()}")
                    }
                    return super.onConsoleMessage(consoleMessage)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val urlStr = request?.url?.toString().orEmpty()
                    val resp = GeoGebraOfflineManager.resolveVirtualHostRequest(this@GeoGebraLabActivity, urlStr)
                    if (resp == null) {
                        Log.w(TAG, "UNINTERCEPTED_REQ: $urlStr")
                        if (useOffline && (urlStr.startsWith("http://") || urlStr.startsWith("https://"))) {
                            return WebResourceResponse(
                                "text/plain",
                                "UTF-8",
                                204,
                                "Blocked Offline External Request",
                                mapOf("Access-Control-Allow-Origin" to "*"),
                                ByteArray(0).inputStream()
                            )
                        }
                    }
                    return resp
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    Log.d(TAG, "Activity onPageFinished: $url viewSize=${view?.width}x${view?.height}")
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    Log.e(TAG, "Activity onReceivedError url=${request?.url} code=${error?.errorCode} desc=${error?.description}")
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    Log.w(TAG, "Activity WebView renderer gone: didCrash=${detail?.didCrash()}")
                    post {
                        engineReady = false
                        initialInjected = false
                        updateOverlayVisibility()
                        attachFreshWebView()
                    }
                    return true
                }
            }
        }
        webView = wv
        container.addView(wv)
        overlayView?.let { ov ->
            container.addView(ov)
        }
        updateOverlayVisibility()
        loadCurrentGeoGebraPage()
    }

    private fun updateOverlayVisibility() {
        overlayView?.visibility = if (!engineReady || loadError != null) View.VISIBLE else View.GONE
    }

    private fun reloadGeoGebraPage() {
        engineReady = false
        initialInjected = false
        loadError = null
        reloadSeq++
        updateOverlayVisibility()
        loadCurrentGeoGebraPage()
    }

    private fun loadCurrentGeoGebraPage() {
        val wv = webView ?: return
        if (useOffline) {
            wv.loadUrl(GeoGebraOfflineManager.hostUrl(appMode, reloadSeq))
        } else {
            val hostHtml = GeoGebraOfflineManager.buildHostHtml(appMode, false)
            wv.loadDataWithBaseURL("https://www.geogebra.org/", hostHtml, "text/html", "utf-8", null)
        }
    }

    private fun pushCommandsToWebView(cmds: List<String>) {
        if (cmds.isEmpty()) return
        val jsonArr = JSONArray().apply {
            cmds.map { GeoGebraCommandHelper.toExecutableGgbCommand(it) }
                .filter { it.isNotBlank() }
                .forEach { put(it) }
        }
        if (jsonArr.length() == 0) return
        webView?.evaluateJavascript("runCmds($jsonArr);", null)
    }

    override fun onDestroy() {
        webView?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.destroy()
            }
        }
        webView = null
        webContainer = null
        overlayView = null
        super.onDestroy()
    }
}
