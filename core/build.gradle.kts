// Everything that needs no IDE: reading Dragon source, compiler reports and packages.
plugins {
    `java-library`
}

repositories { mavenCentral() }

base { archivesName = "dragon-studio-core" }

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
tasks.test { useJUnitPlatform() }
