# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- 构建时自动使用本机SDK已安装的build-tools版本

### Fixed

- 缺少发布签名配置时release构建直接失败，不再生成debug签名的安装包
- Shizuku shell读写失败会显式报错，不再被静默忽略
- 旋转屏幕或切换前后台后，运行状态和日志保持一致

## [0.1.0] - 2026-12-25

### Added

- 在iQOO Z9 Turbo上获取临时root
