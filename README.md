<p align="center">
  <img alt="Rootleap 社交预览图" src="https://github.com/ee-fung/rootleap/releases/download/v0.1.0/social-preview.png">
</p>

<h1 align="center">Rootleap</h1>

面向vivo PD2352的临时root应用，通过Shizuku在uid 2000下运行CVE-2026-98260利用程序。

## 支持状态

| 内核版本 | 设备型号 | 系统 |
| --- | --- | --- |
| `6.1.57-android14-11-maybe-dirty` | iQOO Z9 Turbo（vivo V2352A / PD2352） | Android 14 / OriginOS 4 |
| `6.1.124-android14-11-maybe-dirty` | iQOO Z9 Turbo（vivo V2352A / PD2352） | Android 15 / OriginOS 5 |

## 目录结构

```text
app/
  src/main/java/com/eefung/rootleap/
    MainActivity.java            界面与流程状态
    rooting/Rooting.java         exploit编排与结果校验
    rooting/DeviceStatus.java    设备、内核与管理器判定
    rooting/RunLog.java          运行日志
    rooting/android/             Android与Shizuku适配
  src/main/cpp/timer.c           CVE-2026-98260利用实现
  src/main/cpp/timer_probe.h     探针协议与修复循环
  src/main/cpp/targets/          各内核版本的偏移与常量
  src/test/                      JVM单元测试与主机C测试
```

## 参考

- [YuKaneko520/RootMyZ9Turbo](https://github.com/YuKaneko520/RootMyZ9Turbo)
- [woshigenm/CVE-2026-98260](https://github.com/woshigenm/CVE-2026-98260)
- [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)

## 许可

MIT，见[LICENSE](LICENSE)。第三方声明见[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
