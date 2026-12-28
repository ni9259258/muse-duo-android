# MuseDuo 安卓版

[English](README.md) | [简体中文](README.zh-CN.md)

<p align="center"><img src="https://github.com/ni9259258/muse-duo-android/releases/latest/download/logo.png" alt="MuseDuo logo" width="180"></p>

手机上的 Muse 多账号外壳：多个 Muse 账号同时登录、互相隔离，点底部账号栏
一下就切换。单屏设计，只为切换方便，不做分屏。

> **非官方**：MuseDuo 是第三方开源外壳，与 Meta / Muse 无关。它把 muse.ai
> 网页装进互相隔离的 WebView；账号、订阅和对话都在 Muse 官方服务器上。
> 请按 Muse 的服务条款使用。Logo 是本项目自己的线稿作品，不使用 Muse
> 官方标志或商标素材。

## 功能

- **账号隔离**：每个账号一个独立的 AndroidX WebKit WebView Profile
  （Cookie 和网页存储完全分开），不串号。手机 WebView 不支持多 Profile 时，
  应用会明确弹警告，不假装隔离存在。
- **一键切换**：单屏全屏显示一个账号，点底部头像立刻切换，不刷新、不重登。
  最近用的账号在后台保活，更早的切回来自动恢复登录状态。
- **自己添加账号**：不预置任何账号。首次打开是空状态引导，自己添加、命名。
  长按头像可改名、换颜色、排序、删除（删除会清除该账号在本机的登录数据）。
- **语音、上传、下载**：麦克风权限只在页面请求时才申请；文件上传（相册/拍照）
  和下载到系统「下载」文件夹都能用。
- **外链**走系统浏览器；muse.ai 和官方登录页留在账号的隔离空间内打开。
- **无遥测、不碰密码**：登录只在应用内的 muse.ai / 官方登录页完成，应用
  不读取、不存储密码，自身不发起任何网络请求。

## 安装（侧载 APK）

1. 从发布页下载 `MuseDuo-Android-1.0.0.apk` 和 `SHA256SUMS.txt`，先校验
   SHA256 一致。
2. 在手机上打开 APK。系统会提示「未知来源」安装——只有校验值对得上、且文件
   确实来自本项目时才允许。
3. Play Protect 也可能警告（因为不是从 Google Play 分发）。首版使用 debug
   签名（见 [SECURITY.md](SECURITY.md)），只装校验过的文件。
4. 首次打开点「添加账号」，起个名字，在官方页面登录；第二个账号点底部栏的
   「＋」添加。

需要 Android 8.0（API 26）或更高。账号隔离还要求系统 WebView 较新并支持
多 Profile，不支持时应用内会警告。

## 升级 / 卸载 / 数据

- **升级**：直接覆盖安装新 APK，账号和登录状态保留（需同包名同签名；若未来
  版本换正式签名密钥，Android 会要求先卸载、登录数据会被清，发布说明会写清）。
- **卸载**：应用和本机全部账号登录数据一并删除，Muse 账号本身不受影响。
- **数据位置**：账号名称/颜色和 WebView Profile 存在应用私有目录，不做云备份
  （`allowBackup=false`）。

## 已知限制

- **推送通知**不能保证和官方 App 一样——这是 WebView 外壳，不是原生客户端。
- **隔离取决于手机 WebView**（见上）。
- **Google 登录**在 WebView 内可能受 Google 策略限制；应用使用诚实的 WebView
  UA，不伪装 Chrome 绕过检查。若你的设备上 Google 登录被拦，请用 Muse 提供
  的邮箱等其他方式登录。
- 网页的 `blob:`/`data:` 下载无法走系统 DownloadManager，会提示失败。
- 这不是电脑控制工具：除了显示 muse.ai，它不能操作你的电脑或手机。配对/控制
  功能属于 Muse 官方应用，与 MuseDuo 同时使用互不冲突。

## 从源码构建

二进制素材（图标/logo/Gradle wrapper jar）在仓库里以 base64 文本
（`*.b64`）存放，构建前先解码（Windows 用 `scripts\decode-assets.ps1`）：

```bash
sh scripts/decode-assets.sh
./gradlew testDebugUnitTest assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

需要 JDK 17 和 Android SDK 34。正式签名：设置 `KEYSTORE_FILE`、
`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` 环境变量后运行
`./gradlew assembleRelease`；不设置则 release 包无签名，可侧载的是 debug
签名包。切勿把 keystore 和密码提交进仓库。

## 许可证

MIT，见 [LICENSE](LICENSE)。安全与隐私说明：[SECURITY.md](SECURITY.md)。
