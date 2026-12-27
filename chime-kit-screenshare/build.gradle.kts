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
            groupId = "com.shtompa.chimekit"
            artifactId = "chime-kit-screenshare"
            version = "1.1.0"

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}
