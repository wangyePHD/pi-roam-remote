# Pi remote 1.0.0 · iOS

iPhone、iPad，最低 iOS / iPadOS 16。原生 Swift + UIKit，无第三方运行库。Bundle ID 为 `com.roamconnect.mobile`，工程和 Scheme 仍为 `RoamConnect`。

## 添加和使用设备

1. 打开应用即可用**本机模式**。有 Google 登录配置时，可先点右上角账号图标选择账号。
2. 在「我的设备」点「扫码添加」，扫描本人电脑上 Pi Remote → 我的手机生成的「快速连接码」，会自动打开当前 Pi。在扫码页也可点「从相册选择」识别完整静态二维码，图片由系统在本地识别。遇到动态码请保持手机对准，直到识别进度完成。也可以扫普通入口、Pi 设备登录码或协作邀请码。也可点「填写链接」，输入或粘贴完整的 HTTPS 地址。
3. 普通入口需要确认地址，填写设备名，点「保存并进入」。每台设备重复一次。相同入口只保留一张卡片，再次扫码不会丢失已有名称。旧版的「最近连接」自动迁入本机模式。
4. 以后点设备卡片的「进入控制台」即可重开。点卡片 `…` 可以改名、移除。移除不会撤销服务器权限，也不清除其他设备的网页登录状态。
5. 控制台使用应用内 WKWebView。拖动悬浮 `…` 可改变位置，点按可返回设备列表、刷新或网页后退。连接失败时可以重试。

## 登录与数据边界

- **Google 账号**只用来区分本机的设备列表。同一账号可保存多台设备，应用重启时恢复上次选中的账号。不同账号和本机模式的设备列表互不合并，不跨手机同步。Google 身份不会传入控制台。
- **Pi / Radius** 在应用内自行登录，授权范围由服务端决定，包括整台 Pi 和单个会话。默认持久化 WebKit 网站数据，能否持续登录取决于服务器会话。切换 Google 账号、从本机模式登录或退出账号时，先清除应用内 WebKit 网站数据，再切换设备列表。切回原账号时设备仍在，可能需要重新登录网页。本机模式也可从账号菜单单独清除网页数据。系统浏览器的 Google 登录不受此操作影响。
- **入口记录**仅保存设备名、普通站点的 `https://主机[:端口]/` 或 Radius 的 `/pi/<org>/<server>`。登录与邀请的 query、fragment 和一次性路径不写入设备列表。`#roam-entry=/pi/<org>/<server>` 只用于解析同源长期入口，打开邀请前移除；其他登录片段及查询参数原样传递。`/pi/link/`、`/pi/join/`、`/pi/invite/` 没有有效入口提示时只打开一次，加入后再从 Radius 列表取得长期地址。

## 可选：配置 Google 登录

默认 `RoamConnect/Info.plist` 的 `GIDClientID` 为空，直接进入本机模式，不会发起 Google 请求。

1. 在 Google Cloud 为**实际签名的 Bundle ID** 创建 **iOS** 类型 OAuth 客户端，按项目状态配置同意屏幕及测试用户。
2. 将完整的 iOS Client ID 填入 `RoamConnect/Info.plist` 中的 `GIDClientID`，格式为 `<前缀>.apps.googleusercontent.com`。不需要 Client Secret 或私钥。原生授权会话使用回调 `com.googleusercontent.apps.<前缀>:/oauth2redirect`，由 ASWebAuthenticationSession 接收。
3. 重新签名构建，点首页账号图标登录。只有独立的 Google 身份验证使用系统认证窗口。应用使用授权码 + PKCE（S256），请求 `openid email`，校验回调及 `state`，用临时访问令牌请求 Google UserInfo。只在本机保存 `sub` 和已验证邮箱作为当前账号标识，不保存授权码或令牌。恢复本机账号选择不代表持有长期的 Google API 访问权限。

## 签名与安装

1. 打开 Xcode（建议 26 或更新版本），按提示完成首次启动组件安装，在 **Settings → Accounts** 登录 Apple 账号。
2. 打开 `RoamConnect.xcodeproj`，选择 **TARGETS → RoamConnect → Signing & Capabilities**，勾选 **Automatically manage signing**，选择 **Team**。升级现有应用须使用原团队与相同 Bundle ID，且不要先卸载。若使用不同 Bundle ID 则视为新安装，旧列表不会迁入。
3. 连接并信任目标 iPhone 或 iPad，按提示打开开发者模式，选择 **RoamConnect** 和该设备，按 **⌘R**。通过 TestFlight 分发需要 Apple Developer Program 团队和签名归档。

`../../output/mobile/Pi-remote-iOS-arm64-unsigned.app.zip` 是未签名 arm64 真机 `.app` 检查包，不是可直接安装的 IPA，也不是模拟器程序。

## 构建与验证

在本目录运行：

```sh
./test.sh
./build-unsigned.sh
```

测试使用隔离的 UserDefaults 和虚构链接，覆盖旧入口迁移、一次性链接过滤、重启恢复、账号隔离、设备增删改、PKCE、OAuth 回调与 UserInfo 解析。不发起网络请求。检查包脚本直接用 Swift 编译器和 iPhoneOS SDK 构建。已完成首次启动配置的 Xcode 可构建完整工程：

```sh
xcodebuild -project RoamConnect.xcodeproj -scheme RoamConnect -configuration Release \
  -destination 'generic/platform=iOS' -derivedDataPath .build/DerivedData \
  CODE_SIGNING_ALLOWED=NO build
```

## 限制

部分身份提供方（包括 Google）不允许在嵌入式 WebView 中完成第三方网页 OAuth。若 Radius 网页只提供这类登录方式，独立的 Google 账号登录不能代替它，也不能共享系统浏览器 Cookie。需使用服务端支持的设备登录或其他认证方式。
