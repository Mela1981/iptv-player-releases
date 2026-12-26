import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

// Misma numeración que la app Android: 1.0.<número de compilación de GitHub>.
val appVersion = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("uk.co.caprica:vlcj:4.8.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
}

kotlin {
    jvmToolchain(17)
}

compose.desktop {
    application {
        mainClass = "mm.iptv.desktop.MainKt"
        jvmArgs += listOf("-Dmm.version=$appVersion", "-Xmx1g")

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "MM IPTV"
            packageVersion = appVersion
            description = "MM IPTV - TV en vivo, películas y series"
            vendor = "MM IPTV"
            copyright = "GPL-3.0-or-later. Basado en OpenTV."
            // VLC (libvlc + plugins) lo agrega el workflow en resources/windows/vlc
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            modules("java.naming", "java.net.http", "java.sql", "jdk.crypto.ec", "jdk.unsupported", "java.management")
            windows {
                iconFile.set(project.file("icons/mm.ico"))
                menuGroup = "MM IPTV"
                shortcut = true
                menu = true
                dirChooser = true
                perUserInstall = true
                // Fijo para siempre: permite instalar una versión nueva encima de la anterior
                upgradeUuid = "6f1c2b7e-3a4d-4e8f-9b21-0d5c7a9e4f11"
            }
        }
    }
}
