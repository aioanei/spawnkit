plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.ktor)
}

// Match the Kotlin Toolchain's release=11 whatever JDK runs Gradle (for example an IDE's JDK 25), so the server's
// classes load in the Java 21 test JVM.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

group = "dev.spawnkit"
version = "1.0.0"
application {
    mainClass = "dev.spawnkit.ApplicationKt"
}

sourceSets.main { resources.srcDir(rootProject.tasks.named("bundleWebPlayer")) }

dependencies {
    implementation(project(":core:editing"))
    implementation(project(":core:gameplay"))
    implementation(project(":ai"))
    implementation(libs.slf4j.simple)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverCio)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.sqlite.jdbc)
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.kotlin.testJunit)
}
