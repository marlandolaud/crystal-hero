import com.android.build.api.variant.HasUnitTestBuilder

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    jacoco
}

android {
    namespace = "com.crystallistings.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.crystallistings.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    buildFeatures {
        compose = true
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variantBuilder ->
        (variantBuilder as HasUnitTestBuilder).enableUnitTest = false
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":smb"))
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.core)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.video)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Integration tests: the real activity and Compose UI, run on the JVM by Robolectric.
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(composeBom)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)

    // UI tests on a device or emulator.
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.androidx.test.espresso.intents)
}

// Robolectric under JaCoCo needs classes without location info kept.
tasks.withType<Test>().configureEach {
    configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

// Generated code, plus the CameraX and ExoPlayer adapters: they need a real camera and video decoder, so they are
// covered by device tests (TakePhotosDeviceTest, RecordVideoDeviceTest, PlayVideoDeviceTest) rather than on the JVM.
// Everything else counts toward coverage.
val coverageExclusions = listOf(
    "**/R.class",
    "**/R$*.class",
    "**/BuildConfig.*",
    "**/Manifest*.*",
    "**/ComposableSingletons*",
    "**/camera/CameraXCamera*",
    "**/player/ExoVideoPlayer*",
)

val jacocoClassDirs = layout.buildDirectory.map { build ->
    files(build.dir("tmp/kotlin-classes/debug"))
        .asFileTree.matching { exclude(coverageExclusions) }
}
val jacocoExecData = layout.buildDirectory.file("jacoco/testDebugUnitTest.exec")
val jacocoSources = files("src/main/kotlin")

val jacocoTestReport = tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(jacocoClassDirs)
    sourceDirectories.setFrom(jacocoSources)
    executionData.setFrom(jacocoExecData)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// Coverage gate: the build fails below 90% line coverage.
val jacocoTestCoverageVerification =
    tasks.register<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
        dependsOn("testDebugUnitTest")
        classDirectories.setFrom(jacocoClassDirs)
        sourceDirectories.setFrom(jacocoSources)
        executionData.setFrom(jacocoExecData)
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = "0.90".toBigDecimal()
                }
            }
        }
    }

tasks.named("check") {
    dependsOn(jacocoTestReport, jacocoTestCoverageVerification)
}

// End-to-end flows: install the debug app and run every flow in /maestro on the connected device.
tasks.register<Exec>("maestroTest") {
    group = "verification"
    description = "Runs the Maestro flows in /maestro against the connected device."
    dependsOn("installDebug")
    workingDir = rootProject.projectDir
    val maestro = File(System.getProperty("user.home"), ".maestro/bin/maestro")
    commandLine(if (maestro.exists()) maestro.path else "maestro", "test", "maestro")
}

// connectedDebugAndroidTest uninstalls the app when it finishes, so Maestro's install must come after it.
tasks.configureEach {
    if (name == "installDebug") mustRunAfter("connectedDebugAndroidTest")
}
