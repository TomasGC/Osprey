plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kover)
    alias(libs.plugins.detekt)
    // The job queue helpers of the controller tests are shared with the :desktop and :app tests.
    `java-test-fixtures`
}

kotlin {
    jvmToolchain(21)
}

// The controllers are the state both apps show: they use Compose state, so they cannot live in :core. They compile
// against the Compose runtime but do not bring one: each app supplies its own (Compose Multiplatform on the desktop,
// the Android Compose BOM on Android). A second runtime from here would put the same classes on the Android classpath
// twice.
dependencies {
    api(project(":core"))
    compileOnly(libs.compose.runtime)
    implementation(libs.kotlinx.coroutines.core)

    testFixturesApi(project(":core"))
    testFixturesCompileOnly(libs.compose.runtime)
    testFixturesImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.compose.runtime)
    testImplementation(libs.junit)
    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.kotlinx.coroutines.test)
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    source.setFrom("$projectDir/src", "$projectDir/build.gradle.kts")
}

// The report Condor's coverage gate reads merges every module (`merged`, see :app).
kover {
    currentProject {
        createVariant("merged") {
            add("jvm")
        }
        sources {
            excludedSourceSets.add("testFixtures")
        }
    }
}
