# 加速计时 · Track Speed

Track Speed is an offline Android GPS timer I built with Codex and tested on a Huawei Mate 60 Pro+. Timing tests cover repeated starts and GPS signal gaps over 2.5 seconds.

In version 3.2.0, tap **中文** or **English** at the top right to switch the interface and offline speed announcements. The app remembers your choice. To try it without location access, open **☰ → History & compare → View demo**.

[Download the signed APK for Android 8.0+](https://github.com/MrSomebOdyYY/track-speed-android/releases/download/v3.2.0/TrackSpeed.apk) · [Build, run and test](#build-run-test) · [Timing tests](tests/MeasurementTest.java)

<img src="docs/track-speed-en.webp" alt="Simulated speed curve on a Huawei Mate 60 Pro+" width="190"> <img src="docs/track-g-en.webp" alt="Simulated longitudinal and lateral G-force readings" width="190">

**Simulated data · 模拟示例，非实测**

[13-second demo in English](https://mrsomebodyyy.github.io/nick-yan-it-resume/assets/evidence/track-speed-en.mp4) · [中文录屏](https://mrsomebodyyy.github.io/nick-yan-it-resume/assets/evidence/track-speed.mp4)

我的 Android 车辆加速度测试 App，使用 **Codex** 开发，实测手机是我的 **华为 Mate 60 Pro+（HUAWEI Mate 60 Pro+）**。固定好手机后，一次测试可以记录多次起步、停车和再加速。测速、绘图和中英文数字播报都可以离线工作，无需 Google 服务。

3.2.0 版可以点右上角的 **English** 或 **中文** 切换界面和播报语言，下次打开时会保留选择。点 **☰ → 历史记录与对比 → 查看示例** 即可查看模拟图表，无需定位权限。

<img src="docs/track-speed.webp" alt="华为手机上的模拟速度曲线" width="190"> <img src="docs/track-g.webp" alt="模拟纵向和横向 G 值" width="190">

## 在手机上使用

从 [GitHub Releases](https://github.com/MrSomebOdyYY/track-speed-android/releases/latest) 下载 APK。将手机竖直固定在支架上，屏幕朝车尾，在封闭场地停车时点 **开始测试** 并允许精确定位。测试过程中可以切换应用；回到主界面点 **结束测试**，或使用持续记录通知里的结束按钮保存。

- 仪表盘的 **0–100 最快** 显示本次测试中从静止加速至 100 km/h 的最短用时，完成第一次前显示“—”。停车再次起步后，只有更快的有效成绩才会更新这一栏。仪表盘同时显示实时速度、纵横向 G 值、0–200 用时、总距离和最高时速。
- 速度上穿 50、100、200 km/h 时，按当前选择的语言播报对应的数字。降到相应门槛以下 5 km/h 后，再次上穿会重新播报。一次 GPS 跳变跨过多个门槛时按顺序播报。
- 达到设定距离、达到 200 km/h 或停车后，记录会继续。GPS 中断期间的距离留空；恢复后继续同一次测试。
- 从左侧滑开菜单，或点左上角的菜单按钮，进入 **历史记录与对比**、**成绩与导出** 或 **测试设置**。开始和结束共用底部的大按钮。
- 成绩页提供 0–100 km/h、0–60 mph、80–120 km/h、100–200 km/h、制动、定距分段、尾速和自定义区间。可查看速度曲线、G 值、相对轨迹，对比历史速度曲线，或导出带时间戳的 GPS 和惯性传感器 CSV。

## 蓝牙与录屏

在 **测试设置 → 试听数字播报** 里可分别点 50、100、200。刚播完时会显示实际媒体输出和音量。默认跟随系统媒体路由；使用车载蓝牙时可停车试听，或勾选“优先用手机扬声器播报”后保存。应用允许系统录制内部媒体音频。使用系统录屏时请启用设备声音。

## 如何测量

速度来自手机定位芯片提供的速度读数，距离通过相邻速度样本积分估算。分段用时采用线性插值，零百计时需要有效的静止样本和后续起步。大于 2.5 秒的定位间隔会打断分段计算。实际精度受 GPS 更新频率、信号与安装角度影响。轨迹以本次起点为原点。测试记录保存在手机的应用目录，CSV 由用户选择导出位置。

<a id="build-run-test"></a>

## 从源码构建与测试

Build with Bash, JDK, zip, Android SDK Platform 34 and Build-Tools 34.0.0. Set ANDROID_HOME first. You can run the JVM tests below with a JDK alone.

需要 Bash、zip、JDK 和 Android SDK Platform 34、Build-Tools 34.0.0。设置 `ANDROID_HOME` 后运行以下命令。脚本支持通过 `JAVAC` 指定独立的 JDK 8 编译器，通过 `ANDROID_PLATFORM_JAR`、`ANDROID_BUILD_TOOLS` 指定 SDK 位置。

```bash
./build.sh
adb install build/TrackSpeed.apk
```

默认构建使用本地生成的开发签名。要覆盖安装 GitHub 发行版，请下载相同发布签名的新版 APK。自行发布时，可通过环境变量设置 `SIGN_KEYSTORE`、`SIGN_ALIAS`、`SIGN_STORE_PASS`，以及可选的 `SIGN_KEY_PASS`。

### Run the tests

运行分段计时、断点距离和门槛播报测试：

```bash
mkdir -p build/tests
javac -d build/tests src/Analysis.java src/Alerts.java tests/MeasurementTest.java
java -cp build/tests local.track.speed.MeasurementTest
```
