pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "MochiTube"

// El motor de SmartTube se baja aparte (nucleo/fuentes.sh) y se compila con nuestros propios build.gradle.kts.
if (!file("nucleo/fuente/MediaServiceCore/youtubeapi").exists()) {
    throw GradleException("Falta el motor de SmartTube: corré mochi-tube/nucleo/fuentes.sh antes de compilar.")
}
include(":app", ":diseno", ":sabr", ":interfaces", ":youtubeapi", ":sharedutils", ":commonsio")
project(":interfaces").projectDir = file("nucleo/interfaces")
project(":youtubeapi").projectDir = file("nucleo/youtubeapi")
project(":sharedutils").projectDir = file("nucleo/sharedutils")
project(":commonsio").projectDir = file("nucleo/commonsio")
