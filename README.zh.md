# Cirrus

Android 上的原生 iCloud 客户端

[English](README.md)

直接使用 Apple 账户登录，本地完成 SRP 与双重认证，通过 iCloud Web 接口访问云盘、照片与账户服务。密码不保存，会话由 Android Keystore 加密，无分析、广告或崩溃上报。

> 非官方客户端，与 Apple 无关联

## 功能

- **原生登录认证**：本地 SRP 登录、双重认证（2FA），支持高级数据保护
- **iCloud 云盘**：目录浏览、云端搜索、上传下载、重命名、移动，以及最近删除批量恢复/清理
- **内置文件预览**
- **系统文件集成**：内置 Android Storage Access Framework，可在文档选择器中直接访问
- **iCloud 照片**

## 限制

Android 8.0+，暂不支持云上贵州版 iCloud（`icloud.com.cn`）。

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
