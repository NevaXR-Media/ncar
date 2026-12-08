# DDS native runtime

DDS is optional. `foundation-car` contains no native code; apps that only read VHAL/GNSS
signals depend on it alone. Vehicle DDS signals need **foundation-car-dds**, which holds the
TOGG JNI bindings (arm64-v8a only) and must be passed explicitly:

```kotlin
implementation("com.nevaxr:foundation-car-dds:<released-version>")

NCarService.buildAndroidAutoGeneric(context, scope, true, selectedSignals, NCarToggDdsTransport) { ... }
```

Without the transport, requested DDS signals stay unavailable and a warning is logged.

`foundation-car-dds` depends at runtime on **foundation-car-runtime**. That small Android
library stages arm64 `libc++_shared.so` and the toolchain notice directly from the official
**NDK 27.3.13750724**. Generated binaries are build outputs, not copied from Rive or
checked into the repository. `foundation-car-runtime` is published alongside the other
ncar libraries, so standalone consumers do not need to depend on Rive.

An application must select one compatible shared STL provider. Modeart already receives
one from Rive and explicitly excludes the default ncar provider:

```kotlin
implementation("com.nevaxr:foundation-car-dds:<released-version>") {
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

## Current platform support and outstanding vendor work

`version.properties` declares `NATIVE_PAGE_SIZE=4096`. The five supplied TOGG DDS binaries
are arm64 and 4 KB aligned. There are no buildable vendor sources or 16 KB replacements
in this checkout. Local candidate search found two JDDS binary versions, both 4 KB aligned.
The official NDK runtime does **not** make those vendor binaries 16 KB compatible.

For 16 KB support obtain rebuilt vendor DDS libraries (including their dependency chain),
then change the declared support only after:

```sh
python3 scripts/verify_native_runtime.py --runtime foundation-car-runtime/build/generated/nativeRuntime/jni/arm64-v8a/libc++_shared.so --page-size 16384
```

passes and the JNI smoke test runs on a real 16 KB environment. Changing ELF headers or
ZIP alignment alone is not a replacement for rebuilding and validating the vendor binaries.

References: [Android shared STL](https://developer.android.com/ndk/guides/cpp-support),
[JNI middleware packaging](https://developer.android.com/ndk/guides/middleware-vendors),
[16 KB page-size checks](https://developer.android.com/guide/practices/page-sizes).
