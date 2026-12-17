# 开发约束

本项目只是 SPlayer-Atom 的极简 Android WebView 容器。最小化修改、最小化依赖、最小化维护成本是强制约束。不得擅自扩大功能范围，不得修改 SPlayer-Atom 主项目。

- 仅使用 Kotlin 和 Android 原生 API。增加功能或运行时依赖前必须取得确认。
- 不打包前端，不实现播放、解码、媒体控制、后台服务、JS Bridge、遥测或多服务器管理。
- 保留系统证书校验。禁止提交签名密钥、密码、真实服务地址和本机 SDK 配置。
- 提交前运行 `./gradlew testDebugUnitTest lintDebug assembleDebug`。涉及交互时按 README 做设备验证，说明未验证项。
