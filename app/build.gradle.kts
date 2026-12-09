plugins { id("com.android.application") }

android {
    namespace = "com.printapp.questlist"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.printapp.questlist"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "2.0"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
