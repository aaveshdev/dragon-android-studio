import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType

plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.5.0"
}

group = "org.dragonlang"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    implementation(project(":core"))
    intellijPlatform {
        // Android Studio is built on this IDE, and the plugin uses nothing that only Android Studio has.
        val studioDir = providers.gradleProperty("studioDir")
        if (studioDir.isPresent) local(studioDir) else intellijIdeaCommunity("2024.2.4")
        pluginVerifier()
        zipSigner()
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile> { options.encoding = "UTF-8" }

intellijPlatform {
    instrumentCode = false
    buildSearchableOptions = false
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "242"
            untilBuild = provider { null }
        }
    }
    // `verifyPlugin` looks for calls that other IDE versions do not have or do not allow.
    pluginVerification {
        // The oldest version the plugin supports, and the last one with a Community edition.
        ides {
            ide(IntelliJPlatformType.IntellijIdeaCommunity, "2024.2.4")
            ide(IntelliJPlatformType.IntellijIdeaCommunity, "2025.2")
        }
    }
    // `signPlugin` needs these two files, which stay on your computer. The README says how to make them.
    signing {
        certificateChainFile = layout.projectDirectory.file("chain.crt")
        privateKeyFile = layout.projectDirectory.file("private.pem")
    }
}