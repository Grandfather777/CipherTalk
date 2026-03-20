val room_version = "2.8.4"

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    id("com.google.protobuf")
    id("com.google.devtools.ksp")
}

protobuf {
    protoc {
        // Match the runtime version for binary compatibility
        artifact = "com.google.protobuf:protoc:3.11.4"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("java") {
                    // This forces your own .proto files to generate Lite code
                    option("lite")
                }
            }
        }
    }
}

android {
    namespace = "com.example.massageapp"
    compileSdk = 36

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            // Prevents conflicts with various library license files
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    defaultConfig {
        applicationId = "com.example.massageapp"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.security.crypto)

    // Database & Encryption
    implementation("net.zetetic:android-database-sqlcipher:4.5.3")
    implementation("androidx.sqlite:sqlite:2.1.0")

    // Signal Protocol (Crucial Exclusions)
    implementation(libs.signal.protocol.java) {
        // Stop LibSignal from pulling in the "Full" version or older Lite versions
        exclude(group = "com.google.protobuf", module = "protobuf-java")
        exclude(group = "com.google.protobuf", module = "protobuf-javalite")
    }

    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // THE ONLY PROTOBUF RUNTIME ALLOWED
    implementation("com.google.protobuf:protobuf-javalite:3.11.4")

    // Room (Crucial Exclusions)
    implementation("androidx.room:room-runtime:$room_version")
    implementation("androidx.room:room-ktx:$room_version")
    implementation("androidx.room:room-paging:$room_version")
    implementation("androidx.room:room-rxjava2:$room_version")
    implementation("androidx.room:room-rxjava3:$room_version")
    implementation("androidx.room:room-guava:$room_version") {
        // Room-Guava is famous for sneaking in the "Full" protobuf-java
        exclude(group = "com.google.protobuf", module = "protobuf-java")
    }
    implementation(libs.androidx.runtime.android)

    // KSP compiler
    ksp("androidx.room:room-compiler:$room_version")

    // Testing
    testImplementation(libs.junit)
    testImplementation("androidx.room:room-testing:$room_version")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    implementation("com.google.code.gson:gson:2.10.1")
}


// Global Resolution Strategy: The "Sledgehammer"
configurations.all {
    resolutionStrategy {
        // 1. Force everything to 3.11.4 Lite
        force("com.google.protobuf:protobuf-javalite:3.11.4")

        // 2. If any library asks for "Full" protobuf, swap it for "Lite" 3.11.4
        dependencySubstitution {
            substitute(module("com.google.protobuf:protobuf-java"))
                .using(module("com.google.protobuf:protobuf-javalite:3.11.4"))

            // Handle the legacy "protobuf-lite" module name too
            substitute(module("com.google.protobuf:protobuf-lite"))
                .using(module("com.google.protobuf:protobuf-javalite:3.11.4"))
        }
    }
}