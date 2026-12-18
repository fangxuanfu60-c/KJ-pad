# 网络、教务和手机随拍安全说明

- 教务使用系统信任的 HTTPS 证书链与标准域名匹配。旧设置的「信任此域名」不再有效；证书无效时不加载。后台课表请求固定于当前页面的同一 HTTPS 源，不跟随重定向；WebView 禁止混合内容和第三方 Cookie，并为导航/请求应用起始站点检查。并不是所有跨站统一认证都能继续内嵌使用；可从学校的正式入口自行导出 Excel。WebView 不注入后台 Cookie 请求头，系统 WebView 自己执行浏览器源隔离；不能把导航回调当成认证代理或通用网络沙箱。
- 聊天、视觉、搜索和云转写要求 HTTPS，实时转写走 WSS，不自动跟随重定向。模型/ASR 凭据保存在 Android Keystore 支撑的独立加密库。旧值确认可解密后，才从正常设置文件和数据库快照移出；旧数据库日志、系统存储快照或以前另存的导出不保证被彻底抹除。
- Android 主端和手机端均禁止普通明文网络。仅主端保留固定模型镜像单地址例外，模型下载器另限制为两条精确 GET 路径，不发送凭据或允许重定向，下载后核验 SHA-256。镜像明文不提供传输保密性；它不是 API 或随拍的例外。
- 随拍仍有两种模式：蓝牙直连，以及同一私有 Wi‑Fi/热点上的 TLS 照片通道。「Wi‑Fi 加密连接」也需要两端先在 Android 系统蓝牙中配对，平板选定手机，再用手机显示的配对码验证。通过这条安全蓝牙连接取得手机证书的指纹及短期随机令牌；随后用标准 TLS 把照片送到该已验证端点。短配对码不会送到 Wi‑Fi，不接受明文旧版，不接受靠发现广播或手填 IP 替代配对。未经匹配的证书不建立连接。
- 两端需升级到支持加密的版本，蓝牙保持可用。Wi‑Fi 切换地址或手机重启时，重新发起新连接可获取新端点；无安全 Wi‑Fi 连接时，不会自动降级，用户可自行选择原有的「蓝牙直连」。不要求外网开放端口。本轮离线验证不能替代两台设备的现场配对、重连与照片传输实测。

平台依据：[Android 网络安全配置](https://developer.android.com/privacy-and-security/security-config)、[安全 RFCOMM](https://developer.android.com/reference/android/bluetooth/BluetoothDevice)、[Android Keystore](https://developer.android.com/privacy-and-security/keystore)。
