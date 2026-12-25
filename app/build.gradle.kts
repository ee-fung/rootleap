import java.util.Properties

plugins {
    id("com.android.application")
}

// The Android SDK and NDK live in system packages (pacman), so their paths come
// from local.properties rather than from an environment variable.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val ndkDir: String = localProperties.getProperty("ndk.dir") ?: "/opt/android-ndk"
// The release keystore stays outside the repository; its path and passwords
// come from local.properties, which is not committed.
val releaseStore: String? = localProperties.getProperty("release.storeFile")
if (releaseStore == null) {
    logger.warn("release.storeFile is not in local.properties: the APK will be debug-signed")
}

android {
    namespace = "com.eefung.rootleap"
    compileSdk = 34
    // 34.0.0 is this project's AGP default and is not packaged by the AUR, so the
    // installed build-tools are named explicitly.
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.eefung.rootleap"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = rootProject.file(releaseStore)
                storePassword = localProperties.getProperty("release.storePassword")
                keyAlias = localProperties.getProperty("release.keyAlias")
                keyPassword = localProperties.getProperty("release.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // A debug-signed build is still installable, which is what a phone test
            // needs; it must not be published, because a device that has it can
            // never take an update signed with another key.
            signingConfig = signingConfigs.getByName(if (releaseStore != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/timerAssets"))
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
}

// The exploit is one C file, so it is compiled by a plain clang invocation
// instead of a CMake tree. The output lands in a generated assets directory, so
// the APK always carries the binary built from the sources in this repository.
val timerAssetDir = layout.buildDirectory.dir("generated/timerAssets")
val timerIncludeDir = layout.buildDirectory.dir("generated/timerInclude")
val ndkBin = File(ndkDir, "toolchains/llvm/prebuilt/linux-x86_64/bin/clang")

val timerProfiles = mapOf(
    "6.1.124" to "src/main/cpp/targets/v2352a-6.1.124.h",
    "6.1.57" to "src/main/cpp/targets/v2352a-6.1.57.h",
)
val buildTimerTasks = timerProfiles.map { (profile, header) ->
    val taskSuffix = profile.replace('.', '_')
    val includeDir = timerIncludeDir.map { it.dir(profile) }
    val prepareTargetHeader = tasks.register<Copy>("prepareTargetHeader$taskSuffix") {
        from(header) { rename { "target.h" } }
        into(includeDir)
    }
    tasks.register<Exec>("buildTimer$taskSuffix") {
        group = "build"
        description = "Compiles the $profile exploit with the NDK clang for arm64."
        dependsOn(prepareTargetHeader)
        val output = timerAssetDir.map { it.file("timer-$profile") }
        inputs.file("src/main/cpp/timer.c")
        inputs.file("src/main/cpp/timer_probe.h")
        inputs.file(header)
        outputs.file(output)
        doFirst {
            output.get().asFile.parentFile.mkdirs()
        }
        executable = ndkBin.path
        args = listOf(
            "--target=aarch64-linux-android31",
            "-O2",
            "-std=gnu11",
            "-static",
            "-fno-stack-protector",
            "-fno-pic",
            "-I", includeDir.get().asFile.path,
            "-ffunction-sections",
            "-fdata-sections",
            "src/main/cpp/timer.c",
            "-o", output.get().asFile.path,
            "-Wl,--gc-sections",
            "-Wl,-s",
            "-Wl,--build-id=none",
            "-Wl,-z,norelro",
            "-pthread",
        )
    }
}

val buildTimer by tasks.registering {
    group = "build"
    description = "Compiles every supported kernel profile."
    dependsOn(buildTimerTasks)
}

// The Apache-2.0 duties travel with the APK: the license copy and the notices
// are packaged as assets, so whoever installs the build receives them.
val copyLicenses by tasks.registering(Copy::class) {
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
    from(rootProject.file("LICENSES/Apache-2.0.txt")) { rename { "Apache-2.0.txt" } }
    from(rootProject.file("THIRD_PARTY_NOTICES.md"))
    into(timerAssetDir)
}

val repositoryHygiene by tasks.registering(Exec::class) {
    workingDir = rootDir
    commandLine("python3", "checks/hygiene.py")
}

val timerProbeTestDir = layout.buildDirectory.dir("testTimerProbe")
val compileTimerProbeTest by tasks.registering(Exec::class) {
    group = "verification"
    description = "Compiles the host C test for the timer child probe protocol."
    val out = timerProbeTestDir.map { it.file("timer_probe_test") }
    inputs.file("src/test/c/timer_probe_test.c")
    inputs.file("src/main/cpp/timer_probe.h")
    outputs.file(out)
    doFirst {
        out.get().asFile.parentFile.mkdirs()
    }
    executable = ndkBin.path
    args = listOf(
        "-O2", "-std=gnu11", "-Wall", "-Wextra",
        "-I", "src/main/cpp",
        "src/test/c/timer_probe_test.c",
        "-o", out.get().asFile.path,
    )
}
val testTimerProbe by tasks.registering(Exec::class) {
    group = "verification"
    description = "Runs the host C test for the timer child probe protocol."
    dependsOn(compileTimerProbeTest)
    executable = timerProbeTestDir.get().asFile.resolve("timer_probe_test").path
}

// The APK must not be built on top of failing unit tests. preBuild cannot carry
// this dependency, because the unit test tasks already depend on preBuild.
tasks.matching { it.name == "assembleRelease" }.configureEach {
    dependsOn("testReleaseUnitTest")
}

tasks.named("preBuild").configure {
    dependsOn(repositoryHygiene)
    dependsOn(buildTimer)
    dependsOn(copyLicenses)
    dependsOn(testTimerProbe)
}
