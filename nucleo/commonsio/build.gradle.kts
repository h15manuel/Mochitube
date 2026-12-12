// commons-io 2.8.0 adaptado por SmartTube para Android viejo.
plugins { id("com.android.library") }
val src = "../fuente/SharedModules/commons-io-2.8.0/src/main"
android {
    namespace = "org.apache.commons.commonsio"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    sourceSets["main"].apply { java.srcDir(src + "/java") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
