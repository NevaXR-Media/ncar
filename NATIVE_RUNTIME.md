# DDS native runtime

DDS is optional. `foundation-car` contains no native code; apps that only read VHAL/GNSS
signals depend on it alone. Vehicle DDS signals need **foundation-car-dds**, which holds the
TOGG JNI bindings (arm64-v8a only) and must be passed explicitly:

```kotlin
implementation(project(":foundation-car-dds")) // or com.nevaxr:foundation-car-dds:local via a composite

NCarService.buildAndroidAutoGeneric(context, scope, true, selectedSignals, NCarToggDdsTransport) { ... }
```

Without the transport, requested DDS signals stay unavailable and a warning is logged.

`foundation-car-dds` depends at runtime on **foundation-car-runtime**. That small Android
library stages arm64 `libc++_shared.so` and the toolchain notice directly from the official
**NDK 27.3.13750724**. Generated binaries are build outputs, not copied from Rive or
checked into the repository, so standalone consumers do not need to depend on Rive.

An application must select one compatible shared STL provider. Modeart already receives
one from Rive and explicitly excludes the default ncar provider:

```kotlin
implementation("com.nevaxr:foundation-car-dds:local") {
    exclude(group = "com.nevaxr", module = "foundation-car-runtime")
}
```

Do not add an arbitrary `pickFirst` rule or exclude all shared runtimes. Verify the final
APK using `python3 scripts/verify_native_runtime.py --archive <app.apk>`. The check requires
all five vendor libraries and a shared C++ provider, checks native dependency closure,
required C++ exports, ELF alignment and load geometry, and validates RELRO for a 16 KB
target. Modeart runs this check before distribution. The compatible runtime's presence is
necessary; it does not certify all vehicle behavior or native allocation/interoperability.

## Rive-free smoke test

```sh
./gradlew -PincludeNativeSmoke=true :native-smoke:assembleDebug :native-smoke:assembleDebugAndroidTest
python3 scripts/verify_native_runtime.py --archive native-smoke/build/outputs/apk/debug/native-smoke-debug.apk --forbid-rive
./gradlew -PincludeNativeSmoke=true :native-smoke:connectedDebugAndroidTest
```

Use an arm64 device; this test app contains no Rive and needs no platform signing key.
It verifies class absence for Rive and loads the real DDS JNI dependency chain. It does
not open DDS topics or a network context, request vehicle permissions or write vehicle state.
The local S23 test passed on a 4096-byte page-size device; this is not a 16 KB device test.

## Platform support

The five supplied TOGG DDS binaries are arm64 and 4 KB aligned, and no rebuilt vendor
binaries are expected. DDS is therefore supported only on 4 KB page-size devices; the
verification script defaults to `--page-size 4096`. On a 16 KB device the vendor libraries
cannot load: the provider catches the `LinkageError`, logs a warning and reports the DDS
signals as unavailable. The official NDK runtime does not change this, and patching ELF
headers or ZIP alignment is not a substitute for rebuilt binaries.

References: [Android shared STL](https://developer.android.com/ndk/guides/cpp-support),
[JNI middleware packaging](https://developer.android.com/ndk/guides/middleware-vendors),
[16 KB page-size checks](https://developer.android.com/guide/practices/page-sizes).
