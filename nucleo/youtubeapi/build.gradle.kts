// youtubeapi de SmartTube (MediaServiceCore): Inicio, búsqueda, cuenta, formatos de video, SponsorBlock.
plugins { id("com.android.library") }
val src = "../fuente/MediaServiceCore/youtubeapi/src/main"
android {
    namespace = "com.liskovsoft.youtubeapi"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    sourceSets["main"].apply {
        java.srcDir(src + "/java")
        kotlin.srcDir(src + "/java")
        res.srcDir(src + "/res")
        assets.srcDir(src + "/assets")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    implementation(project(":commonsio"))
    implementation(project(":sharedutils"))
    api(project(":interfaces"))
    implementation("com.squareup.retrofit2:retrofit:2.5.0")
    implementation("com.squareup.retrofit2:converter-gson:2.5.0")
    implementation("com.google.code.gson:gson:2.8.2")
    implementation("com.jayway.jsonpath:json-path:2.4.0")
    implementation("com.google.net.cronet:cronet-okhttp:0.1.0")
    implementation("org.chromium.net:cronet-api:105.5195.68")
    api("io.reactivex.rxjava2:rxandroid:2.1.1")
    api("io.reactivex.rxjava2:rxjava:2.2.21")
    implementation("androidx.annotation:annotation:1.9.1")
    // V8 para resolver las firmas de los videos (igual que la versión F-Droid de SmartTube).
    implementation("com.eclipsesource.j2v8:j2v8:6.2.1@aar")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.github.florianingerl.util:regex:1.1.11")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("com.grack:nanojson:1.7")
}
