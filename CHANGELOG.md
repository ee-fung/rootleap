# Changelog

本文件记录 Rootleap 的所有重要变更。格式遵循 [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/)，版本号遵循 [Semantic Versioning](https://semver.org/spec/v2.0.0.html)。

## [Unreleased]

## [0.1.0] - 2026-12-25

### Added

- 在受支持的 iQOO Z9 Turbo 设备与内核上，通过 Shizuku 和 KernelSU Next 获取临时 root。
- 提供执行前设备与内核检查、执行确认、运行状态保留，以及执行和诊断日志。
- 提供中英文界面、深色模式、主题化卡片布局，以及自适应、主题化和单色启动图标。

### Security

- 发布版本使用正式签名；签名配置仅从未提交的 `local.properties` 读取，仓库不保存签名密码或私钥。
