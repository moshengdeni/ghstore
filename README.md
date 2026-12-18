# 代码货架

一个轻量的开源项目浏览工具（Android，包名 `cc.ghstore`）。数据来自 GitHub 公开接口，本应用为非官方客户端，与 GitHub 无关。

![Logo](docs/logo_new.png)

## 主要特点

- **AI 翻译**：标题、简介、README 一键中英切换；5 个模型可选（GPT-4o mini、GPT-4.1 mini、Llama 3.3 70B、DeepSeek Chat、DeepSeek Reasoner），支持 GitHub Models 与 DeepSeek 官方接口。
- **界面清爽好上手**：统一圆角卡片与左对齐标题；支持亮色 / 暗色和独立毛玻璃开关，8 种强调色；切换主题时所有已打开页面即时刷新。
- **开屏动画**：Logo 弹出 + 渐隐约 2 秒，适配亮色 / 暗色模式；可在「我的 → 外观」里关闭。
- **入场动画**：主页搜索栏 / 筛选 / 推荐星榜从上方弹出，dock 从下方弹出，项目卡片从左侧依次弹出。
- **缓存优先**：详情、榜单、搜索、评论、版本、翻译本地缓存，打开 App 后台预取列表项目详情与版本文件。
- **项目浏览**：推荐 / 星榜、关键词搜索、按星标 / 语言 / 系统 / 更新时间筛选、搜索记录管理。
- **下载管理**：列出 Release 中全部文件，自动测速或手动选择线路；进度、速度、剩余时间显示；批量取消 / 删除；ZIP 解压后可直接安装或打开；可开启下载完成自动安装。
- **GitHub 账号**：App 内 Token 登录；登录后收藏与 GitHub 星标同步；可在 Issue 下发表评论。
- **更新检查**：启动时自动检查 GitHub Release 新版本，也可在「我的 → 关于 → 检查更新」手动检查（带 3 秒加载动画和冷却，不会重复请求）；发现更新时弹窗说明更新内容，可应用内下载并调起安装器（自动测速选较快线路、失败切换线路、取消后不再重试），也可用浏览器打开。搜索框输入 `测试更新弹窗jjm` 可预览更新弹窗。
- **其他**：下载页卡片可点击进入对应项目详情；评论区与回复、打赏页（可保存收款码 / 全屏缩放）、隐藏统计页（搜索框输入 `人数统计jjm` 打开）。

> **关于 AI 翻译的费用**：需要自备 GitHub Token（GitHub Models）或 DeepSeek API Key；AI 调用按所选服务商规则消耗 Token / 计费，App 内显示的是估算用量，最终以服务商账单为准。不开启 AI 翻译时使用内置普通翻译，不消耗 Token。AI 调用失败会自动回退普通翻译。

设计规范见 [DESIGN.md](DESIGN.md)。

## 预览

![简洁功能](docs/promo_simple.png)

![主要功能详解](docs/promo_detail.png)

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
- 埋点统计仅上报匿名随机安装 ID 与「累计使用人数」，不收集个人身份信息。
- 应用内置微信 / 支付宝收款码用于打赏，来源于仓库内的 `res/drawable/pay_*.jpg`，如不需要可自行替换。
- 本项目仅用于学习与个人使用，与 GitHub 官方无关联。

## 许可证

[MIT](LICENSE)
