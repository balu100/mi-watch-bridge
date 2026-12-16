# Installation and build guide

## Download and install

Download [Mi Watch Bridge v0.1.0-alpha.7 APK](https://github.com/balu100/mi-watch-bridge/releases/download/v0.1.0-alpha.7/Mi-Watch-Bridge-v0.1.0-alpha.7.apk) or visit [Releases](../../../releases). This is a debug-signed alpha prerelease, not a production release.

Enable developer options and wireless debugging on the watch. Install Android SDK Platform-Tools on your computer. Use the pairing address and code displayed by the watch for pairing, and the wireless debugging address for connecting (these ports may differ):

```bash
adb pair <pairing-ip:port>
adb connect <debugging-ip:port>
adb devices -l
adb -s <watch-serial> install -r Mi-Watch-Bridge-v0.1.0-alpha.7.apk
```

Replace the placeholders with the actual addresses and serial shown on your devices. Run the install command from the directory containing the APK.

### Verify the release asset

Published alpha.7 APK SHA-256:

```text
7c55469fb031c0e951a087ed6d0e91fff087e4953f76eef15d3c6531e195fc5c
```

Linux:

```bash
sha256sum Mi-Watch-Bridge-v0.1.0-alpha.7.apk
```

Windows PowerShell:

```powershell
Get-FileHash .\Mi-Watch-Bridge-v0.1.0-alpha.7.apk -Algorithm SHA256
```

## DND access

Open the app and use **Grant DND access** if permission is missing. Return and explicitly enable **Automatic Sleep DND**. If the watch does not expose the DND settings screen:

```bash
adb -s <watch-serial> shell cmd notification allow_dnd com.lindepuu.mibridge.sleepdnd
```

If **Recovery pending** appears, restore access if necessary and use **Retry cleanup**. Unconfirmed rule state is not treated as verified success. See the [test guide](../SLEEP_DND_TEST.md).

## Build from source

You need Git, Android SDK 37, a JDK compatible with the project's Gradle wrapper, and ADB platform tools.

```bash
git clone https://github.com/balu100/mi-watch-bridge.git
cd mi-watch-bridge
./gradlew :app:assembleDebug
```

Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

After a successful build:

```bash
adb -s <watch-serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

## Existing installations and updates

The package ID is `com.lindepuu.mibridge.sleepdnd`. It can coexist with the original Mi Complication Bridge, but disable the original bridge to avoid duplicate bindings.

Updates must be signed with the same key as the installed app. A locally built debug APK may be signed differently from the published APK. If a signature mismatch occurs, do not uninstall without first disabling automation, confirming app-rule cleanup and exporting any diagnostic logs you want to keep. Uninstalling deletes the application's data.

Turn off wireless debugging after setup. ADB is not required for normal automation.

[Back to README](../README.md)
