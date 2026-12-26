
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:8.13.2")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.22")
    }
}

// Explicit build input: -Pdiauto.edition=zeekr builds ZeeAuto. Branch names never change an APK.
val edition = providers.gradleProperty("diauto.edition").getOrElse("standard")
require(edition in setOf("standard", "zeekr")) {
    "Unknown diauto.edition '$edition'; choose standard or zeekr"
}
extra["diautoEdition"] = edition
