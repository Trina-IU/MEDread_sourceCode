import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.example.med_sample"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.med_sample"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // * Ensure native libraries for popular ABIs are packaged (fixes PyTorch missing libs)
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        }
        
        // * Read ML_API_KEY from local.properties with fallback (supports both ML_API_KEY and GEMINI_API_KEY for compatibility)
        val localProperties = Properties()
        val localPropertiesFile = rootProject.file("local.properties")
        if (localPropertiesFile.exists()) {
            localProperties.load(FileInputStream(localPropertiesFile))
        }
        val mlApiKey = localProperties.getProperty("ML_API_KEY") ?: localProperties.getProperty("GEMINI_API_KEY") ?: ""
        
        // * Fallback to hardcoded key if local.properties fails
        val finalApiKey = if (mlApiKey.isNotEmpty()) mlApiKey else "AIzaSyCe4hFIhUYbV6KhncpGBsthEmLn_D4ga4U"
        buildConfigField("String", "ML_API_KEY", "\"$finalApiKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    
    lint {
        abortOnError = false
        checkReleaseBuilds = false
        ignoreWarnings = true
    }

    applicationVariants.all {
        val variant = this
        outputs.all {
            val output = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
            output.outputFileName = "MedRead-${variant.name}.apk"
        }
    }

    packaging {
        resources {
            pickFirsts.add("META-INF/INDEX.LIST")
            pickFirsts.add("META-INF/*.kotlin_module")
            pickFirsts.add("META-INF/DEPENDENCIES")
        }
        jniLibs {
            pickFirsts.add("**/libc++_shared.so")
        }
    }
}

dependencies {
    // * Core Android dependencies
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.activity:activity:1.8.2")

    // * Firebase dependencies
    implementation(platform("com.google.firebase:firebase-bom:33.10.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
    implementation("com.google.firebase:firebase-database") // ! Added missing Firebase Realtime Database
    implementation("com.squareup.okhttp3:okhttp:4.12.0") // * HTTP client for ML model API calls
    implementation("com.google.code.gson:gson:2.10.1") // * JSON parsing for ML model API
    // * Google Play Services base (required by some ML Kit components on device)
    implementation("com.google.android.gms:play-services-base:18.5.0")

    // Note: Keep Firebase's default protobuf-lite deps intact to avoid runtime conflicts

    // * Camera dependencies (missing from original build)
    implementation("androidx.camera:camera-core:1.4.0")
    implementation("androidx.camera:camera-camera2:1.4.0")
    implementation("androidx.camera:camera-lifecycle:1.4.0")
    implementation("androidx.camera:camera-view:1.4.0")

    // * Room database dependencies (missing from original build)
    implementation("androidx.room:room-runtime:2.5.2")
    annotationProcessor("androidx.room:room-compiler:2.5.2")

    // * ML Kit OCR
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // * ML Kit Digital Ink Recognition (handwriting strokes)
    implementation("com.google.mlkit:digital-ink-recognition:18.1.0")

    // * Google Cloud Vision via REST (avoid gRPC/protobuf conflicts)
    implementation("com.google.auth:google-auth-library-oauth2-http:1.19.0")
    implementation("com.google.auth:google-auth-library-credentials:1.19.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")

    // * TensorFlow Lite for enhanced OCR
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
    implementation("org.tensorflow:tensorflow-lite-metadata:0.4.4")
    implementation("org.tensorflow:tensorflow-lite-select-tf-ops:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-gpu:2.16.1")
    // * PyTorch DISABLED - Using ML Kit + Firestore for ML learning instead
    // implementation("org.pytorch:pytorch_android:2.1.0")
    // implementation("org.pytorch:pytorch_android_torchvision:2.1.0")

    // ! OpenCV for image preprocessing - CRITICAL for OCR accuracy fix
    implementation(project(":sdk"))

    // * Tesseract OCR (used by existing scan functionality)
    implementation("com.rmtheis:tess-two:9.1.0")

    // Guava for ListenableFuture used by some utilities
    implementation("com.google.guava:guava:32.1.2-android")

    // * Work manager
    implementation("androidx.work:work-runtime:2.9.0")

    // * Image loading
    implementation("com.github.bumptech.glide:glide:4.16.0")

    // * Testing dependencies
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}

// The app now relies on an already-packaged asset: cnn_handwritten_latest_model.tflite
