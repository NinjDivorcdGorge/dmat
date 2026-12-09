import java.util.Properties
import java.security.MessageDigest
import groovy.json.JsonSlurper

plugins {
    id("com.android.application") version "9.3.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0"
}

val releaseProperties = Properties().apply {
    rootProject.file("release.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}
val signingFields = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val hasReleaseSigning = signingFields.all { !releaseProperties.getProperty(it).isNullOrBlank() }
require(releaseProperties.isEmpty || hasReleaseSigning) {
    "Set all four signing fields in release.properties."
}

android {
    namespace = "org.dmatprep.practice"
    compileSdk = 37

    defaultConfig {
        applicationId = "org.dmatprep.practice"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) create("release") {
            storeFile = rootProject.file(releaseProperties.getProperty("storeFile"))
            storePassword = releaseProperties.getProperty("storePassword")
            keyAlias = releaseProperties.getProperty("keyAlias")
            keyPassword = releaseProperties.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.room:room-runtime:2.8.4")
    annotationProcessor("androidx.room:room-compiler:2.8.4")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val practicePdf = layout.projectDirectory.file("src/main/assets/dmat-prep.pdf")
val pdfIndex = layout.projectDirectory.file("src/main/assets/pdf-bank.json")
val verifyPracticePdf = tasks.register("verifyPracticePdf") {
    doLast {
        val pdf = practicePdf.asFile
        check(pdf.isFile) {
            "Place the September 2026 dMAT preparatory booklet at app/src/main/assets/dmat-prep.pdf. See docs/SETUP.md."
        }
        val expected = (JsonSlurper().parse(pdfIndex.asFile) as Map<*, *>)["sha256"]
        val actual = MessageDigest.getInstance("SHA-256").digest(pdf.readBytes()).joinToString("") { "%02x".format(it) }
        check(actual == expected) { "The dMAT PDF does not match the bundled question index. See docs/SETUP.md." }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(verifyPracticePdf) }
