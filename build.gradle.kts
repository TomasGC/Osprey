buildscript {
    dependencies {
        constraints {
            // The Android Gradle Plugin 9.5.3 brings Guava 33.4.0, affected by GHSA-xxph-c9ww-hj94 (fixed in 33.7.2).
            // Remove once the AGP ships a Guava of 33.7.2 or later; look again on 2027-01-05.
            classpath("com.google.guava:guava:33.8.0-jre")
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.detekt)
}

// The root project has no sources: detekt reads its own scripts and the settings script (#107).
detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    source.setFrom("$projectDir/build.gradle.kts", "$projectDir/settings.gradle.kts")
}

// Every test runs in English, whatever the machine's language is: a screen takes the system language until a
// language is saved, and a test that finds a button by its text must not depend on who runs it (#218).
subprojects {
    tasks.withType<Test>().configureEach {
        jvmArgs("-Duser.language=en", "-Duser.country=US")
    }
}
