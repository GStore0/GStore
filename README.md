# GStore

**Android Apps Store for AOSP Devices Without Built-in GMS**

GStore is an open-source Android app store designed for non-root AOSP devices that do not include Google Mobile Services (GMS). It helps make Android apps work in environments where Google Play Services is unavailable by providing automatic microG compatibility patching.

[Download Latest Release](https://github.com/GStore0/GStore/releases) · [Report an Issue](https://github.com/GStore0/GStore/issues) · [View Source Code](https://github.com/GStore0/GStore)

> **GStore is a fork of [Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore)** (GitHub mirror: [whyorean/AuroraStore](https://github.com/whyorean/AuroraStore)),
> Copyright Aurora OSS, The Calyx Institute and contributors, licensed under **GPL-3.0-or-later**.
> It has been modified and renamed; it is not affiliated with or endorsed by Aurora OSS.
> See [NOTICE](NOTICE) for the list of modifications and [LICENSE](LICENSE) for the licence text.

## Join Our Telegram Community

Stay updated with the latest news, releases, and announcements. Have questions or need help? Join the community!

- **[Telegram Channel](https://t.me/GStore000)** — News, updates, and announcements.
- **[Telegram Group](https://t.me/GSrore000_chat)** — Questions, discussions, and community support.

## Overview

Many Android devices use an AOSP-based operating system without Google Mobile Services. Apps that depend on Google Play Services may fail to launch or may have limited functionality on these devices.

GStore aims to improve compatibility by combining an open-source app store with automatic compatibility modifications and a compatible microG implementation.

GStore is designed for:

- Non-root AOSP-based Android devices.
- Devices without built-in Google Mobile Services.

The project was initially developed and tested on BYD DiLink Android head units, but it is not limited to BYD vehicles.

## Getting Started

### Installation

1. Download the latest release from the [GStore Releases page](https://github.com/GStore0/GStore/releases).
2. Install the GStore APK on your Android device.
3. Open GStore and complete the initial setup.
4. Configure your preferred supported account or download method.
5. Search for an application and start the download.
6. If prompted, install the compatible microG bundle supplied for GStore.
7. Allow the required background-start or autostart permissions for the microG components if your device provides these settings.
8. Install and launch the downloaded application.

**Important:** Use the microG components compatible with GStore. Installing multiple conflicting implementations of Google Play Services or microG can cause unexpected behavior. If another implementation is already installed, resolve any package conflicts before proceeding.

On customized Android systems, additional manufacturer-specific settings may be necessary to keep background services running.

## Tested Applications

The following applications have been tested or reported to work in the project's development environment. Functionality may vary by version and device.

| Application | Compatibility notes |
| --- | --- |
| Google Maps | Working |
| Google Search | Working |
| Google Gemini | Working |
| Google News | Working |
| Gmail | Working |
| YouTube | May require additional patching |
| YouTube Music | May require additional patching |
| Radarbot | Not work, cause Pairip protection |

This list is informational, not a guarantee of compatibility on every AOSP device.

## Known Limitations

GStore cannot guarantee that every application will work on every device.

Potential limitations include:

- Play Integrity or device certification requirements.
- Missing Android framework features or manufacturer-specific services.
- Strong application modification protection mechanisms.

## Project Status

GStore is an evolving open-source project. Features, compatibility patches, and supported application versions may change as development continues.

Contributions, bug reports, testing, and compatibility feedback are welcome.

## Credits

GStore builds upon the work of existing open-source projects and libraries. We sincerely appreciate their contributions:

#### GPL-3.0
- [Aurora Store](https://github.com/whyorean/AuroraStore) — The upstream Android app store project.
- [MorpheApp](https://github.com/MorpheApp) — An Android application modification framework.

#### Apache-2.0
- [ARSCLib](https://github.com/REAndroid/ARSCLib) — Android resource manipulation library.
- [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) — Provides access to restricted Android APIs.
- [microG](https://github.com/microg) — Open-source implementations of selected Google services.
- [WebViewUpgrade](https://github.com/JonaNorman/WebViewUpgrade) — Enables WebView upgrades without requiring users to manually install a WebView APK.
- [dadb](https://github.com/mobile-dev-inc/dadb) — A Kotlin/Java library to connect directly to Android devices without an ADB binary or ADB server.

#### MIT
- [And64InlineHook](https://github.com/rprop/and64inlinehook) — Lightweight ARM64 inline hooking library for Android (C/C++).

See the project's source code, license files, and third-party notices for additional attribution and licensing information.

## License

GStore is based on Aurora Store and incorporates various third-party open-source components.

GStore is distributed under the terms of the [GPL-3.0](https://github.com/GStore0/GStore/blob/master/LICENSE).

Third-party components remain subject to their respective licenses. Refer to the [LICENSES directory](https://github.com/GStore0/GStore/tree/master/LICENSES) and applicable license files for additional licensing information.
