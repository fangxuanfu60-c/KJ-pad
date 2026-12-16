package com.kejipad.app.ui

import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.components.KeJiAlertDialog
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import com.kejipad.app.edu.EduTlsTrustManager
import com.kejipad.app.edu.QzEduHtmlParser
import com.kejipad.app.model.ExcelImportResult
import com.kejipad.app.ui.theme.KeJiPadTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

private data class PendingSslChallenge(
    val host: String,
    val subject: String,
    val issuer: String,
    val reason: String,
    val handler: SslErrorHandler
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EduWebImportScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppRepository.settings.collectAsState()
    val slots by AppRepository.slots.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()

    var urlInput by remember {
        val savedUrl = settings.lastEduUrl.trim()
        val initialUrl = if (savedUrl.contains("jwgl.hainanu.edu.cn", ignoreCase = true)) {
            ""
        } else {
            savedUrl
        }
        mutableStateOf(initialUrl)
    }
    var pageProgress by remember { mutableIntStateOf(100) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val activeTempWebViews = remember { mutableListOf<WebView>() }
    var importPreview by remember { mutableStateOf<ExcelImportResult?>(null) }
    var isFetching by remember { mutableStateOf(false) }
    var loggedInDetected by remember { mutableStateOf(false) }
    var hasAutoJumpedToTimetable by remember { mutableStateOf(false) }
    var sessionTrustedHosts by remember { mutableStateOf(emptySet<String>()) }
    var pendingSslChallenge by remember { mutableStateOf<PendingSslChallenge?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { pendingSslChallenge?.handler?.cancel() }
            pendingSslChallenge = null
            activeTempWebViews.forEach { tv ->
                runCatching {
                    tv.stopLoading()
                    tv.destroy()
                }
            }
            activeTempWebViews.clear()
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
        val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        urlInput = normalized
        AppRepository.updateSettings(context, settings.copy(lastEduUrl = normalized), reschedule = false)
        webViewRef?.loadUrl(normalized)
    }

    fun collectCookiesFor(currentUrl: String, timetableUrl: String): String {
        val cm = CookieManager.getInstance()
        cm.flush()
        val parts = linkedSetOf<String>()
        listOf(timetableUrl, currentUrl).forEach { u ->
            cm.getCookie(u)?.split(";")?.map { it.trim() }?.filter { it.isNotBlank() }?.forEach {
                parts.add(it)
            }
        }
        return parts.joinToString("; ")
    }

    /**
     * 后台直拉强智 /jsxsd/xskb/xskb_list.do，无视 xsMainV.htmlx 白屏/慢渲染，1~2 秒直接解析课表。
     */
    fun fetchViaBackendEndpoint(targetTerm: String? = null) {
        val currentUrl = webViewRef?.url?.ifBlank { urlInput } ?: urlInput
        val timetableUrl = QzEduHtmlParser.deriveJsxsdTimetableUrl(currentUrl)
            ?: QzEduHtmlParser.deriveJsxsdTimetableUrl(urlInput)
            ?: "https://jxgl.hainanu.edu.cn/jsxsd/xskb/xskb_list.do"
        val cookieHeader = collectCookiesFor(currentUrl, timetableUrl)

        isFetching = true
        scope.launch {
            val trusted = settings.trustedEduHosts + sessionTrustedHosts
            val result = withContext(Dispatchers.IO) {
                QzEduHtmlParser.fetchTimetableHtmlWithCookies(
                    timetableUrl = timetableUrl,
                    cookieHeader = cookieHeader,
                    userAgent = DESKTOP_CHROME_UA,
                    targetTerm = targetTerm,
                    trustedHosts = trusted
                ).map { html ->
                    QzEduHtmlParser.parseRawHtml(html, slots)
                }
            }
            isFetching = false
            result.onSuccess { parsed ->
                if (parsed.scheduledCourses.isNotEmpty() || parsed.availableTerms.isNotEmpty()) {
                    importPreview = parsed
                } else {
                    Toast.makeText(context, parsed.diagnosticMessage, Toast.LENGTH_LONG).show()
                }
            }.onFailure { err ->
                Toast.makeText(context, "后台直拉课表失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * 双引擎一键抓取：先瞬间扫描当前页 DOM；若未发现课表（例如卡在 xsMainV.htmlx），自动转后台直拉 xskb_list.do。
     */
    fun triggerOneClickCapture() {
        val wv = webViewRef
        if (wv == null) {
            Toast.makeText(context, "浏览器尚未就绪", Toast.LENGTH_SHORT).show()
            return
        }
        if (isFetching) return
        isFetching = true
        CookieManager.getInstance().flush()
        wv.evaluateJavascript(QzEduHtmlParser.EXTRACT_JS) { evalRes ->
            val domParsed = QzEduHtmlParser.parseExtractedJson(evalRes ?: "", slots)
            if (domParsed.scheduledCourses.isNotEmpty()) {
                isFetching = false
                importPreview = domParsed
            } else {
                // DOM 中未检测到课表时，直接携带当前 WebView 的登录态 Cookie 后台直拉 xskb_list.do
                fetchViaBackendEndpoint(targetTerm = null)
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
                            "已检测到教务登录态！已自动跳过卡顿主框架直达课表页，直接点击右下角【一键抓取课表】即可秒速导入（无需等待首页加载）"
                        } else {
                            "提示：输入学号密码登录后会自动直达轻量课表页；即使页面白屏或未加载完，登录后直接点右下角【一键抓取课表】也可后台秒抓"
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
                        val mainWebView = this
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        this.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = true
                            allowContentAccess = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            setSupportMultipleWindows(true)
                            javaScriptCanOpenWindowsAutomatically = true
                            // 放行 https 页面内的 http 静态脚本与 iframe，彻底避免强智框架资源被拦白屏
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            userAgentString = DESKTOP_CHROME_UA
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                // 仅拦截用户主动点击的新窗口链接（如办事大厅图标），不干扰页面后台脚本
                                if (!isUserGesture) return false
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val tempWebView = WebView(ctx)
                                activeTempWebViews.add(tempWebView)
                                tempWebView.webViewClient = object : WebViewClient() {
                                    private var forwarded = false

                                    private fun forwardToMain(target: String?) {
                                        if (forwarded || target.isNullOrBlank() || target == "about:blank") return
                                        forwarded = true
                                        urlInput = target
                                        mainWebView.loadUrl(target)
                                        activeTempWebViews.remove(tempWebView)
                                        tempWebView.stopLoading()
                                        tempWebView.destroy()
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        v: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        forwardToMain(request?.url?.toString())
                                        return true
                                    }

                                    override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                                        forwardToMain(url)
                                    }
                                }
                                transport.webView = tempWebView
                                resultMsg.sendToTarget()
                                return true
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
                                val target = request?.url?.toString().orEmpty()
                                // 放行 http/https/javascript，避免误拦教务系统脚本链接
                                return !(target.startsWith("http://") ||
                                    target.startsWith("https://") ||
                                    target.startsWith("javascript:"))
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                handlePotentialPostLogin(view, url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                CookieManager.getInstance().flush()
                                handlePotentialPostLogin(view, url)
                            }

                            @SuppressLint("WebViewClientOnReceivedSslError")
                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                if (handler == null) return
                                val host = EduTlsTrustManager.extractHost(error?.url ?: urlInput)
                                val combinedTrusted = settings.trustedEduHosts + sessionTrustedHosts
                                if (host.isNotBlank() && EduTlsTrustManager.isHostTrusted(host, combinedTrusted)) {
                                    handler.proceed()
                                    return
                                }
                                val cert = error?.certificate
                                val reason = when (error?.primaryError) {
                                    SslError.SSL_UNTRUSTED -> "证书颁发机构未被系统默认信任（常见于校内自签证书）"
                                    SslError.SSL_EXPIRED -> "服务器 HTTPS 证书已过期"
                                    SslError.SSL_IDMISMATCH -> "证书绑定域名与当前访问地址不一致"
                                    SslError.SSL_NOTYETVALID -> "证书生效时间尚未开始"
                                    else -> "HTTPS 证书校验未通过"
                                }
                                pendingSslChallenge?.handler?.cancel()
                                pendingSslChallenge = PendingSslChallenge(
                                    host = host.ifBlank { urlInput },
                                    subject = cert?.issuedTo?.cName.orEmpty().ifBlank { host },
                                    issuer = cert?.issuedBy?.cName.orEmpty().ifBlank { "未知签发机构" },
                                    reason = reason,
                                    handler = handler
                                )
                            }
                        }
                        if (urlInput.isNotBlank()) loadUrl(urlInput) else loadUrl("about:blank")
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
                        text = if (isFetching) "正在秒抓课表..." else "一键抓取课表",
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

    pendingSslChallenge?.let { ch ->
        KeJiAlertDialog(
            onDismissRequest = {
                ch.handler.cancel()
                pendingSslChallenge = null
            },
            title = { Text("校园 HTTPS 证书信任确认", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "访问域名：${ch.host}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("异常原因：${ch.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Text("证书主体：${ch.subject}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("签发机构：${ch.issuer}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "若确定为海南大学教务或校园 WebVPN 站点，可选择信任该域名（其余公网请求仍严格校验系统证书）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        sessionTrustedHosts = sessionTrustedHosts + ch.host
                        ch.handler.proceed()
                        pendingSslChallenge = null
                    }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("仅本次信任") }
                    Button(onClick = {
                        sessionTrustedHosts = sessionTrustedHosts + ch.host
                        AppRepository.updateSettings(
                            context,
                            settings.copy(trustedEduHosts = settings.trustedEduHosts + ch.host),
                            reschedule = false
                        )
                        ch.handler.proceed()
                        pendingSslChallenge = null
                        Toast.makeText(context, "已永久信任域名：${ch.host}", Toast.LENGTH_SHORT).show()
                    }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("永久信任此域名") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    ch.handler.cancel()
                    pendingSslChallenge = null
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消加载") }
            }
        )
    }
}
