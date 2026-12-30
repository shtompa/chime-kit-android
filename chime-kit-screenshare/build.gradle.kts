plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "com.chimekit.screenshare"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
    }

    publishing {
        singleVariant("release")
    }
}

dependencies {
    api(project(":chime-kit"))
}

publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = providers.gradleProperty("chimeKitGroupId").get()
            artifactId = "screenshare"
            version = providers.gradleProperty("chimeKitVersion").get()

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}
