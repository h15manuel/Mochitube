plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firma de Mochi. En GitHub Actions llega por variables de entorno; en local se puede usar MOCHI_KS.
val ksFile = System.getenv("MOCHI_KS") ?: rootProject.file("../firma/firma.keystore").path

android {
    namespace = "com.mochi.tube"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "com.mochi.tube"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("MOCHI_BUILD")?.toIntOrNull() ?: 0) + 100
        versionName = "3.2.0"
        // ARM de 64 bits (teléfonos) y de 32 (la mayoría de las teles y TV Box) en una sola APK; ABIS permite otras.
        ndk { abiFilters += (System.getenv("ABIS") ?: "arm64-v8a,armeabi-v7a").split(",").map { it.trim() } }
    }
    signingConfigs {
        create("firma") {
            storeFile = file(ksFile)
            storePassword = System.getenv("MOCHI_KS_PASS") ?: ""
            keyAlias = System.getenv("MOCHI_KEY_ALIAS") ?: ""
            keyPassword = System.getenv("MOCHI_KEY_PASS") ?: ""
        }
    }
    buildTypes {
        release {
            // PRUEBA=1 (compilación de prueba en el teléfono): sin R8, que es lo que más memoria gasta.
            val prueba = System.getenv("PRUEBA") == "1"
            isMinifyEnabled = !prueba
            isShrinkResources = !prueba
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("firma")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging { resources { excludes += setOf("META-INF/*.version", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES") } }
    lint { checkReleaseBuilds = false; abortOnError = false }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    // Motor de SmartTube (nucleo/): YouTube por dentro.
    implementation(project(":youtubeapi"))
    implementation(project(":interfaces"))
    implementation(project(":sharedutils"))
    // Mochi Diseño: colores, letra y piezas de todas las Mochi Apps (la tele se arma entera con él).
    implementation(project(":diseno"))
    // Lector del formato nuevo de YouTube (SABR), sacado de SmartTube.
    implementation(project(":sabr"))

    val bom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(bom)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.graphics:graphics-shapes:1.0.1")

    // Reproductor: Media3 (ExoPlayer) con DASH, HLS, sesión para segundo plano y controles.
    val media3 = "1.8.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-database:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-extractor:$media3")

    // Notificaciones inteligentes: mirar la campanita cada tanto aunque la app esté cerrada.
    implementation("androidx.work:work-runtime-ktx:2.10.5")

    // Código QR para entrar con la cuenta en la tele.
    implementation("com.google.zxing:core:3.5.3")

    // Pruebas de JVM (lo que no depende de Android: enlaces, textos, arreglo del MPD).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // el de Android está vacío en las pruebas
}
