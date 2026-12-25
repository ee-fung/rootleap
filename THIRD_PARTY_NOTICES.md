# 第三方声明

本项目自身以MIT许可发布，见[LICENSE](LICENSE)。以下组件随本项目分发或以源码形式被修改后分发，各自的许可与归属如下。

| 组件 | 来源 | 许可 | 是否随APK分发 | 是否修改 | 说明 |
| --- | --- | --- | --- | --- | --- |
| `timer.c`与目标常量 | [YuKaneko520/RootMyZ9Turbo](https://github.com/YuKaneko520/RootMyZ9Turbo)的`timer-native`分支 | MIT | 是，编译为`assets/timer-6.1.57`与`assets/timer-6.1.124` | 否 | CVE-2026-98260的V2352A移植，包含6.1.57与6.1.124目标常量 |
| CVE-2026-98260原始实现 | [woshigenm/CVE-2026-98260](https://github.com/woshigenm/CVE-2026-98260) | MIT | 否 | 否 | `timer.c`的上游，6.12内核实现，Copyright (c) 2026 woshigenm |
| Shizuku客户端库 | [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) | Apache-2.0 | 是，编译进`classes.dex` | 否 | `dev.rikka.shizuku:api`与`:provider`，用于借用shell |

`timer-native`的MIT许可全文见[LICENSES/MIT-timer-native.txt](LICENSES/MIT-timer-native.txt)。

Apache License 2.0全文见[LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt)。
