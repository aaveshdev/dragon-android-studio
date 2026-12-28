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
}
