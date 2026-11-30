# Cirrus

Android 上的原生 iCloud Drive 客户端

[English](README.md)

直接使用 Apple 账户登录，本地完成 SRP 与双重认证，通过 iCloud Web 接口浏览和管理文件。密码不保存，会话由 Android Keystore 加密，无分析、广告或崩溃上报。

> 非官方客户端，与 Apple 无关联

## 功能

- 原生登录，2-Step 验证，支持高级数据保护
- 以及正常的云盘该有的功能

更强力的功能正在开发中

## 限制

Android 8.0+，暂不支持云上贵州版 iCloud

## 构建

需要 JDK 17+、Android SDK 37、Build Tools 36

```sh
./gradlew :app:assembleDebug
```

发布包需要 `keystore.properties`（参考 `keystore.properties.example`）：

```sh
./gradlew :app:assembleRelease
```

APK 见 [Releases](https://github.com/ChongxiSama/Cirrus/releases)

## 许可证

GPL-3.0，见 [LICENSE](LICENSE)
