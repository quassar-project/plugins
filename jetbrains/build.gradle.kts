plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "io.quassar"
version = "0.1.0"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    intellijPlatform {
        val platformPath = providers.gradleProperty("platformPath")
        if (platformPath.isPresent) local(platformPath.get()) else intellijIdea("2026.3")
    }
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java { sourceCompatibility = JavaVersion.VERSION_25; targetCompatibility = JavaVersion.VERSION_25 }
tasks.withType<JavaCompile> { options.release.set(25) }
tasks.test { useJUnitPlatform() }
intellijPlatform {
    pluginConfiguration {
        ideaVersion { sinceBuild = "263" }
    }
}
