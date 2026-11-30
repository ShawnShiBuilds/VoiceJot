# ones Recorder — 原生 Android 录音 App

每小时自动切片录音，保存到手机共享存储 `Recordings/ones/` 目录，App 内可查看和播放录音。
无网络依赖，无 Termux，不需要飞书。

## 功能

- 前台服务持续录音，每小时自动切片保存为 `YYYYMMDD_HHMMSS_phone.m4a`
- 保存在 `/sdcard/Recordings/ones/`，手机文件管理器可见
- App 内列表显示所有录音文件，点击播放/停止
- 前台通知栏可一键停止
- WakeLock 防止 CPU 休眠

## 编译

需要 JDK 17 和 Android SDK (API 35)。

```bash
cd android
./gradlew assembleDebug
# APK 输出: app/build/outputs/apk/debug/app-debug.apk
```

## 安装

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 使用

1. 打开 ones Recorder
2. 首次使用需授权麦克风权限
3. 点击「开始录音」，进入前台服务录音模式
4. 通知栏显示录音状态，可随时停止
5. App 内列表可查看所有录音，点击播放
6. 录音文件在手机文件管理器 `Recordings/ones/` 目录

## 与本机对接

```bash
adb pull /sdcard/Recordings/ones/ D:\AIProject\inbox\
```

拉取到本机后 `daemon.py` 自动归档并跑 `pipeline.py` 分析。