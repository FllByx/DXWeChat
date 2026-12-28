DX 微信美化模块（v1.0.3 GPL-3.0 开源版）

基于自研极简 Dot-Line UI（DL-UI v3.0）设计的微信美化模块，面向 LSPosed / libxposed API 102 与 Zygisk 环境，作用域为微信 `com.tencent.mm`。

核心特性（v1.0.3）
- 首页、通讯录、发现、我、好友主页、群信息、朋友圈等界面的点线卡片化与极简重构
- 悬浮胶囊导航、负一屏 ⇄ 个人空间 9 张卡片自由互通与尺寸自适应
- 原创 5 秒全屏「点线星轨」开屏矢量动效（60/120Hz 原生渲染 + 48kHz 原创音效 + 15 段线性马达震动波形）
- 朋友圈「左文右图」新样式、红包/转账实体与透视双风格切换
- 全局界面缩放（80%–125%）、幂等全局字号缩放（80%–130%）、消息气泡与聊天窗口独立调速
- 声明式零代码 `.dxtheme` 主题包底座引擎（支持内置主题、导入导出与一键回滚）
- 全新超短 `DX2-` 配置分享码（二进制差分 TLV + Crockford Base32，向下兼容 `DX1-`）
- Android 11–17（API 37）只读 DCL 权限加固与全系列 8.0.x 适配修复

构建
需要 JDK 17、Android SDK 35。
在仓库根目录执行 `./gradlew :app:assembleRelease`（或 `./gradlew :dxcore:testDebugUnitTest` 运行单元测试）。
开源包的 `applicationId` 为 `com.example.dx.opensource`，与商店正式版包名不同，不能直接覆盖商店版。
仓库不包含正式签名密钥与闭源保护壳，自行构建时请使用自己的签名。

开源协议
本项目以 GNU General Public License v3.0 开源，详见 LICENSE。
第三方依赖遵循各自的开源协议。

反馈
请通过 GitHub Issues 提交问题，并附上模块版本、微信版本、Android 版本和复现步骤。
