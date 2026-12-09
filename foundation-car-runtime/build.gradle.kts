plugins { alias(libs.plugins.android.library) }

android {
    namespace = "com.nevaxr.foundation.car.runtime"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    ndkVersion = "27.3.13750724"
    defaultConfig { minSdk = 29 }
}

// Keep the provider separate so applications with an existing shared STL can exclude it.
// This runtime comes from the official NDK, not from a Rive or other middleware AAR.
val ndk = androidComponents.sdkComponents.ndkDirectory
val host = when {
    System.getProperty("os.name").startsWith("Mac") -> "darwin-x86_64"
    System.getProperty("os.name").startsWith("Windows") -> "windows-x86_64"
    else -> "linux-x86_64"
}
abstract class StageRuntime : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val runtimeFile: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val noticeFile: RegularFileProperty
    @get:OutputDirectory abstract val jniDirectory: DirectoryProperty
    @get:OutputDirectory abstract val resourcesDirectory: DirectoryProperty

    @TaskAction fun stage() {
        val runtime = jniDirectory.file("arm64-v8a/libc++_shared.so").get().asFile
        runtime.parentFile.mkdirs()
        runtimeFile.get().asFile.copyTo(runtime, overwrite = true)
        val notice = resourcesDirectory.file("META-INF/ncar-libcxx-NOTICE.txt").get().asFile
        notice.parentFile.mkdirs()
        noticeFile.get().asFile.copyTo(notice, overwrite = true)
    }
}
val stageRuntime by tasks.registering(StageRuntime::class) {
    runtimeFile.set(ndk.map { it.file("toolchains/llvm/prebuilt/$host/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so") })
    noticeFile.set(ndk.map { it.file("NOTICE.toolchain") })
    jniDirectory.set(layout.buildDirectory.dir("generated/nativeRuntime/jni"))
    resourcesDirectory.set(layout.buildDirectory.dir("generated/nativeRuntime/resources"))
}
androidComponents.onVariants { variant ->
    variant.sources.jniLibs?.addGeneratedSourceDirectory(stageRuntime, StageRuntime::jniDirectory)
    variant.sources.resources?.addGeneratedSourceDirectory(stageRuntime, StageRuntime::resourcesDirectory)
}
