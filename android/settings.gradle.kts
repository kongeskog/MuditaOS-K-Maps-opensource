import java.util.Properties

pluginManagement {
    repositories {
        google()
        mavenLocal()
        mavenCentral()
        gradlePluginPortal()
    }
}

gradle.beforeProject {
    val localPropertiesFile = rootDir.resolve("local.properties")
    val localProperties = Properties()

    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { localProperties.load(it) }
    }

    extra["muditaUsername"] = localProperties.getProperty("mudita_repo_username")
        ?: System.getenv("ARTIFACTORY_USERNAME")
    extra["muditaPassword"] = localProperties.getProperty("mudita_repo_password")
        ?: System.getenv("ARTIFACTORY_PASSWORD")
    extra["muditaRepoUrl"] = localProperties.getProperty("mudita_nexus_repo_url")
        ?: System.getenv("MUDITA_PRIVATE_REPOSITORY_URL")
}

include(":app")
include(":MapJava")
include(":MapApi")

include(":pagination")
project(":pagination").projectDir = File(rootProject.projectDir, "compose/pagination")

include(":data")
project(":data").projectDir = File(rootProject.projectDir, "compose/data")

include(":common")
project(":common").projectDir = File(rootProject.projectDir, "compose/common")

File(rootProject.projectDir, "compose/screens")
    .listFiles()
    ?.forEach { moduleFile ->
        val moduleName = ":${moduleFile.name}"
        include(moduleName)
        project(moduleName).projectDir = moduleFile
    }

include(":frontitude")
