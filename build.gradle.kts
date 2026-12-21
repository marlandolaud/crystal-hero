plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.pitest) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
}

// Every JVM check: domain unit tests + coverage + mutation, the SMB client against Samba in Docker + coverage,
// app Robolectric tests + coverage.
tasks.register("jvmChecks") {
    group = "verification"
    description = "Unit and integration tests on the JVM, with coverage and mutation gates."
    dependsOn(":domain:check", ":domain:pitest", ":smb:check", ":app:check")
}

// Everything, including the emulator: Compose UI tests on a device, then Maestro flows.
tasks.register("allTests") {
    group = "verification"
    description = "jvmChecks, then Compose UI tests and Maestro flows on a running emulator."
    dependsOn("jvmChecks", ":app:connectedDebugAndroidTest", ":app:maestroTest")
}
