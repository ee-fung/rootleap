<p align="center">
  <img alt="Rootleap 社交预览图" src="https://github.com/ee-fung/rootleap/releases/download/v0.1.0/social-preview.png">
</p>

<h1 align="center">Rootleap</h1>

在iQOO Z9 Turbo上获取临时root并转接KernelSU管理器。

## 安装

前提是系统运行受支持的内核、已安装KernelSU管理器、并且Shizuku正在运行。

从[Releases](https://github.com/ee-fung/rootleap/releases/download/v0.1.0/rootleap-v0.1.0.apk)下载APK。

**迁移警告：** 本次开始改用正式发布证书签名。安装过旧版调试签名APK的用户必须先卸载旧版，再安装v0.1.0；直接覆盖安装会因证书不同而失败。卸载会清除应用数据。

每次打开应用都会自动向Shizuku请求授权，未获授权时可点“请求授权”再试；“执行”之前会确认一次。提权是临时的，重启后消失。提权进程会驻留到重启，这期间应用不会开始新的执行或检查。

## 适配

| 内核版本 | 设备型号 | 系统 |
| --- | --- | --- |
| `6.1.57-android14-11-maybe-dirty` | iQOO Z9 Turbo（vivo V2352A / PD2352） | Android 14 / OriginOS 4 |
| `6.1.124-android14-11-maybe-dirty` | iQOO Z9 Turbo（vivo V2352A / PD2352） | Android 15 / OriginOS 5 |

## 索引

| 路径 | 说明 |
| --- | --- |
| [app/src/main/java/com/eefung/rootleap/rooting](app/src/main/java/com/eefung/rootleap/rooting) | 设备支持规则、提权与诊断用例，不引用Android或Shizuku |
| [app/src/main/java/com/eefung/rootleap/rooting/android](app/src/main/java/com/eefung/rootleap/rooting/android) | 资产、管理器APK和Shizuku进程适配器 |
| [app/src/main/java/com/eefung/rootleap/MainActivity.java](app/src/main/java/com/eefung/rootleap/MainActivity.java) | 界面、按钮事件和线程调度 |
| [app/src/test/java/com/eefung/rootleap/rooting](app/src/test/java/com/eefung/rootleap/rooting) | 用例命令序列与支持规则的JVM测试 |

修改提权或诊断流程从`Rooting.java`开始。修改设备或管理器支持规则从`DeviceStatus.java`开始。只有更换Android或Shizuku实现时才需要修改`android/`。

每次执行和诊断各写一个日志文件，名字是`rootleap-<yyyyMMdd-HHmmss-SSS>-<run|check>.log`，放在`/sdcard/Android/data/com.eefung.rootleap/files/`，目录里只留最新的5个。进程卡死或手机重启后用`adb shell cat`读最后一个。

## 开发

需要JDK 21、Python 3、Android SDK platform 34、build-tools 37.0.0、NDK r27d，都由pacman/AUR提供：

```bash
paru -S --needed jdk21-openjdk android-platform-34 \
  android-sdk-build-tools android-ndk-27 android-sdk-platform-tools
```

SDK与NDK的路径写在`local.properties`里，该文件不入库：

```properties
sdk.dir=/opt/android-sdk
ndk.dir=/opt/android-ndk
```

发布签名也在`local.properties`里，密钥库放在仓库之外。密钥库丢失后，已安装的版本无法覆盖升级，只能先卸载：

```properties
release.storeFile=/home/curarpikt/.android/rootleap-release.jks
release.storePassword=密钥库口令
release.keyAlias=rootleap
release.keyPassword=密钥库口令
```

没有这四行时构建会退回调试签名，只适合在手机上测试，不能发布。

一条命令出包，原生件由`buildTimer`任务用NDK clang分别编译6.1.57与6.1.124目标到生成的assets目录，不需要CMake：

```bash
./gradlew assembleRelease
```

每次Gradle构建都会检查仓库文件并运行单元测试。检查规则的自检命令：

```bash
bash checks/run.sh
```

## 参考

- [YuKaneko520/RootMyZ9Turbo](https://github.com/YuKaneko520/RootMyZ9Turbo)
- [woshigenm/CVE-2026-98260](https://github.com/woshigenm/CVE-2026-98260)
- [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)

## 许可

MIT，见[LICENSE](LICENSE)。第三方声明见[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
