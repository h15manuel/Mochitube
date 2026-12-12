// sharedutils de SmartTube (SharedModules): red (OkHttp/Cronet), preferencias, ayudas.
plugins { id("com.android.library") }
val src = "../fuente/SharedModules/sharedutils/src/main"
android {
    namespace = "com.liskovsoft.sharedutils"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    sourceSets["main"].apply {
        java.srcDir(src + "/java")
        kotlin.srcDir(src + "/java")
        res.srcDir(src + "/res")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { buildConfig = true } // OkHttpCommons lee BuildConfig.DEBUG
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    api(project(":commonsio"))
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.preference:preference:1.2.1")
    // Versiones de SmartTube (constants.gradle): OkHttp 3.12 es la que espera todo el motor.
    api("com.squareup.okhttp3:okhttp:3.12.13")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:3.12.13")
    implementation("com.squareup.okhttp3:logging-interceptor:3.12.13")
    implementation("com.squareup.okhttp3:okhttp-brotli:4.1.0") { exclude(group = "com.squareup.okhttp3", module = "okhttp") }
    implementation("com.localebro:okhttpprofiler:1.0.8") { exclude(group = "com.squareup.okhttp3", module = "okhttp") }
    implementation("org.chromium.net:cronet-api:105.5195.68")
    implementation("org.chromium.net:cronet-embedded:105.5195.68")
    implementation("com.google.code.gson:gson:2.8.2")
    implementation("io.reactivex.rxjava2:rxandroid:2.1.1")
    implementation("io.reactivex.rxjava2:rxjava:2.2.21")
    implementation("com.jakewharton:disklrucache:2.0.2")
    implementation("info.guardianproject.netcipher:netcipher:2.1.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("dnsjava:dnsjava:2.1.9")
}
