# pi-roam-remote

> **Pi Roam 1.10 兼容分支 · Pi Remote Pad 1.1.0** · Fork 自 [gcy-hub/pi-roam-remote V1.0](https://github.com/gcy-hub/pi-roam-remote/tree/1b474998b526a0153490d871184b7120c0c8b2cf)。主机插件只将 Pi Roam 的 peer 版本范围改为 `^1.10.0`，未改主机运行代码。Android 新增独立平板版，手机端保留原包名和构建入口。安装主机插件请按[插件合集](https://github.com/wangyePHD/pi-roam-plugins)使用固定提交，勿重复安装两个来源。

**安卓平板**：[Pi Remote Pad 使用、构建与测试](mobile/TABLET.md) · 自适应双栏、横屏扫码、会话工具栏、专注模式与字号调节。平板客户端版本独立于主机插件 1.0.0。下方 Android 1.0.0 下载指向上游手机版。

**在手机上继续操作 Mac 上的 Pi Roam 会话。** 扫码添加电脑，在应用内查看回复、发送消息、处理请求或停止任务。电脑继续使用原有模型和工具配置，手机不用填写模型密钥。

[下载 Android 版](https://github.com/gcy-hub/pi-roam-remote/releases/download/V1.0/Pi-Remote-Android-1.0.0.apk) · [V1.0 发布页](https://github.com/gcy-hub/pi-roam-remote/releases/tag/V1.0) · [手机端说明](mobile/README.md) · [iOS 构建](mobile/ios/README.md)

![Pi Remote 控制台，左侧为扫码和共享，右侧为会话与设备](docs/console.png)

*界面示例采用模拟设备和测试二维码，不能用来登录。*

## 安装主机插件

需要已启动的 Pi Roam（1.11 或以上的兼容 1.x 版本）。打开 **Plugins → Add plugin**，输入下面的来源，核对插件名后确认安装：

~~~text
git:github.com/gcy-hub/pi-roam-remote@V1.0
~~~

也可以在主机终端运行：

~~~sh
pi-roam plugin install git:github.com/gcy-hub/pi-roam-remote@V1.0
~~~

安装后在应用切换器搜索 **Pi Remote**，或使用左下角「收起侧边栏」右边的二维码图标。若已安装同样提供该入口的旧版插件，请先停用旧版，避免重复显示和重复通知。插件无需改动 Pi Roam 源码。

## 连接第一台电脑

1. 在电脑的 **Global → Radius** 登录，开启 **Remote access**，确认状态为 **Online**。电脑应保持运行、联网且不休眠。使用 Radius 中继时，手机和电脑可以不在同一个局域网。
2. 在 Android 8 或更高版本上安装 [APK](https://github.com/gcy-hub/pi-roam-remote/releases/download/V1.0/Pi-Remote-Android-1.0.0.apk)。打开 Pi remote，选择「仅在本机使用」即可开始。iPhone/iPad 用户请用 Xcode 对工程签名安装。
3. 鼠标悬停在电脑左下角二维码图标上。手机点 **添加设备 → 扫描二维码**，保持对准直到所有帧识别完成。长码每 1.5 秒切换一帧；持续显示时约每分钟申请一次新授权。剩余秒数按请求时间估算。
4. 以后从手机设备卡片进入。登录过期或撤销后需要再次授权。设备列表保存在当前手机，不跨设备同步。Google 账号与 Pi / Radius 的授权相互独立。

**本人快速连接码相当于主机所有者的登录授权，不能发给别人。** 若需从相册导入，点击图标打开「我的手机」，选择「改用静态码」后使用完整图片。动态码的单帧不能单独登录。识别在手机本地进行，用后请删除图片。收起二维码不会立即作废已签发的授权。

## 共享与登录管理

- **共享单个会话**：选择会话后发送一次性邀请。对方可以用自己的身份接续、发消息和停止任务，邀请本身不开放其他会话。
- **共享整台 Pi**：默认授予参与者权限，适用于继承全局权限的项目和会话。只有在对方确实需要新建会话、编辑共享配置时才选择编辑者。
- **管理共享**：邀请限领一次，10 分钟内有效。作废邀请码不会移除已加入的成员，需另行撤销成员权限。
- **我的设备**：查看同一账号的在线登录和正在打开的会话。可结束其他设备的登录。手机上移除卡片仅删除入口记录。

macOS 主机支持主会话成功回复后的系统通知。首次使用时请允许通知。失败、停止的任务不通知。

## 从源码运行

仓库根目录就是插件。安装 Node.js 26.15.1 或更高版本后，在根目录执行：

~~~sh
npm ci --ignore-scripts
npm run check
npm test
# 已安装 Chrome 时，可用 CHROMIUM_BIN 指定路径
npm run test:page
~~~

页面测试运行独立测试实例，使用模拟的 Radius 授权，不连接个人账号。要安装自己的本地版本，在上述目录运行 `pi-roam plugin install "$PWD"`。与 Git 来源二选一。

Android 和 iOS 源码在 [mobile/](mobile/)。Android 的本地构建使用本机签名文件，无法直接覆盖其他签名的 APK。iOS 工程默认不含 Google OAuth Client ID，可直接使用本机模式。

## 项目与致谢

这是独立的社区插件，不是 Pi Roam 官方客户端。跨端接续的使用方式参考了 [Roam Connect](https://github.com/wangyePHD/pi-roam-plugins/tree/e3914124526eb6887bafcf93f220c1f732aad3d1/plugins/wangye-roam-connect)。插件通过 [Pi Roam](https://github.com/earendil-works/pi) 的公开接口工作。图标来源与依赖许可见 [第三方声明](THIRD_PARTY.md)。
