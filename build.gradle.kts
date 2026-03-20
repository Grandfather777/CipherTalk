// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    // Other plugins like android.application...

    // Use the version that matches your Kotlin version (2.0.21)
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
    id ("com.google.protobuf") version "0.9.4" apply false
}
