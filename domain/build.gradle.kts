plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.pitest)
    jacoco
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    // Reads the PDFs the app writes back, to check what is in them.
    testImplementation(libs.pdfbox)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// Coverage gate: the build fails below 90% line coverage.
tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

// Mutation gate: the build fails if fewer than 90% of mutants are killed.
pitest {
    junit5PluginVersion.set(libs.versions.pitestJunit5)
    targetClasses.set(listOf("com.crystallistings.domain.*"))
    mutationThreshold.set(90)
    // Kotlin's compiler-inserted null checks aren't behaviour; mutating them only adds noise.
    avoidCallsTo.set(setOf("kotlin.jvm.internal"))
    timestampedReports.set(false)
    outputFormats.set(listOf("HTML", "XML"))
}
