// Lector de SABR (el formato nuevo de YouTube): el de SmartTube 32.99 pasado a Media3. Ver README.md de esta carpeta.
plugins { id("com.android.library") }
android {
    namespace = "com.mochi.sabr"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26; consumerProguardFiles("consumer-rules.pro") }
    // «generado»: las clases de los .proto (protoc, java lite). Van hechas para no depender de un complemento de Gradle.
    sourceSets["main"].java.srcDir("src/main/generado")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    val media3 = "1.8.0"
    implementation(project(":youtubeapi"))
    implementation(project(":interfaces"))
    implementation(project(":sharedutils"))
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-extractor:$media3")
    implementation("com.google.protobuf:protobuf-javalite:4.36.2")
    implementation("androidx.annotation:annotation:1.9.1")
}
