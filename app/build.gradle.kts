plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// مفتاح التوقيع لا يُحفظ في المستودع، بل يُمرَّر عبر متغيرات البيئة.
val keystorePath: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "dz.mawaqit.masjid"
    compileSdk = 35
    defaultConfig {
        applicationId = "dz.mawaqit.masjid"
        minSdk = 24
        targetSdk = 35
        versionCode = 12
        versionName = "1.10.0"
    }
    buildFeatures { buildConfig = true }
    flavorDimensions += "device"
    productFlavors {
        create("mobile") { dimension = "device"; buildConfigField("boolean", "TV", "false") }
        create("tv") { dimension = "device"; buildConfigField("boolean", "TV", "true") }
    }
    signingConfigs {
        if (keystorePath != null) create("release") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS") ?: "mawaqit"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // مرآة Google لـ Maven Central، لأن الأصل يرفض أحيانًا طلبات أجهزة البناء (429)
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
