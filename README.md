DX微信美化模块

基于自研极简 DL-UI 设计的微信美化模块，面向 LSPosed / libxposed API 102 环境，作用域为微信 com.tencent.mm。

功能概览
- 首页、通讯录、发现、我、好友主页、朋友圈等界面的卡片化与极简重构
- 悬浮胶囊导航、全局背景、Monet 取色与深色适配
- 气泡主题、头像圆角、聊天输入与滑动引用等交互美化
- 防撤回提示、朋友圈卡片与评论美化
- 个人主页、课表导入、取件码等辅助功能

构建
需要 JDK 17、Android SDK 35。
在仓库根目录执行 ./gradlew :app:assembleRelease
开源包的 applicationId 为 com.example.dx.opensource，与商店正式版包名不同，不能直接覆盖商店版。
仓库不包含正式签名密钥。自行构建时请使用自己的签名。

开源协议
本项目以 GNU General Public License v3.0 开源，详见 LICENSE。
第三方依赖遵循各自的开源协议。

反馈
请通过 GitHub Issues 提交问题，并附上模块版本、微信版本、Android 版本和复现步骤。
