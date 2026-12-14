# tg-ws-proxy — Android app

Standalone Android app that embeds the tg-ws-proxy core (upstream: https://github.com/Flowseal/tg-ws-proxy, MIT) and runs it as a background service. Install the APK, tap **Start proxy**, then **Connect Telegram** — Telegram routes its traffic through the local MTProto WebSocket bridge. Only Telegram is affected; other apps keep the normal connection.

## How it works

- The app bundles the unmodified `proxy/` Python package and runs it headless inside a dedicated `:proxy` process via [Chaquopy](https://chaquo.com/chaquopy) (Python 3.8, bundled runtime for all four ABIs: arm64-v8a, armeabi-v7a, x86, x86_64).
- `ProxyService` (foreground service, `dataSync` type) launches `launcher.py`, which calls `proxy.tg_ws_proxy.main()` with arguments built from the app's settings (stored in `filesDir/config.json`).
- The UI (`MainActivity`) shows status, builds the `tg://proxy?server=127.0.0.1&port=...&secret=dd...` link, and opens it in Telegram (Settings → Data and Storage → Proxy works too).
- Stopping the service kills the `:proxy` process, which cleanly stops the Python event loop.
- AES: `proxy/_aes.py` gained two extra fallbacks ahead of the ctypes/libcrypto path — the JVM's `javax.crypto` AES/CTR (hardware-accelerated on-device, used on Android) and a pure-Python implementation as last resort. The `cryptography` package path is unchanged and still preferred on desktop/Docker.

## Building

Requirements: JDK 17, Android SDK (platform 35, build-tools 35.0.0), Gradle 8.9. Chaquopy resolves the Gradle plugin and pip packages automatically during the build (network needed on first build).

```bash
# create a signing keystore (self-signed, not committed)
keytool -genkeypair -keystore keystore.jks -alias tgwsproxy \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass tgwsproxy -keypass tgwsproxy -dname "CN=tg-ws-proxy"

gradle assembleRelease
# output: app/build/outputs/apk/release/app-release.apk
```

## Layout

| Path | What |
| --- | --- |
| `app/src/main/python/proxy/` | upstream tg-ws-proxy core (unmodified except `_aes.py` fallbacks) |
| `app/src/main/python/launcher.py` | entry point called from `ProxyService` |
| `app/src/main/java/app/tgws/proxy/` | `MainActivity`, `ProxyService`, `BootReceiver` (Java, no extra deps) |
| `app/build.gradle.kts` | Chaquopy + pip config (`httpx[http2]==0.28.1`, `certifi`) |

The core is read-only at runtime: it writes no files; logs go to stderr (logcat). Settings are persisted by the Java layer as `config.json` in the app files dir.

## License

MIT, same as upstream. The Android wrapper and the `_aes.py` extension are released under the same license.
