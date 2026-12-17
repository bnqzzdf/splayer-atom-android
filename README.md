# SPlayer-Atom Android

应用名 **Atom**，包名 `org.splayer.atom`。这是 [SPlayer-Atom](https://github.com/bnqzzdf/splayer-atom/tree/dev) 的局域网专用客户端。APK 只显示服务器提供的网页。业务、解码、播放与音频输出均由服务端负责。服务端更新前端后，按网页自身的缓存策略重新打开即可，无需重新打包 APK。

## 使用

1. 将手机接入可访问 Atom 服务的网络。首次打开填写完整地址，例如 `http://atom.local:8080` 或 `https://music.example.org/atom/`。也可输入局域网 IP 和端口，省略协议时使用 HTTP。确认后会保存该地址并连接。
2. 从屏幕左侧或右侧触发系统返回，优先关闭最上层菜单或设置框，再退出网页全屏或收起展开的播放器，然后逐页回退。历史起点没有可关闭的内容时保持原状。
3. **修改服务器地址**时，在应用内单指按住页面顶部正中约 2 秒（前摄下方、与导航按钮同高），弹出地址框后松手。输入新地址，点“保存并连接”。取消会保留当前页面。滑动或加入第二根手指会取消长按。支持快捷方式的桌面也可长按 Atom 图标修改。更换地址会重新建立 WebView，保留系统按来源隔离的网页存储。
4. 主文档连接失败或收到 HTTP 错误时，可手动重新连接已保存地址或修改地址。客户端不轮询重试。
5. 顶部透明状态栏常显，时间、信号和电量由系统绘制。网页背景延伸到屏幕顶端，导航和播放器按钮避让状态栏及挖孔。页面加载、触摸操作和窗口重新获焦后，根据顶部背景亮度调整状态栏图标深浅。底部导航栏默认隐藏，从底边滑动可临时显示。侧边、底部和软键盘区域由原生窗口留出安全边距。

## 实现与版本

单个 Kotlin Activity 承载系统 WebView。SharedPreferences 仅保存一个地址。启用 JavaScript、Cookie 和 DOM Storage。IndexedDB、WebSocket、触摸及滚动由 WebView 提供。无 JS Bridge 或第三方运行时框架，仅使用 Kotlin 标准库。JUnit 仅用于本地测试。

- 最低 Android 11（API 30），直接使用 WindowInsetsController。compileSdk 与 targetSdk 均为 35。
- 采用 [Android Gradle Plugin 8.7.3](https://developer.android.com/build/releases/past-releases/agp-8-7-0-release-notes) 支持的 API 35、Gradle 8.9、Build Tools 34.0.0 和 JDK 17 组合。选用 [Kotlin 2.1.10](https://kotlinlang.org/docs/gradle-configure-project.html#apply-the-plugin)，兼容该 Gradle 与 AGP 系列。
- [原始图标](https://raw.githubusercontent.com/bnqzzdf/splayer-atom/dev/public/icons/favicon-512x512.png) 来自 dev 分支，SHA-256 为 `9c6212bf961a26fb79b0ae11b01d7d5cc5f827fa8092b8dbb95118adc78c64d3`。按 mdpi 至 xxxhdpi 缩放，Adaptive Icon 使用白底和留边前景，以唱片圆心对齐桌面图标中心。

## 构建与安装

安装 JDK 17、Android SDK 命令行工具，配置 JAVA_HOME、ANDROID_HOME 和 PATH。也可用 Android Studio 打开项目。首次构建需联网下载依赖，无需单独安装 Gradle。

```sh
sdkmanager "platform-tools" "platforms;android-35" "build-tools;34.0.0"
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows 使用 gradlew.bat。使用 adb 时需开启 USB 调试并授权电脑。也可将 APK 传到手机，点击安装并按系统提示授权该来源。

推送、拉取请求或手动触发 GitHub Actions 的 Android APK 工作流后，在运行详情的 Artifacts 下载并解压 Atom-debug。不同构建机器的调试签名可能不同，无法覆盖安装时请优先使用同一签名重建。卸载会删除地址和网页数据。

### 正式签名

当前工作流只发布调试构建。正式版本可在 Android Studio 使用 Generate Signed Bundle / APK 选择 APK 和 release，在仓库外创建并备份专用密钥库。以后更新必须沿用相同签名。命令行可用 `./gradlew assembleRelease` 生成未签名 APK，使用 zipalign 对齐、apksigner sign 签名并用 apksigner verify 验证。密码交互输入。若未来启用 CI 签名，使用受保护的 Secrets 和临时文件，禁止提交私钥及密码。

## 限制与设备验收

- 客户端通过 WebView 的 evaluateJavascript 识别 Atom 弹层、发送 Escape、触发播放器收起按钮，并在有顶部挖孔时补充安全区样式。没有向网页暴露原生接口。若服务端改变这些组件的 HTML 结构或按键行为，需重新验证对应适配。

- 为支持动态局域网地址，应用允许明文 HTTP，权限不限于内网。仅连接可信服务器和网络。优先 HTTPS，证书须被系统信任。HTTPS 页面中的明文子资源可能被系统阻止。
- 切后台和普通旋转不主动刷新。系统终止进程后尝试恢复网页历史，失败则重新访问已保存地址。内存中的 JS 状态、临时 Cookie 和连接不能保证恢复。持久数据受网页策略、来源和 WebView 版本影响。
- 断网时 WebView 可能展示缓存页，仅在主文档报告加载错误时弹出重连提示。页面加载成功后的 API 或 WebSocket 断线由网页处理。旧版 WebView 可能缺少网页所需能力。系统导航方式、桌面快捷方式及临时导航栏时长由设备决定。
- 真机验收应连接实际 Atom，检查 HTTP/HTTPS、页面操作、实时同步、历史返回、输入法、横竖屏、手势与三键导航。切后台再返回检查是否刷新，重启检查地址与持久数据。停服后重新打开检查错误提示，恢复服务后点重新连接，再验证修改地址和服务端前端升级。
