# Kotlin Toolchain 0.14.1 sometimes rejects a booted iOS simulator

## Environment

- Kotlin Toolchain 0.14.1, an `ios/app` module, and the `iosSimulatorArm64` target.
- GitHub Actions runner `macos-26-arm64`, image `20261130.0538`, and an iPhone 17 Pro simulator.

## Steps to reproduce

1. In a checkout with the SpawnKit iOS creator, run `./kotlin build -m iosApp -p iosSimulatorArm64`.
2. Select an available iPhone simulator ID from `xcrun simctl list devices available --json`.
3. Run `xcrun simctl bootstatus "$device" -b` and wait for it to finish.
4. Run `./kotlin run -m iosApp -p iosSimulatorArm64 -d "$device"`.

The build succeeds before the failure. The same runner image and simulator model have also passed, so this is
intermittent. The host used to investigate was Windows, and the failure has yet to be reproduced with an isolated
iOS module. [Successful CI run](https://github.com/aioanei/spawnkit/actions/runs/47384691001/job/145221793070)

## Expected

The Toolchain accepts the booted simulator, installs the app, and launches it.

## Actual

The `:iosApp:prepareIosDeviceIosSimulatorArm64Debug` task fails before installing the app. A retry in the same job
reported the same error. [Failing CI run](https://github.com/aioanei/spawnkit/actions/runs/47401421400/job/145280542378)

```text
Simulator with the ID `<device>` is not a known/supported destination for this project.
No ready destinations is available for the module.
```

## Workaround

For this error, SpawnKit's CI logs the Toolchain diagnostic and uses `xcrun simctl install` and `xcrun simctl launch`
with the bundle produced by `kotlin build`. It checks that the installed app contains its assets and is still running
before taking a screenshot. [SpawnKit CI](../../.github/workflows/ios.yml) · [Apple Simulator commands](https://developer.apple.com/videos/play/wwdc2019/418/)
