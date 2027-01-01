import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val gjProps = Properties().apply {
    val f = rootProject.file("gamejolt.local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun gjField(key: String): String {
    val v = gjProps.getProperty(key, "").trim().replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$v\""
}

android {
    namespace = "com.burrowbound.theunseen"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.burrowbound.theunseen"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        buildConfigField("String", "GJ_GAME_ID", gjField("game_id"))
        buildConfigField("String", "GJ_PRIVATE_KEY", gjField("private_key"))
        buildConfigField("String", "GJ_TABLE_RESCUED", gjField("table_rescued_id"))
        buildConfigField("String", "GJ_TABLE_NEUTRALIZED", gjField("table_neutralized_id"))
        buildConfigField("String", "GJ_TABLE_GHOST", gjField("table_ghost_id"))
        buildConfigField("String", "GJ_TROPHY_FIRST_CONTACT", gjField("trophy_first_contact"))
        buildConfigField("String", "GJ_TROPHY_LIBERATOR", gjField("trophy_liberator"))
        buildConfigField("String", "GJ_TROPHY_SPECIES_GUARDIAN", gjField("trophy_species_guardian"))
        buildConfigField("String", "GJ_TROPHY_GREAT_ESCAPE", gjField("trophy_great_escape"))
        buildConfigField("String", "GJ_TROPHY_UNUSUAL_BIOLOGY", gjField("trophy_unusual_biology"))
        buildConfigField("String", "GJ_TROPHY_PHANTOM_SUBJECT", gjField("trophy_phantom_subject"))
        buildConfigField("String", "GJ_TROPHY_MACHINE_WHISPERER", gjField("trophy_machine_whisperer"))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    androidResources {
        noCompress += listOf("wav", "ogg", "mp3")
    }

    lint {
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
