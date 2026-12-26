import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.pentasax"
version = "1.0.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
}

compose.desktop {
    application {
        mainClass = "com.pentasax.desktop.MainKt"

        nativeDistributions {
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Dmg,
                TargetFormat.Deb,
                TargetFormat.Rpm
            )
            packageName = "Penta Sax"
            packageVersion = "1.0.0"
            description = "Estudio de partituras, reproducción de vientos y afinador cromático en tiempo real para saxofón alto, trompeta y trombón."
            vendor = "Penta Sax"

            windows {
                menuGroup = "Penta Sax"
                upgradeUuid = "4c8c78a1-8e2d-4c4b-9e6a-5a1f3d7b9c21"
                shortcut = true
            }
            macOS {
                bundleID = "com.pentasax.desktop"
            }
            linux {
                packageName = "penta-sax"
                menuGroup = "AudioVideo"
                appCategory = "AudioVideo"
                shortcut = true
                debMaintainer = "pentasax@localhost"
                rpmLicenseType = "MIT"
            }
        }
    }
}
