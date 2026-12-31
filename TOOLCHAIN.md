# Toolchain notes — how this project was built

The build boxes are scratch: the SDK, Gradle and the JDK below live outside `/workspace` and are gone
if the environment is rebuilt. This file is what a future run needs to set them up again in about ten
minutes, without guessing.

## What was installed, and where

| Thing | Version | Path used |
|---|---|---|
| JDK | Temurin 17.0.21.1 | `/workspace/jdk-17.0.21.1+2` (survives; 318 MB) |
| Gradle | 8.7 | `/workspace/gradle-8.7` |
| Android SDK | platform 34 (`platform-34-ext7_r03.zip`), build-tools 34.0.0 | `/tmp/sdk` (scratch, re-create) |
| Gradle caches | — | `/tmp/gradle-home` (scratch, re-create) |

## Re-creating the SDK

```sh
mkdir -p /tmp/sdk/platforms /tmp/sdk/build-tools
# platform 34 (note: the plain platform-34_r03.zip name 404s; this is the current file)
curl -sSL -o /tmp/p34.zip https://dl.google.com/android/repository/platform-34-ext7_r03.zip
unzip -q /tmp/p34.zip -d /tmp/p34x && mv /tmp/p34x/android-34-ext7 /tmp/sdk/platforms/android-34
# build tools 34.0.0 (unzips as android-14)
curl -sSL -o /tmp/bt34.zip https://dl.google.com/android/repository/build-tools_r34-linux.zip
unzip -q /tmp/bt34.zip -d /tmp/bt34x && cp -r /tmp/bt34x/android-14 /tmp/sdk/build-tools/34.0.0
```

The current SDK package names are listed in
`https://dl.google.com/android/repository/repository2-3.xml` if a newer platform is wanted.

## Build

```sh
export JAVA_HOME=/workspace/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$PATH
export GRADLE_USER_HOME=/tmp/gradle-home
cd /workspace/abujawad
/workspace/gradle-8.7/bin/gradle testDebugUnitTest assembleRelease
```

The APK lands in `/tmp/abujawad-build/app/outputs/apk/release/app-release-unsigned.apk`
(`buildDir` is pointed at `/tmp` because `/workspace` is a network volume and slow for build output).

## Sign

The release key is **outside the repository**, at `/workspace/abujawad-keys/abujawad.jks` (alias
`abujawad`), with its password in `/workspace/abujawad-keys/storepass.txt` (600, never printed). It is
deliberately not in the repo: anyone holding it could sign an update that installs as this app. Keep both: a new key means the next APK will not install over this one.

```sh
BT=/tmp/sdk/build-tools/34.0.0
$BT/zipalign -f -p 4 unsigned.apk aligned.apk
STOREPASS=$(cat /workspace/abujawad-keys/storepass.txt); export STOREPASS
$BT/apksigner sign --ks /workspace/abujawad-keys/abujawad.jks --ks-key-alias abujawad \
  --ks-pass env:STOREPASS --key-pass env:STOREPASS --out AbuJawad-1.0.0.apk aligned.apk
$BT/apksigner verify AbuJawad-1.0.0.apk
```

`--ks-pass file:…` does not work with this apksigner build; `env:` does.

## Tests

```sh
sh harness/run.sh                       # desktop JVM, the pure classes
/workspace/gradle-8.7/bin/gradle testDebugUnitTest   # Robolectric: the real screens on a JVM
```

Robolectric downloads its Android runtime jar on first run, so the first `testDebugUnitTest` needs
network and a few minutes.

## Deploying the worker

`server/worker.js` is the Cloudflare Worker `salon-proxy` on the account `hasanbelal2000@gmail.com`
(account id `c5c3f8845a33e959e1bcd8105b5dc0a5`). It shares the D1 database `nawal-quota` with the Ibsar
worker, but writes only keys prefixed `salon`/`analyse`, so it cannot spend Ibsar's counters.

```sh
curl -X PUT "https://api.cloudflare.com/client/v4/accounts/<account>/workers/scripts/salon-proxy" \
  -H "Authorization: Bearer <token with Workers Scripts:Edit>" \
  -F 'metadata={"main_module":"worker.js","compatibility_date":"2026-01-01","bindings":[{"type":"d1","name":"DB","id":"af6aee2d-be2f-4cbb-8487-eeb16498bb09"}]};type=application/json' \
  -F 'worker.js=@server/worker.js;type=application/javascript+module'
```

The `GEMINI_API_KEY` secret survives a script upload; set it once in the dashboard or with
`PUT /accounts/<account>/workers/scripts/salon-proxy/secrets`. The workers.dev route is enabled in the
dashboard (the API refuses that call for user tokens with 405).

A deploy takes up to two minutes to reach every edge: a request right after an upload can still be
answered by the old code. Test again before concluding anything.
