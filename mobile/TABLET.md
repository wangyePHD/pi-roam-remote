# Pi Remote Mobile / Pad 1.2.0

基于 [gcy-hub/pi-roam-remote V1.0](https://github.com/gcy-hub/pi-roam-remote/tree/1b474998b526a0153490d871184b7120c0c8b2cf) 的非官方手机与平板适配。沿用 Pi Roam 原生授权与 Android WebView，不是桌面镜像。见 [第三方声明](../THIRD_PARTY.md)。

- 平板版：Android 8+，包名 `dev.wangye.piremote.pad`，versionCode 13。与原手机端可共存，不迁移其他 App 的设备列表或登录状态。
- 手机版：Android 8+，包名 `dev.wangye.piremote.mobile`，versionCode 13。两端均可在确认页、设备管理或连接菜单切换启动时自动连接。这只会打开已保存的 Radius 常用入口，不会自动续签或绕过账号验证。
- 首次启动默认本机模式。优先扫描 Mac 的「手机与平板 → 常用设备」入口，在设备内登录自己的 Radius 账号。若要免输账号临时访问，才使用「临时连接」快速码。动态码要连续扫完所有帧；静态码也可由系统相册选择。请勿转发、截图发布或提交授权码。
- 平板版可用宽度至少 760 dp 时，左侧选设备，右侧连接。缩小窗口后改用单栏。横屏扫码时预览与操作区分开。
- 平板版会话工具栏的「菜单」可调整文字大小（80%–150%）。「专注」隐藏工具栏，按系统返回键恢复；外接键盘可按 Ctrl + Shift + F 切换。
- **科研看板**：主机须已启用 [wangye.research](https://github.com/wangyePHD/pi-roam-plugins/tree/main/plugins/wangye-research)。在对应会话「聊天」右侧的 **＋（添加视图）→ 科研看板** 打开。已打开时选看板标签。看板属于会话，不会把 Mac 上的窗口布局直接复制到平板。

## 构建

在仓库根目录执行。首个脚本仅适用于 Apple Silicon Mac；其他平台请自行配置 JDK 21 和带 Platform 36、Build Tools 36.0.0 的 Android SDK（JAVA_HOME、ANDROID_HOME）。

```sh
./mobile/android/setup-macos.sh
./mobile/android/build-tablet.sh
./mobile/android/test.sh
```

输出 `output/mobile/Pi-Remote-Pad-1.2.0.apk`。独立手机包使用 `./mobile/android/build-phone.sh`，包名 `dev.wangye.piremote.mobile`，不覆盖上游。原手机端仍用 `./mobile/android/build.sh`。独立手机和平板构建首次分别生成本地签名密钥，升级需同一签名；务必安全离线备份密钥和口令，不要上传 `mobile/.tools/`。自行生成的签名不能直接覆盖其他签名的同包名版本。卸载会清除本机数据。

## 验证范围（首次真机记录为 1.1.0；1.2.0 自动连接在模拟器离线验证）

- 联想 TB375FC / Android 16：安装、启动、进入扫码页、通过会话的添加视图菜单打开科研看板。
- JVM：链接解析、二维码与分帧、窗口阈值、字号边界。Android 15 模拟器：横竖屏扫码布局、工具栏、专注模式及离线网页草稿跨四次旋转保留。不是所有联想机型、Android 版本或网络条件的保证。
- 设备回归只使用全新、可丢弃的模拟器。先构建两种 APK 并将 adb 放入 PATH，设置 ANDROID_SERIAL 为目标模拟器。先运行 `./mobile/android/test-device.sh`，再运行 `./mobile/android/test-tablet.sh`。后者用调试签名安装测试副本，并修改模拟器旋转状态；不要在已装正式签名平板版的环境中运行。
