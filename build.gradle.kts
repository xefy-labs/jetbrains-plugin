import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  id("java")
  id("org.jetbrains.kotlin.jvm") version "2.3.0"
  id("org.jetbrains.intellij.platform") version "2.19.0"
}

group = "io.xefy"
version = "0.1.0"

repositories {
  mavenCentral()

  intellijPlatform {
    defaultRepositories()
    intellijDependencies()
  }
}

dependencies {
  intellijPlatform {
    intellijIdea("2026.2.1")
    val localPrismio = file("../../Prismio/jetbrains-plugin/build/distributions/prismio-jetbrains-0.3.0.zip")
    if (localPrismio.exists()) {
      localPlugin(localPrismio)
    }
    testFramework(TestFrameworkType.Platform)

    pluginVerifier()
    zipSigner()
  }
  testImplementation("junit:junit:4.13.2")
}

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(26)
  }
  sourceCompatibility = JavaVersion.VERSION_25
  targetCompatibility = JavaVersion.VERSION_25
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_25)
    apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_1)
    languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_1)
  }
}

tasks.withType<JavaCompile>().configureEach {
  options.release = 25
}

tasks.withType<Test>().configureEach {
  System.getProperty("xefy.home")?.let { systemProperty("xefy.home", it) }
}

intellijPlatform {
  buildSearchableOptions = false
  projectName = project.name

  pluginConfiguration {
    ideaVersion {
      sinceBuild = "262"
    }
  }
}
