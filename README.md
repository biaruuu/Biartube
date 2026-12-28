# Biartube

No-root game tune-up app for Android 10+, powered by [Shizuku](https://shizuku.rikka.app/).

Download the APK from [Releases](../../releases).

Some phones never start the Shizuku helper service. Biartube then runs commands through a Shizuku
remote process (compatibility mode). The About screen shows which one is in use.

## Use
1. Install Shizuku and start it. On Android 11+ you can use Wireless debugging; repeat after each reboot.
2. Open Biartube and grant the permission.
3. Before uninstalling, run **System > Reset everything**.

Tweaks reduce background load and stutter; they cannot make hardware faster. Some do nothing on some phones.

## Code
- Kotlin: UI (`app/src/main/java/.../ui`)
- Java: tweak engine and Shizuku service
- Rust: parsers for system output (`rust/`)

## Build
GitHub Actions builds and tests on an emulator with Shizuku (`.github/workflows/build.yml`).
A release is published only when you start the workflow by hand.

To keep one signing key across releases (needed to update without reinstalling), create a keystore and add the
repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD` and `KEY_ALIAS`.
