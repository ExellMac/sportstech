import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sportstech.mvp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sportstech.mvp"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { viewBinding = true }
    // MediaPipe carga el modelo mediante AssetManager: no comprimir los archivos .task.
    androidResources { noCompress += "task" }
    packaging {
        resources.excludes += setOf("/META-INF/AL2.0", "/META-INF/LGPL2.1")
    }
}

/** Requiere internet durante la compilación; después el APK funciona sin conexión. */
val modelTarget = layout.projectDirectory.file("src/main/assets/pose_landmarker_lite.task").asFile
val downloadPoseModel by tasks.registering {
    group = "preparación"
    description = "Descarga el modelo MediaPipe Lite oficial para empaquetarlo en el APK"
    outputs.file(modelTarget)
    doLast {
        if (!modelTarget.isFile || modelTarget.length() < 1_000_000) {
            modelTarget.parentFile.mkdirs()
            val url = URL("https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task")
            val temp = modelTarget.resolveSibling("pose_landmarker_lite.task.download")
            try {
                val connection = url.openConnection().apply { connectTimeout = 30000; readTimeout = 120000 }
                connection.getInputStream().use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
                require(temp.length() > 1_000_000) { "Modelo descargado demasiado pequeño" }
                if (!temp.renameTo(modelTarget)) { temp.copyTo(modelTarget, overwrite = true); temp.delete() }
            } catch (e: Exception) {
                temp.delete()
                throw org.gradle.api.GradleException("No se pudo obtener pose_landmarker_lite.task. Comprueba la conexión a internet. URL: $url", e)
            }
        }
    }
}
// Registrar como dependencia de tareas que usan assets: útil tanto en Android Studio como en CI.
tasks.named("preBuild").configure { dependsOn(downloadPoseModel) }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(downloadPoseModel) }

dependencies {
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.mediapipe:tasks-vision:0.10.35")
    testImplementation("junit:junit:4.13.2")
}
