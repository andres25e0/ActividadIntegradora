import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

fun leerPropiedades(nombre: String) = Properties().apply {
    val archivo = rootProject.file(nombre)
    if (archivo.exists()) {
        archivo.inputStream().use { load(it) }
    }
}

// local.properties y keystore.properties no se suben al repositorio (.gitignore).
val localProperties = leerPropiedades("local.properties")
val firmaProperties = leerPropiedades("keystore.properties")

// URL del intermediario (Google Apps Script) que guarda la clave de OpenAI del lado del servidor.
// No es un secreto: la clave de OpenAI nunca se incluye en el APK.
val tustudioApiUrl = localProperties.getProperty("TUSTUDIO_API_URL", "").trim()
fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

android {
    namespace = "com.example.ep3"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.ep3"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_URL", quoted(tustudioApiUrl))
    }

    signingConfigs {
        if (firmaProperties.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(firmaProperties.getProperty("storeFile"))
                storePassword = firmaProperties.getProperty("storePassword")
                keyAlias = firmaProperties.getProperty("keyAlias")
                keyPassword = firmaProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            // La optimización con R8 de la plantilla cerraba la versión release al usar corrutinas
            // (IllegalAccessError), por eso se desactiva.
            optimization {
                enable = false
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)

    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.google.id)
}
