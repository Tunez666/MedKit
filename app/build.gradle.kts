plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.kotlin)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}
android {
    namespace = "com.tunez.medkit"
    compileSdk = 36
    testOptions.unitTests.isIncludeAndroidResources = true
    sourceSets["test"].resources.srcDir("schemas")
    defaultConfig {
        applicationId = "com.tunez.medkit"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "0.3.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(libs.activity)
    implementation(libs.material)
    implementation(libs.icons)
    implementation(libs.nav)
    implementation(libs.vm)
    implementation(libs.room)
    implementation(libs.hilt)
    implementation(libs.store)
    implementation(libs.work)
    ksp(libs.compiler)
    ksp(libs.processor)
    testImplementation(libs.junit)
    testImplementation(libs.ui)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.ui)
    androidTestImplementation(libs.runner)
}

tasks.withType<Test>().configureEach {
    System.getProperty("robolectric.dependency.dir")?.let { systemProperty("robolectric.dependency.dir", it) }
}
