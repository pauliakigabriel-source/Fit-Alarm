plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.fitalarm.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fitalarm.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            // Para publicar, habilite o R8 e adicione as regras do MediaPipe em proguard-rules.pro
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    androidResources { noCompress += listOf("task", "tflite") }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}

// ---------------------------------------------------------------------------
// Modelo de pose do MediaPipe (processamento 100% local no aparelho).
// Baixado uma única vez para src/main/assets durante o build.
// Padrão: lite (rápido). Para mais precisão: ./gradlew assembleDebug -PposeModel=full
// Sem internet? Baixe manualmente (veja o README) e salve em src/main/assets.
// ---------------------------------------------------------------------------
val poseModel: String = (findProperty("poseModel") as String?) ?: "lite"
val poseModelFileName = "pose_landmarker_$poseModel.task"
val poseModelUrl =
    "https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_$poseModel/float16/latest/$poseModelFileName"
val poseModelFile = layout.projectDirectory.file("src/main/assets/$poseModelFileName").asFile

tasks.register("downloadPoseModel") {
    group = "fitalarm"
    description = "Baixa o modelo MediaPipe Pose Landmarker para src/main/assets"
    outputs.upToDateWhen { poseModelFile.exists() && poseModelFile.length() > 1_000_000L }
    doLast {
        if (!(poseModelFile.exists() && poseModelFile.length() > 1_000_000L)) {
            try {
                poseModelFile.parentFile.mkdirs()
                val tmp = File(poseModelFile.parentFile, poseModelFile.name + ".tmp")
                java.net.URL(poseModelUrl).openStream().use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                tmp.renameTo(poseModelFile)
                println("Modelo de pose baixado em ${poseModelFile.path}")
            } catch (e: Exception) {
                logger.warn("AVISO: não foi possível baixar o modelo de pose (${e.message}). " +
                    "Baixe manualmente de $poseModelUrl e salve em ${poseModelFile.path}")
            }
        }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn("downloadPoseModel") }
