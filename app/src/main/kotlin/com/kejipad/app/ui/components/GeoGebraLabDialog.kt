package com.kejipad.app.ui.components

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

object GeoGebraOfflineManager {

    const val OFFICIAL_BUNDLE_URL = "https://download.geogebra.org/package/geogebra-math-apps-bundle"
    private const val ASSET_ROOT = "geogebra"
    private const val DIR_NAME = "geogebra_html5"
    private const val VIRTUAL_HOST = "local-ggb.kejipad.app"

    fun getRootDir(context: Context): File = File(context.filesDir, DIR_NAME)

    fun isBundledAssetReady(context: Context): Boolean = runCatching {
        context.assets.open("$ASSET_ROOT/deployggb.js").use { }
        context.assets.open("$ASSET_ROOT/HTML5/5.0/web3d/web3d.nocache.js").use { }
        true
    }.getOrDefault(false)

    fun resolveDeployScriptFile(context: Context): File? {
        val root = getRootDir(context)
        if (!root.exists()) return null
        return root.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.name.equals("deployggb.js", ignoreCase = true) }
    }

    fun resolveWeb3dCodebaseDir(context: Context): File? {
        val root = getRootDir(context)
        if (!root.exists()) return null
        return root.walkTopDown()
            .maxDepth(5)
            .firstOrNull { it.isFile && it.name.equals("web3d.nocache.js", ignoreCase = true) }
            ?.parentFile
    }

    fun isOfflineReady(context: Context): Boolean =
        isBundledAssetReady(context) ||
            (resolveDeployScriptFile(context) != null && resolveWeb3dCodebaseDir(context) != null)

    fun bundleSizeMb(context: Context): Float {
        val root = getRootDir(context)
        if (!root.exists()) return 0f
        val bytes = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return bytes / (1024f * 1024f)
    }

    fun deleteOfflineBundle(context: Context) {
        runCatching { getRootDir(context).deleteRecursively() }
    }

    suspend fun downloadAndInstallOfflineBundle(
        context: Context,
        bundleUrl: String = OFFICIAL_BUNDLE_URL,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            val req = Request.Builder().url(bundleUrl).get().build()
            val targetRoot = getRootDir(context)
            val staging = File(context.cacheDir, "ggb_bundle_staging").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            val zipFile = File(context.cacheDir, "ggb_bundle.zip")
            try {
                onProgress(0.05f, "正在连接 GeoGebra 官方镜像…")
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
                    val body = resp.body ?: error("响应体为空")
                    val total = body.contentLength()
                    body.byteStream().use { inp ->
                        FileOutputStream(zipFile).use { fos ->
                            val buf = ByteArray(16 * 1024)
                            var downloaded = 0L
                            while (true) {
                                val r = inp.read(buf)
                                if (r < 0) break
                                fos.write(buf, 0, r)
                                downloaded += r
                                val pct = if (total > 0L) {
                                    0.05f + 0.60f * (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0.35f
                                }
                                onProgress(
                                    pct,
                                    String.format(Locale.US, "下载离线数学包 %.1f MB…", downloaded / (1024f * 1024f))
                                )
                            }
                        }
                    }
                }
                onProgress(0.70f, "正在解压离线数学引擎到私有存储…")
                val canonicalStage = staging.canonicalPath + File.separator
                ZipInputStream(FileInputStream(zipFile)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(staging, entry.name)
                        if (!outFile.canonicalPath.startsWith(canonicalStage)) {
                            error("压缩包包含非法路径：${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                if (targetRoot.exists()) targetRoot.deleteRecursively()
                if (!staging.renameTo(targetRoot)) {
                    staging.copyRecursively(targetRoot, overwrite = true)
                    staging.deleteRecursively()
                }
                if (!isOfflineReady(context)) {
                    error("解压完成但未检测到完整 deployggb.js / web3d 内核")
                }
                onProgress(1f, "GeoGebra 离线数学内核已就绪")
                targetRoot
            } finally {
                runCatching { zipFile.delete() }
            }
        }
    }

    private const val HOST_PATH = "__host.html"

    fun hostUrl(appMode: String, reloadKey: Int): String =
        "https://$VIRTUAL_HOST/$HOST_PATH?mode=$appMode&v=$reloadKey"

    internal fun resolveVirtualHostRequest(context: Context, urlStr: String): WebResourceResponse? {
        val uri = runCatching { android.net.Uri.parse(urlStr) }.getOrNull() ?: return null
        if (!uri.host.equals(VIRTUAL_HOST, ignoreCase = true)) return null
        val rawPath = uri.path.orEmpty().removePrefix("/")
        val headers = mapOf("Access-Control-Allow-Origin" to "*")
        if (rawPath == HOST_PATH) {
            val mode = uri.getQueryParameter("mode").orEmpty().ifBlank { "graphing" }
            val htmlBytes = buildHostHtml(mode, true).toByteArray(Charsets.UTF_8)
            return WebResourceResponse("text/html", "UTF-8", 200, "OK", headers, htmlBytes.inputStream())
        }
        if (rawPath == "favicon.ico") {
            return WebResourceResponse("text/plain", "UTF-8", 204, "No Content", headers, ByteArray(0).inputStream())
        }
        if (rawPath.isBlank() || rawPath.split('/').any { it == ".." || it.isBlank() }) return null
        val normalizedRel = when {
            rawPath.startsWith("web3d/") -> "HTML5/5.0/$rawPath"
            rawPath.startsWith("css/") -> "HTML5/5.0/$rawPath"
            else -> rawPath
        }
        val ext = normalizedRel.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = when (ext) {
            "js", "mjs" -> "application/javascript"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "wasm" -> "application/wasm"
            "json" -> "application/json"
            "txt" -> "text/plain"
            "png" -> "image/png"
            "svg" -> "image/svg+xml"
            "woff2" -> "font/woff2"
            "woff" -> "font/woff"
            "ttf" -> "font/ttf"
            "gif" -> "image/gif"
            else -> "application/octet-stream"
        }

        // 1. 优先直接从 APK 内置 assets/geogebra 流式读取（零解压等待、断网直开）
        val assetStream = runCatching { context.assets.open("$ASSET_ROOT/$normalizedRel") }.getOrNull()
        if (assetStream != null) {
            return WebResourceResponse(mime, "UTF-8", 200, "OK", headers, assetStream)
        }

        // 2. 兼容回退至应用私有目录下载包
        val root = getRootDir(context)
        val deployDir = resolveDeployScriptFile(context)?.parentFile ?: root
        val candidate = when {
            rawPath == "deployggb.js" -> resolveDeployScriptFile(context)
            rawPath.startsWith("web3d/") -> {
                val web3dDir = resolveWeb3dCodebaseDir(context) ?: return null
                File(web3dDir, rawPath.removePrefix("web3d/"))
            }
            rawPath.startsWith("HTML5/5.0/web3d/") -> {
                val web3dDir = resolveWeb3dCodebaseDir(context) ?: return null
                File(web3dDir, rawPath.removePrefix("HTML5/5.0/web3d/"))
            }
            else -> File(deployDir, rawPath)
        } ?: return null
        val clean = candidate.canonicalFile
        if (!clean.path.startsWith(root.canonicalPath) || !clean.exists() || !clean.isFile) {
            return null
        }
        return WebResourceResponse(mime, "UTF-8", 200, "OK", headers, FileInputStream(clean))
    }

    fun buildHostHtml(appMode: String, useOfflineVirtualHost: Boolean): String {
        val safeMode = when (appMode) {
            "3d", "classic", "geometry" -> appMode
            else -> "graphing"
        }
        val deploySrc = if (useOfflineVirtualHost) {
            "https://$VIRTUAL_HOST/deployggb.js"
        } else {
            "https://www.geogebra.org/apps/deployggb.js"
        }
        val codebaseSetter = if (useOfflineVirtualHost) {
            """applet.setHTML5Codebase('https://$VIRTUAL_HOST/HTML5/5.0/web3d/', true);
      applet.setFontsCSSURL('https://$VIRTUAL_HOST/HTML5/5.0/css/fonts.css');"""
        } else ""

        return """<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8"/>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
  <style>
    html, body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#FFFFFF; }
    #ggb-box { width:100vw; height:100vh; }
  </style>
  <script src="$deploySrc"></script>
</head>
<body>
  <div id="ggb-box"></div>
  <script>
    var ggbReady = false;
    var ggbApi = null;
    var pendingCmds = [];
    function evalOneCmd(cmd) {
      var reported = false;
      function report(ok, errMsg) {
        if (reported) return;
        reported = true;
        var names = "";
        try { names = (ggbApi.getAllObjectNames() || []).join(","); } catch(e2) {}
        console.log("[GGB-CMD] cmd=" + cmd + " ok=" + ok + " objs=[" + names + "]" + (errMsg ? (" err=" + errMsg) : ""));
        if (window.KeJiBridge && window.KeJiBridge.onCommandResult) {
          window.KeJiBridge.onCommandResult(Boolean(ok), cmd);
        }
      }
      try {
        var ok = Boolean(ggbApi.evalCommand(cmd));
        report(ok, "");
      } catch(e) {
        var msg = String((e && (e.message || e)) || "");
        if (typeof ggbApi.asyncEvalCommand === "function") {
          console.log("[GGB-CMD] fallback asyncEvalCommand for " + cmd + " reason=" + msg);
          try {
            ggbApi.asyncEvalCommand(cmd).then(function(res) {
              report(Boolean(res), "");
            }, function(err2) {
              report(false, String(err2));
            });
            return;
          } catch(eAsync) {
            msg = msg + " / async: " + String(eAsync);
          }
        }
        report(false, msg);
      }
    }
    function runCmds(list) {
      console.log("[GGB-CMD] runCmds len=" + (list ? list.length : 0) + " ready=" + ggbReady + " hasApi=" + Boolean(ggbApi));
      if (!list || !list.length) return;
      if (!ggbReady || !ggbApi) {
        pendingCmds = pendingCmds.concat(list);
        return;
      }
      for (var i = 0; i < list.length; i++) {
        var cmd = String(list[i] || "").trim();
        if (!cmd) continue;
        evalOneCmd(cmd);
      }
    }
    function clearBoard() {
      pendingCmds = [];
      if (!ggbReady || !ggbApi) return;
      try {
        var names = ggbApi.getAllObjectNames() || [];
        for (var i = 0; i < names.length; i++) {
          ggbApi.deleteObject(names[i]);
        }
      } catch(e) {}
    }
    function syncBoardSize() {
      if (!ggbApi || !ggbApi.setSize) return;
      var b = document.getElementById("ggb-box");
      if (!b) return;
      var w = b.clientWidth || window.innerWidth || 0;
      var h = b.clientHeight || window.innerHeight || 0;
      if (w >= 200 && h >= 160) {
        try { ggbApi.setSize(w, h); } catch(e) {}
      }
    }
    var boxEl = document.getElementById("ggb-box");
    var initW = Math.max(320, (boxEl && boxEl.clientWidth) || window.innerWidth || 800);
    var initH = Math.max(280, (boxEl && boxEl.clientHeight) || window.innerHeight || 520);
    var params = {
      id: "ggbView",
      appName: "$safeMode",
      width: initW,
      height: initH,
      showToolBar: ${if (safeMode == "classic") "true" else "false"},
      showAlgebraInput: true,
      showMenuBar: false,
      enableRightClick: false,
      showZoomButtons: true,
      showResetIcon: true,
      preventFocus: true,
      language: "zh-CN",
      appletOnLoad: function(api) {
        var boxNow = document.getElementById("ggb-box");
        console.log("[GGB-LIFE] appletOnLoad api=" + Boolean(api) + " box=" + (boxNow ? (boxNow.clientWidth + "x" + boxNow.clientHeight) : "null") + " win=" + window.innerWidth + "x" + window.innerHeight + " pending=" + pendingCmds.length);
        ggbApi = api || window.ggbView || window.ggbApplet;
        window.ggbApplet = ggbApi;
        ggbReady = true;
        syncBoardSize();
        if (pendingCmds.length > 0) {
          var copy = pendingCmds.slice();
          pendingCmds = [];
          runCmds(copy);
        }
        if (window.KeJiBridge && window.KeJiBridge.onReady) {
          window.KeJiBridge.onReady();
        }
      }
    };
    window.addEventListener("load", function() {
      var b = document.getElementById("ggb-box");
      console.log("[GGB-LIFE] window.load GGBApplet=" + typeof GGBApplet + " box=" + (b ? (b.clientWidth + "x" + b.clientHeight) : "null") + " win=" + window.innerWidth + "x" + window.innerHeight);
      if (typeof GGBApplet === "undefined") {
        if (window.KeJiBridge && window.KeJiBridge.onError) {
          window.KeJiBridge.onError("未能加载 GeoGebra 内核，请检查网络连接或离线内核资源");
        }
        return;
      }
      if (b) {
        params.width = Math.max(320, b.clientWidth || window.innerWidth || 800);
        params.height = Math.max(280, b.clientHeight || window.innerHeight || 520);
      }
      var applet = new GGBApplet(params, "5.0");
      $codebaseSetter
      applet.inject("ggb-box");
      if (b && typeof ResizeObserver !== "undefined") {
        try {
          new ResizeObserver(function() { syncBoardSize(); }).observe(b);
        } catch(e) {}
      }
    });
    window.addEventListener("resize", syncBoardSize);
  </script>
</body>
</html>"""
    }
}

object GeoGebraCommandHelper {

    private val FRAC_REGEX = Regex("\\\\d?frac\\{([^{}]+)\\}\\{([^{}]+)\\}")
    private val SQRT_REGEX = Regex("\\\\sqrt\\{([^{}]+)\\}")
    private val BRACED_POW_REGEX = Regex("\\^\\{([^{}]+)\\}")
    private val IMPLICIT_MUL_NUM_ALPHA = Regex("(\\d)(?![eE][+-]?\\d)([A-Za-z(])")
    private val IMPLICIT_MUL_PAREN_CLOSE = Regex("\\)([A-Za-z0-9(])")
    private val POLAR_ASSIGN_REGEX = Regex("^\\s*r(?:\\s*\\([^)]+\\))?\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val THETA_WORD_REGEX = Regex("\\btheta\\b", RegexOption.IGNORE_CASE)
    private val THREE_D_HINT_REGEX = Regex("(?i)(^|[^a-z])z\\s*=|\\b(Surface|Plane|Sphere|Cylinder|Cone)\\s*\\(")

    fun is3dCommand(raw: String): Boolean = THREE_D_HINT_REGEX.containsMatchIn(sanitizeToGgbCommand(raw))

    fun sanitizeToGgbCommand(raw: String): String {
        var s = raw.trim()
            .removePrefix("$$").removeSuffix("$$")
            .removePrefix("\\[").removeSuffix("\\]")
            .removePrefix("\\(").removeSuffix("\\)")
            .removePrefix("$").removeSuffix("$")
            .replace("（", "(")
            .replace("）", ")")
            .replace("，", ",")
            .replace("＝", "=")
            .replace("＋", "+")
            .replace("－", "-")
            .replace("\\left", "")
            .replace("\\right", "")
            .replace("\\limits", "")
            .replace("\\cdot", "*")
            .replace("\\times", "*")
            .replace("\\div", "/")
            .replace("\\le", "<=")
            .replace("\\leq", "<=")
            .replace("\\ge", ">=")
            .replace("\\geq", ">=")
            .replace("\\theta", "theta")
            .replace("θ", "theta")
            .replace("\\pi", "pi")
            .replace("π", "pi")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("×", "*")
            .replace("·", "*")
            .replace("−", "-")
            .replace("≤", "<=")
            .replace("≥", ">=")
        repeat(3) {
            s = FRAC_REGEX.replace(s, "(($1)/($2))")
            s = SQRT_REGEX.replace(s, "sqrt($1)")
            s = BRACED_POW_REGEX.replace(s, "^($1)")
        }
        s = s.replace("\\", "")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * 将清洗后的数学指令转为 GeoGebra `evalCommand` 100% 兼容语法：
     * - 补充隐式乘法（如 2x → 2*x、2pi → 2*pi）；
     * - 将极坐标方程 `r = f(theta/t)` 自动转为全模式通用的参数曲线 `Curve((f(t))*cos(t), (f(t))*sin(t), t, 0, 2*pi)`，
     *   避免 GeoGebra `evalCommand` 将未定义 `theta` 或 `t` 当成滑块而无法成图。
     */
    fun toExecutableGgbCommand(raw: String): String {
        val cleaned = sanitizeToGgbCommand(raw)
        if (cleaned.isBlank()) return ""
        val withMul = cleaned
            .let { IMPLICIT_MUL_NUM_ALPHA.replace(it, "$1*$2") }
            .let { IMPLICIT_MUL_PAREN_CLOSE.replace(it, ")*$1") }
        val polarMatch = POLAR_ASSIGN_REGEX.matchEntire(withMul)
        if (polarMatch != null) {
            val rhsRaw = polarMatch.groupValues[1].trim()
            if (rhsRaw.isNotBlank() && !rhsRaw.contains("Curve(", ignoreCase = true) && !rhsRaw.contains("=")) {
                val rhsT = THETA_WORD_REGEX.replace(rhsRaw, "t")
                return "Curve(($rhsT)*cos(t), ($rhsT)*sin(t), t, 0, 2*pi)"
            }
        }
        return THETA_WORD_REGEX.replace(withMul, "t")
    }

    fun extractSeedCommandsFromMarkdown(markdown: String): Pair<String, List<String>> {
        val blocks = NoteExportEngine.parseMarkdownBlocks(markdown)
        val cmds = mutableListOf<String>()
        var prefer3d = false

        blocks.forEach { b ->
            when (b) {
                is MdBlock.GeoGebra -> {
                    if (b.appMode == "3d") prefer3d = true
                    b.commands.map(::sanitizeToGgbCommand).filter { it.isNotBlank() }.forEach(cmds::add)
                }
                is MdBlock.Chart -> {
                    val titleLow = b.spec?.title.orEmpty().lowercase(Locale.US)
                    val exprRaw = b.rawJson
                    val rMatch = Regex("\"r\"\\s*:\\s*\"([^\"]+)\"").find(exprRaw)?.groupValues?.getOrNull(1)
                    val fnMatch = Regex("\"fn\"\\s*:\\s*\"([^\"]+)\"").find(exprRaw)?.groupValues?.getOrNull(1)
                    if (!rMatch.isNullOrBlank()) {
                        cmds.add("r = ${sanitizeToGgbCommand(rMatch)}")
                    } else if (!fnMatch.isNullOrBlank()) {
                        cmds.add("y = ${sanitizeToGgbCommand(fnMatch)}")
                    } else if (titleLow.contains("心脏")) {
                        cmds.add("r = 1 - cos(theta)")
                    }
                }
                is MdBlock.Formula -> {
                    val clean = sanitizeToGgbCommand(b.latex)
                    if (clean.length in 3..90 &&
                        (clean.contains("=") || clean.contains("<") || clean.contains(">")) &&
                        !clean.contains("begin{")
                    ) {
                        if (clean.contains("z=", ignoreCase = true) || clean.contains("z =", ignoreCase = true)) {
                            prefer3d = true
                        }
                        cmds.add(clean)
                    }
                }
                else -> Unit
            }
        }
        val mode = if (prefer3d) "3d" else "graphing"
        return mode to cmds.distinct().take(6)
    }
}

@Composable
fun GeoGebraLabDialog(
    initialCommands: List<String>,
    initialMode: String = "graphing",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(initialCommands, initialMode) {
        com.kejipad.app.ui.GeoGebraLabActivity.launch(context, initialCommands, initialMode)
        onDismiss()
    }
}
