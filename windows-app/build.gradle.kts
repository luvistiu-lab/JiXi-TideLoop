import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared-core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
}

compose.desktop {
    application {
        mainClass = "app.lexiflow.windows.MainKt"
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe
            )
            packageName = "JiXi-TideLoop"
            packageVersion = "1.0.0"
            description = "JiXi TideLoop Native Windows English Learning Studio"
            vendor = "JiXi TideLoop"
            modules("java.instrument", "java.management", "java.naming", "java.prefs", "java.sql", "jdk.crypto.ec", "jdk.unsupported")
            windows {
                iconFile.set(project.file("src/main/resources/tideloop.ico"))
                menuGroup = "JiXi TideLoop"
                shortcut = true
                dirChooser = true
                upgradeUuid = "8f4b2c10-6a9e-4d3b-9e71-2b5c8a1f3d90"
            }
        }
    }
}
