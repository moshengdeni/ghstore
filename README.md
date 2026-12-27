# 代码货架

一个轻量的开源项目浏览工具（Android，包名 `cc.ghstore`）。数据来自 GitHub 公开接口，本应用为非官方客户端，与 GitHub 无关。

![Logo](docs/logo_new.png)

## 主要功能

- **项目浏览**：推荐 / 星榜、关键词搜索、按名称与简介搜索；支持语言、星标数、系统、更新时间筛选，以及最佳匹配、星标数、Fork 数、更新时间、发布时间排序。首页、搜索、收藏和详情页显示项目图标。
- **模块浏览与下载**：底部「模块」页支持 LSPosed / Magisk 双分类，按名称或作者搜索，支持 AI 搜索、排序与过滤；模块详情可查看 README、AI 翻译、版本、作者和许可证；APK 可直接安装，ZIP 可保存到指定位置，模块收藏单独管理。
- **统一下载**：模块下载接入项目下载系统，支持自动测速、手动指定通道；版本选择显示文件大小，ZIP/APK 下载显示进度、速度与剩余时间；项目卡片、详情页和下载页共享同一份下载进度。
- **GitHub 链接搜索**：搜索框支持直接粘贴 GitHub 仓库链接，自动识别为 `owner/repo` 并搜索对应项目。
- **AI 搜索**：主页「AI 搜索」提供聊天式入口，可用自然语言描述需求；应用会搜索 GitHub 并结合网页信息，给出项目评分和推荐理由，支持多轮追问、历史记录和新对话。设置中除 GitHub Models / DeepSeek 外，还支持 OpenAI 兼容的自定义供应商。
- **项目详情**：作者、简介、统计信息、README（按 GitHub 风格显示标题、列表、引用、代码块、行内代码、链接和图片）、Issue 评论、收藏和 AI 翻译；翻译会保留 Markdown 结构。
- **下载管理**：列出 Release 中的文件，自动测速或手动选择线路；版本选择显示文件大小，APK/ZIP 均显示文件大小、百分比、速度、已下载大小和剩余时间；支持取消、重试和 ZIP 解压；下载完成后可在主页、搜索、详情和下载页保存，并通过系统文件夹选择器自选保存位置。
- **检测项目更新**：支持「自动选择」在已安装应用中查找能找到 GitHub 项目的软件，也可「手动选择」自行勾选；支持手动搜索并选择项目；校验 APK 包名、签名证书、版本码和 SHA-256 摘要；支持检查更新、跳过版本、忽略单个应用更新和一键更新全部；不会后台自动检测新应用。
- **GitHub 账号**：App 内 Token 登录；登录后收藏与 GitHub 星标同步，可在 Issue 下评论。
- **搜索记录**：首页与模块页的搜索记录分开保存、分别清空；搜索框支持点击空白收起，历史记录右侧渐隐，清空按钮固定右侧。
- **界面外观**：亮色 / 暗色主题、可开关的毛玻璃、8 种强调色；主页和详情页可分别设置自定义背景并调节背景透明度、卡片透明度和卡片模糊度；底部导航为主页、模块、下载、收藏、我的；推荐与星榜固定在顶部切换并保留各自列表；按钮、卡片、页面转场和弹窗使用统一的 Q 弹动效，并支持系统减少动态效果。
- **搜索过滤**：普通搜索和 AI 搜索都使用本地屏蔽词过滤，搜索命中屏蔽词时提示「无结果」。
- **缓存与稳定性**：详情、榜单、搜索、评论、版本、翻译本地缓存；更新检测数据使用 SQLite 持久化。

> **关于 AI 功能的费用**：AI 翻译和 AI 搜索共用设置里的 GitHub Models / DeepSeek 配置，需要自备 GitHub Token 或 DeepSeek API Key；调用按所选服务商规则消耗 Token / 计费，App 内显示的是估算用量，最终以服务商账单为准。AI 搜索接口不可用时会回退到本地规则评分，普通翻译不消耗 Token。

设计规范见 [DESIGN.md](DESIGN.md)。

## 构建

本仓库使用纯命令行脚本构建，无需 Android Studio：

```bash
export ANDROID_SDK_ROOT=/opt/android-sdk      # 你的 Android SDK 路径
export GHSTORE_KEYSTORE_PASS=***              # 你的签名密码
export GHSTORE_KEYSTORE=keystore.jks          # 可选，默认项目根目录
export GHSTORE_KEY_ALIAS=ghstore              # 可选
./build.sh user
```

产物位于 `build/ghstore-user.apk`。

要求：

- Android SDK Platform 34、Build-Tools 34.0.0
- JDK 17（脚本用 `javac -source 8 -target 8 -bootclasspath android.jar`）
- Python 3（把 classes.dex 追加进 APK）
- `apksigner`（签名），`zipalign`（在 ARM 机上通过 `qemu-x86_64` 运行 SDK 自带工具）
- 没有使用 AndroidX，仅 Android Framework + `org.json`

签名文件与密码不会进入仓库，请自备。生成新的签名文件示例：

```bash
keytool -genkeypair -keystore keystore.jks -alias ghstore \
  -storepass <你的密码> -keypass <你的密码> -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=GH Store, OU=dev, O=ghstore, L=CN, C=CN"
```

## 目录结构

```
AndroidManifest.xml      清单：包名 cc.ghstore，minSdk 21 / targetSdk 34
src/cc/ghstore/          全部 Java 源码（无第三方库）
res/                     资源（布局无 XML，界面由 Java 构建；drawable / mipmap）
flavor_user/ flavor_admin/  两个 flavor 的差异源码（默认 user）
build.sh                 命令行构建脚本
docs/                    宣传图、图标等展示素材
```

## 说明

- 应用内的 GitHub Token / DeepSeek Key 只保存在本机：Android 6.0 及以上使用 Android Keystore 的 AES-GCM 加密存储（旧版明文数据会自动迁移），不会上传到任何自建服务器。
- 本项目仅用于学习与个人使用，与 GitHub 官方无关联。

## 许可证

[MIT](LICENSE)
