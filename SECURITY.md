# Security & Privacy / 安全与隐私说明

MuseDuo for Android is a local WebView shell. It has no server, collects no
data, and contains no analytics or telemetry. This document states its
boundaries so you can verify them against the source.

MuseDuo 安卓版是本地 WebView 外壳：没有服务器、不收集数据、无统计无遥测。
下面写清它的边界，欢迎对照源码核查。

## What it does not do / 它不做什么

- **Never touches passwords.** Sign-in happens only on muse.ai and official
  provider pages (Google / Apple / Microsoft / Facebook / Instagram / Meta)
  inside the account's isolated WebView. No code reads, stores, or forwards
  credentials.
- **No telemetry, no update checks, no logging of URLs or account data.**
  Apart from requests the muse.ai page itself makes, the app initiates no
  network traffic.
- **No user-agent spoofing.** The WebView uses its honest default UA; the
  app does not impersonate Chrome to bypass sign-in checks.

- **不接触密码。** 登录只在账号隔离的 WebView 内的 muse.ai 及官方登录页
  （Google / Apple / Microsoft / Facebook / Instagram / Meta）完成，代码里
  没有读取、保存或转发凭据的逻辑。
- **无遥测、无更新检查、不记录 URL 和账号信息。** 除 muse.ai 页面自身请求
  外，应用不主动联网。
- **不伪装 UA。** 使用 WebView 诚实的默认 UA，不冒充 Chrome 绕登录检查。

## Account isolation / 账号隔离

- Each account maps to an AndroidX WebKit WebView profile
  (`acct-<random UUID>`): separate cookies, local storage, cache, and
  service workers per account, when the device WebView supports
  `MULTI_PROFILE`. Support is detected at runtime; without it the app shows
  a warning banner and accounts share one sign-in — it never claims
  isolation that is not there.
- Only the names/colors you choose and random account ids are stored, in the
  app's private storage. Deleting an account destroys its WebView and
  deletes its profile (sign-in data) from the phone.
- Sign-in popups open in the same account profile, so login state cannot
  land in another account.

- 每账号一个 AndroidX WebKit WebView Profile（`acct-<随机 UUID>`）：设备
  WebView 支持 `MULTI_PROFILE` 时，Cookie、本地存储、缓存、Service Worker
  全部隔离。支持与否运行时检测；不支持时应用显示警告横幅、账号共用登录状态，
  绝不假装隔离。
- 本机只存你起的名字/颜色和随机账号 id（应用私有目录）。删除账号会销毁其
  WebView 并删除其 Profile（登录数据）。
- 登录弹窗在同一账号 Profile 内打开，登录态不会落到别的账号。

## Navigation policy / 导航策略

- In-app (https only): `muse.ai`, `agent.meta.ai` and subdomains, plus
  official sign-in hosts listed above.
- Other http/https links open in the system browser. `tel:`/`mailto:`/
  `sms:`/`geo:` go to system apps. `file:`, `javascript:`, `data:`,
  `intent:` and other schemes are blocked at top level.
- Geolocation is always denied. Microphone/camera are granted to a page
  only after the corresponding Android runtime permission is granted, and
  only for the resources the page requested.

- 应用内打开（仅 https）：`muse.ai`、`agent.meta.ai` 及子域，以及上面
  列出的官方登录域名。
- 其他 http/https 链接走系统浏览器；`tel:`/`mailto:`/`sms:`/`geo:` 交给
  系统应用；`file:`、`javascript:`、`data:`、`intent:` 等顶层跳转一律拦截。
- 地理位置一律拒绝。麦克风/摄像头只在对应 Android 运行时权限已授予、且页面
  明确请求时才放行对应资源。

## Permissions / 权限

`INTERNET`, `ACCESS_NETWORK_STATE` (web access), `RECORD_AUDIO` and
`CAMERA` (runtime-requested only when a page asks, for voice/photo upload).
No contacts, location, storage-wide, or notification permissions.

`INTERNET`、`ACCESS_NETWORK_STATE`（联网），`RECORD_AUDIO`、`CAMERA`
（仅页面请求时运行时申请，用于语音/拍照上传）。不申请通讯录、定位、全盘
存储、通知权限。

## Signing / 签名

The first sideload build (v1.0.0) is signed with an Android debug key so it
can be installed for testing; verify its SHA256 against `SHA256SUMS.txt`
before installing. A proper public release should use a dedicated release
keystore kept outside the repo (CI secrets: `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Switching signing keys
later forces users to uninstall/reinstall (clearing sign-in data), so the
release key should be chosen before wide distribution.

首个侧载版（v1.0.0）使用 Android debug 密钥签名以便测试安装；安装前请用
`SHA256SUMS.txt` 校验 SHA256。正式公开发布应使用独立 release keystore 并
放在仓库之外（CI secrets：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、
`KEY_ALIAS`、`KEY_PASSWORD`）。日后更换签名密钥会迫使用户卸载重装（清登录
数据），所以应在广泛分发前定好正式密钥。

## Known limits / 已知限制

See "Known limits" in [README.md](README.md): push notifications, WebView
multi-profile dependence, Google sign-in policy in WebViews, blob downloads.

见 [README.zh-CN.md](README.zh-CN.md)「已知限制」：推送通知、WebView 多
Profile 依赖、Google 登录策略、blob 下载。
