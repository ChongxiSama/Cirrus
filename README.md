# Cirrus

A native iCloud Drive client for Android.

[中文](README.zh.md)

Sign in directly with your Apple Account. SRP and two-factor authentication run locally; files are browsed and managed through the iCloud web API. Passwords are never stored, the session is encrypted with Android Keystore, and there is no analytics, advertising, or crash reporting.

> Unofficial client, not affiliated with Apple.

## Features

- Native sign-in, two-factor authentication, and Advanced Data Protection support
- Plus the usual cloud-drive features

More powerful features are in development.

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
