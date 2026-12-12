// mediaserviceinterfaces de SmartTube (MediaServiceCore): solo interfaces y datos.
plugins { id("com.android.library") }
val src = "../fuente/MediaServiceCore/mediaserviceinterfaces/src/main"
android {
    namespace = "com.liskovsoft.mediaserviceinterfaces"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    sourceSets["main"].apply {
        java.srcDir(src + "/java")
        kotlin.srcDir(src + "/java")
        res.srcDir(src + "/res")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    implementation(project(":sharedutils"))
    implementation("io.reactivex.rxjava2:rxandroid:2.1.1")
    implementation("io.reactivex.rxjava2:rxjava:2.2.21")
    implementation("androidx.annotation:annotation:1.9.1")
}
