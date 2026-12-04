plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.group12"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.group12"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = true
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
}

tasks.withType<Test>().configureEach {
    systemProperty("epub.test.dir", System.getProperty("epub.test.dir") ?: "")
}

dependencies {
    // Hilt
    implementation(libs.hilt.android)
    annotationProcessor(libs.hilt.compiler)

    // Media3 for TTS & Audiobook playback
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(libs.media3.exoplayer)
    // Room persistence library
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    // EPUB parsing library and HTML helper (exclude xmlpull duplicate class)
    implementation(libs.epublib) {
        exclude(group = "xmlpull", module = "xmlpull")
    }
    implementation(libs.jsoup)
    // Compression utilities for unzip
    implementation(libs.commons.compress)
    // Charset detection for non-UTF-8 EPUB XHTML/NCX resources
    implementation(libs.juniversalchardet)
    // Async disk/network image loading & downsampling
    implementation(libs.glide)
    // Pure-Java Markdown parser for AI chat & notes
    implementation(libs.commonmark)
    // Horizontal pagination view
    implementation(libs.viewpager2)
    // On-device AI (Gemini Nano) via ML Kit GenAI Prompt API
    implementation(libs.mlkit.genai)
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)

    // REST API
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.hilt.testing)
    annotationProcessor(libs.hilt.compiler)
}
