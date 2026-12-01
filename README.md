# Cirrus

A native iCloud client for Android.

[中文](README.zh.md)

Sign in directly with your Apple Account. SRP and two-factor authentication run locally; files, photos, and account data are accessed through the iCloud web APIs. Passwords are never stored, the session is encrypted with Android Keystore, and there is no analytics, advertising, or crash reporting.

> Unofficial client, not affiliated with Apple.

## Features

- **Native Authentication**: SRP sign-in, two-factor authentication, and Advanced Data Protection support
- **iCloud Drive**: Browse, search, upload, download, rename, move, and manage Recently Deleted (batch restore/delete)
- **Built-in File Previews**
- **System Files Integration**: Built-in Android Storage Access Framework support for direct access in document pickers
- **iCloud Photos**

## Limitations

Android 8.0+. iCloud accounts operated by GCBD in mainland China (`icloud.com.cn`) are not supported yet.

## Building

Requires JDK 17+, Android SDK 37, and Build Tools 36.

```sh
./gradlew :app:assembleDebug
```

Release builds require `keystore.properties` (see `keystore.properties.example`):

```sh
./gradlew :app:assembleRelease
```

Download the APK from [Releases](https://github.com/ChongxiSama/Cirrus/releases).

## License

GPL-3.0. See [LICENSE](LICENSE).
