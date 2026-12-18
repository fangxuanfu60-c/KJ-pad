package com.kejipad.app.ui

import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.components.KeJiAlertDialog
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kejipad.app.data.AppRepository
import com.kejipad.app.security.SecureTransport
import okhttp3.HttpUrl
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicReference
import com.kejipad.app.edu.QzEduHtmlParser
import com.kejipad.app.model.ExcelImportResult
import com.kejipad.app.ui.theme.KeJiPadTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

class EduWebImportActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppRepository.ensureInitialized(this)

        setContent {
            KeJiPadTheme {
                EduWebImportScreen(onClose = { finish() })
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EduWebImportScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slots by AppRepository.slots.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()

    // Do not persist captured pages or prefill a previous institution/session address.
    var urlInput by remember { mutableStateOf("") }
    var pageGeneration by remember { mutableIntStateOf(0) }
    var pageProgress by remember { mutableIntStateOf(100) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val acceptedOrigin = remember { AtomicReference<HttpUrl?>(null) }
    var importPreview by remember { mutableStateOf<ExcelImportResult?>(null) }
    var isFetching by remember { mutableStateOf(false) }
    var loggedInDetected by remember { mutableStateOf(false) }
    var hasAutoJumpedToTimetable by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            acceptedOrigin.set(null)
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    val quickEntries = remember { emptyList<Pair<String, String>>() }

    fun navigateTo(rawUrl: String) {
        val candidate = if (rawUrl.contains("://")) rawUrl else "https://$rawUrl"
        val site = SecureTransport.parseHttps(candidate)
        if (site == null) {
            Toast.makeText(context, "请输入有效的 HTTPS 教务网址", Toast.LENGTH_LONG).show()
            return
        }
        acceptedOrigin.set(site)
        hasAutoJumpedToTimetable = false
        urlInput = site.toString()
        webViewRef?.stopLoading()
        webViewRef?.loadUrl(site.toString())
    }

    fun fetchViaBackendEndpoint(targetTerm: String? = null) {
        val sourceView = webViewRef
        val generation = pageGeneration
        val sourcePage = sourceView?.url
        val timetableUrl = QzEduHtmlParser.deriveJsxsdTimetableUrl(sourcePage)
        if (sourceView == null || timetableUrl == null ||
            !SecureTransport.sameHttpsOrigin(acceptedOrigin.get(), SecureTransport.parseHttps(sourcePage))) {
            isFetching = false
            Toast.makeText(context, "请先打开并登录本校教务课表页，再抓取。", Toast.LENGTH_LONG).show()
            return
        }
        // The browser supplies only the cookies scoped to the actual school timetable URL.
        // Never combine cookies from the current route and a different target.
        val cookieHeader = CookieManager.getInstance().getCookie(timetableUrl).orEmpty()

        isFetching = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    QzEduHtmlParser.fetchTimetableHtmlWithCookies(
                        sourcePageUrl = sourcePage,
                        timetableUrl = timetableUrl,
                        cookieHeader = cookieHeader,
                        userAgent = DESKTOP_CHROME_UA,
                        targetTerm = targetTerm
                    ).mapCatching { html ->
                        QzEduHtmlParser.parseRawHtml(html, slots)
                    }
                }
                if (webViewRef !== sourceView || pageGeneration != generation) return@launch
                result.onSuccess { parsed ->
                    if (parsed.scheduledCourses.isNotEmpty() || parsed.availableTerms.isNotEmpty()) {
                        importPreview = parsed
                    } else {
                        Toast.makeText(context, parsed.diagnosticMessage, Toast.LENGTH_LONG).show()
                    }
                }.onFailure {
                    // Backend exceptions can contain the page address. Show only an actionable generic error.
                    Toast.makeText(context, "未取得课表。请在当前页确认登录后重试，或使用文件导入。", Toast.LENGTH_LONG).show()
                }
            } finally {
                isFetching = false
            }
        }
    }

    fun triggerOneClickCapture() {
        val wv = webViewRef
        if (wv == null) {
            Toast.makeText(context, "浏览器尚未就绪", Toast.LENGTH_SHORT).show()
            return
        }
        if (isFetching) return
        val generation = pageGeneration
        isFetching = true
        scope.launch {
            var handedOff = false
            try {
                val current = { webViewRef === wv && pageGeneration == generation }
                val domParsed = QzEduHtmlParser.captureStableDom(slots, isCurrentPage = current, evaluate = {
                    withTimeoutOrNull(700L) {
                        suspendCancellableCoroutine<String> { continuation ->
                            try {
                                wv.evaluateJavascript(QzEduHtmlParser.EXTRACT_JS) { value ->
                                    if (continuation.isActive) continuation.resume(value.orEmpty())
                                }
                            } catch (_: IllegalStateException) {
                                if (continuation.isActive) continuation.resume("")
                            }
                        }
                    }.orEmpty()
                }) ?: return@launch
                if (!current()) return@launch
                if (domParsed.scheduledCourses.isNotEmpty() || domParsed.availableTerms.isNotEmpty()) {
                    importPreview = domParsed
                } else {
                    fetchViaBackendEndpoint()
                    handedOff = true
                }
            } finally {
                if (!handedOff) isFetching = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        // 浏览器顶部地址栏
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "关闭") }
                    IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "后退")
                    }
                    IconButton(onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "前进")
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        label = { Text("学校教务系统网址") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateTo(urlInput.trim()) }),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    Button(
                        onClick = { navigateTo(urlInput.trim()) },
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("前往") }
                }

                // 直达轻量化课表页按钮（兼容任意强智教务 /jsxsd/ 站点）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "请输入本校强智教务或 WebVPN 网址并登录后抓取：",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    quickEntries.forEach { (label, targetUrl) ->
                        OutlinedButton(
                            onClick = {
                                hasAutoJumpedToTimetable = false
                                navigateTo(targetUrl)
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Button(
                        onClick = {
                            val direct = QzEduHtmlParser.deriveJsxsdTimetableUrl(webViewRef?.url ?: urlInput)
                            if (direct != null) {
                                navigateTo(direct)
                            } else {
                                Toast.makeText(context, "请先打开含 /jsxsd/ 的学校教务页面再点直达", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = keJiColors.success,
                            contentColor = keJiColors.onSuccess
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("直达课表页 (秒开)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Surface(
                    color = if (loggedInDetected) {
                        keJiColors.success.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (loggedInDetected) {
                            "已打开教务课表入口。确认登录后点「一键抓取课表」，导入前会显示预览。"
                        } else {
                            "请在本校教务网页完成登录，再打开个人课表并抓取。应用不会记住本次访问网址。"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (loggedInDetected) keJiColors.success.onTint(0.14f) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }

                if (pageProgress in 1..99 || isFetching) {
                    if (isFetching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
                    } else {
                        LinearProgressIndicator(
                            progress = { pageProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        // 必须显式设置 MATCH_PARENT，防止 Compose 测量导致强智 height:100% iframe 主页塌陷成 0px 白屏
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        this.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            userAgentString = DESKTOP_CHROME_UA
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }

                        }
                        webViewClient = object : WebViewClient() {
                            private fun handlePotentialPostLogin(view: WebView?, url: String?) {
                                if (url.isNullOrBlank()) return
                                urlInput = url
                                if (url.contains("xskb_list.do", ignoreCase = true)) {
                                    loggedInDetected = true
                                } else if (QzEduHtmlParser.isPostLoginFrameworkUrl(url)) {
                                    loggedInDetected = true
                                    CookieManager.getInstance().flush()
                                    if (!hasAutoJumpedToTimetable) {
                                        hasAutoJumpedToTimetable = true
                                        val directUrl = QzEduHtmlParser.deriveJsxsdTimetableUrl(url)
                                        if (directUrl != null) {
                                            Toast.makeText(
                                                context,
                                                "登录成功！正在自动跳过慢框架，直达课表页...",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            view?.stopLoading()
                                            view?.loadUrl(directUrl)
                                        }
                                    }
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = SecureTransport.parseHttps(request?.url?.toString())
                                val allowed = SecureTransport.sameHttpsOrigin(acceptedOrigin.get(), target)
                                if (!allowed && request?.isForMainFrame == true) {
                                    Toast.makeText(context, "已阻止跨站或非 HTTPS 跳转，请核对学校官方入口。", Toast.LENGTH_LONG).show()
                                }
                                return !allowed
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val target = SecureTransport.parseHttps(request?.url?.toString())
                                if (SecureTransport.sameHttpsOrigin(acceptedOrigin.get(), target)) return null
                                return WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                                    emptyMap(), ByteArrayInputStream(byteArrayOf()))
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url == "about:blank") return
                                if (!SecureTransport.sameHttpsOrigin(acceptedOrigin.get(), SecureTransport.parseHttps(url))) {
                                    view?.stopLoading()
                                    return
                                }
                                pageGeneration++
                                importPreview = null
                                loggedInDetected = false
                                handlePotentialPostLogin(view, url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!SecureTransport.sameHttpsOrigin(acceptedOrigin.get(), SecureTransport.parseHttps(url))) return
                                CookieManager.getInstance().flush()
                                handlePotentialPostLogin(view, url)
                            }

                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                handler?.cancel()
                                val reason = when (error?.primaryError) {
                                    SslError.SSL_EXPIRED -> "证书已过期"
                                    SslError.SSL_IDMISMATCH -> "证书与访问域名不匹配"
                                    SslError.SSL_NOTYETVALID -> "证书尚未生效"
                                    else -> "证书未通过系统验证"
                                }
                                Toast.makeText(context, "连接已取消：$reason。请使用学校提供的有效 HTTPS 入口。", Toast.LENGTH_LONG).show()
                            }
                        }
                        loadUrl("about:blank")
                        webViewRef = this
                    }
                }
            )

            ExtendedFloatingActionButton(
                onClick = { triggerOneClickCapture() },
                icon = {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null)
                    }
                },
                text = {
                    Text(
                        text = if (isFetching) "正在读取课表…" else "一键抓取课表",
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(22.dp)
            )
        }
    }

    importPreview?.let { res ->
        var importMonday by remember(res) { mutableStateOf("") }
        var newSemName by remember(res) {
            mutableStateOf(res.detectedSemesterName?.let { "学期 $it" } ?: "教务导入学期")
        }
        KeJiAlertDialog(
            onDismissRequest = { if (!isFetching) importPreview = null },
            title = { Text("教务课表抓取预览", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = res.diagnosticMessage,
                        color = if (res.scheduledCourses.isNotEmpty()) keJiColors.success else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (res.availableTerms.isNotEmpty()) {
                        Text(
                            text = "快速切换教务学年学期重新抓取：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            res.availableTerms.take(8).forEach { termCode ->
                                FilterChip(
                                    selected = termCode == res.detectedSemesterName,
                                    enabled = !isFetching,
                                    onClick = { fetchViaBackendEndpoint(targetTerm = termCode) },
                                    label = { Text(termCode) }
                                )
                            }
                        }
                    }

                    res.scheduledCourses.take(10).forEach { c ->
                        Text(
                            text = "• 周${c.dayOfWeek + 1} 第${c.startNode}-${c.startNode + c.step - 1}节 (${c.startTime}-${c.endTime}) ${c.name} [${c.weeksText}] @${c.room}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (res.scheduledCourses.size > 10) {
                        Text(
                            text = "……共 ${res.scheduledCourses.size} 条课程记录",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (res.unscheduledCourses.isNotEmpty()) {
                        Text(
                            text = "另检测到 ${res.unscheduledCourses.size} 门无排课/实践课程",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (res.scheduledCourses.isNotEmpty()) {
                        OutlinedTextField(
                            value = newSemName,
                            onValueChange = { newSemName = it },
                            label = { Text("若“新建学期导入”，请输入学期名") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(KeJiRadius.Card)
                        )
                        ImportWeekButton(importMonday) { importMonday = it }
                    }
                }
            },
            confirmButton = {
                if (res.scheduledCourses.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = !isFetching,
                            onClick = {
                                AppRepository.importIntoSemester(context, res, createNewSemesterName = null)
                                importPreview = null
                                Toast.makeText(context, "已导入到「${activeSemester.name}」", Toast.LENGTH_SHORT).show()
                                onClose()
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) { Text("导入当前学期") }

                        Button(
                            enabled = importMonday.isNotBlank() && newSemName.isNotBlank() && !isFetching,
                            onClick = {
                                AppRepository.importIntoSemester(context, res, createNewSemesterName = newSemName, newSemesterStart = importMonday)
                                importPreview = null
                                Toast.makeText(context, "已新建「$newSemName」并完成导入", Toast.LENGTH_SHORT).show()
                                onClose()
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) { Text("新建学期导入") }
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !isFetching, onClick = { importPreview = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("关闭") }
            }
        )
    }

}
