import com.xuncorp.spw.workshop.gradle.PluginPermission
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java-library")
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
    id("org.jetbrains.kotlin.kapt") version "2.4.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20"
    id("com.xuncorp.spw.workshop") version "0.1.0-dev25"
}

group = "dev.spw"
version = "1.1.1"

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_25
        freeCompilerArgs.add("-jvm-default=no-compatibility")
    }
}

dependencies {
    // Host-provided dependencies must not be packaged into the mod.
    compileOnly(kotlin("stdlib"))
    compileOnly("com.github.Moriafly.spw-workshop-api:spw-workshop-api:0.1.0-dev25")
    kapt("com.github.Moriafly.spw-workshop-api:spw-workshop-api:0.1.0-dev25")
    compileOnly("org.pf4j:pf4j:3.12.0")
    kapt("org.pf4j:pf4j:3.12.0")

    compileOnly("org.jetbrains.compose.runtime:runtime-desktop:1.13.0")
    compileOnly("org.jetbrains.compose.foundation:foundation-desktop:1.13.0")
    compileOnly("org.jetbrains.compose.ui:ui-desktop:1.13.0")
    compileOnly("io.github.moriafly:salt-ui:3.1.0")

    testImplementation(kotlin("stdlib"))
    testImplementation("com.github.Moriafly.spw-workshop-api:spw-workshop-api:0.1.0-dev25")
    testImplementation("org.jetbrains.compose.runtime:runtime-desktop:1.13.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

spmod {
    PluginClass = "dev.spw.bravais.MainPlugin"
    PluginId = "dev.spw.bravais"
    PluginName = "SPW Bravais Wall"
    PluginDescription = "SPW 拼贴封面墙与平面 Coverflow"
    PluginVersion = project.version.toString()
    PluginOpenSourceUrl = "https://github.com/y0rh4p0d/SPW-BravaisWall"
    PluginProvider = "y0rh4p0d"
    PluginHasConfig = true
    PluginPermissions = listOf(
        PluginPermission.LIBRARY_READ,
        PluginPermission.CLASS_TRANSFORM
    )
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("file.encoding", "UTF-8")
    testLogging {
        events("passed", "failed", "skipped")
    }
}
