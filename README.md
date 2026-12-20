# Glance

一个基于 **Kotlin + Jetpack Compose + Material Design 3** 构建的简洁第三方微博 Android 客户端。

- 应用包名：`io.github.g23p.glance`
- 最低系统版本：Android 11（API 30）
- 开源协议：[GNU GPL v3.0](LICENSE)

## V1 主要功能

- **首页信息流**：关注分组切换、缓存秒开与增量合并、下拉刷新与上拉加载、单击回顶 / 双击回顶并刷新、滚动时自动隐藏顶栏与底栏。
- **微博详情与互动浏览**：单 Activity 容器变换转场（含方向性圆角下沉预测返回）、转发 / 评论 / 点赞列表、楼中楼独立路由页面（保持滚动位置）、头条文章阅读与文本长按复制、应用内微博链接与短链跳转。
- **多媒体体验**：
  - 多图九宫格（支持超 9 图在详情页完整展示）、零闪烁大图 hero 飞行转场、长图顶边满宽浏览、原图加载与长按保存。
  - ExoPlayer 视频播放、多视频支持、应用内可拖拽小窗、系统画中画（PiP）与长按保存。
  - 微博表情解析渲染。
- **发现与个人主页**：话题搜索、博主主页、关注与粉丝列表。
- **外观与体验**：Material You 动态取色、浅色 / 深色 / 跟随系统切换、True Edge-to-Edge 状态栏与导航栏适配、默认视频打开方式（全屏 / 小窗）设置。

## 技术栈

- **UI & 架构**：Kotlin、Jetpack Compose、Material 3、Navigation Compose（单 Activity）、ViewModel + StateFlow、Coroutines
- **网络与序列化**：OkHttp、kotlinx.serialization
- **媒体与存储**：Coil 3（含 GIF）、Media3 ExoPlayer（含 HLS）、DataStore Preferences

## 本地构建

环境要求：**JDK 21**、**Android SDK 35**（`compileSdk = 35`、`buildToolsVersion = "35.0.1"`）。

```bash
# 运行单元测试并构建 Debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug

# 运行单元测试并构建 Release APK（启用 R8 混淆与资源压缩）
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Windows PowerShell 下使用 `.\gradlew.bat`。

### 可选：本地 Release 签名

在项目根目录创建 `keystore.properties`（已在 `.gitignore` 中排除，请勿提交）：

```properties
storeFile=path/to/your-release.jks
storePassword=你的密钥库密码
keyAlias=你的密钥别名
keyPassword=你的密钥密码
```

未配置 `keystore.properties` 或对应环境变量时，Release 构建会自动回退到 debug 签名，方便本地调试和 PR CI。

## GitHub Actions 云端自动构建

仓库已内置两个工作流：

1. **[CI](.github/workflows/ci.yml)**：每次 `push` 到 `main`/`master` 或提交 PR 时自动运行单元测试并构建 Debug APK（产物保存 14 天）。
2. **[Release](.github/workflows/release.yml)**：推送 `v*` 标签（例如 `git tag v1.0.0 && git push origin v1.0.0`）或手动触发时，自动跑测试、构建 Release APK 与 `SHA256SUMS.txt`，并自动发布到 GitHub Releases。

### 配置云端固定签名 Secrets

在 GitHub 仓库进入 **Settings → Secrets and variables → Actions → New repository secret**，添加以下 4 项：

| Secret 名称 | 说明 |
| :--- | :--- |
| `SIGNING_KEYSTORE_BASE64` | `.jks` 签名文件经 Base64 编码后的单行字符串 |
| `SIGNING_KEYSTORE_PASSWORD` | 密钥库密码（`storePassword`） |
| `SIGNING_KEY_ALIAS` | 密钥别名（`keyAlias`） |
| `SIGNING_KEY_PASSWORD` | 密钥密码（`keyPassword`） |

> 妥善备份你的 `.jks` 文件与密码；后续升级版本时只要使用同一把密钥，手机就能直接覆盖安装。

## 免责声明

- Glance 为个人学习与技术交流目的开发的第三方非官方客户端，与新浪微博官方无任何关联。
- 请勿滥用接口，并遵守相关平台服务条款与当地法律法规。

## License

本项目采用 [GNU General Public License v3.0](LICENSE) 开源。
