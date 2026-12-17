plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.serialization")
    id("com.google.devtools.ksp")
}
android {
    namespace = "org.freeroots.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "org.freeroots.app"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("freerootsVersionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("freerootsVersionName").getOrElse("0.1.0")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        create("release") {
            val signingPath = providers.environmentVariable("FREEROOTS_KEYSTORE_FILE").orNull
            if (!signingPath.isNullOrBlank()) {
                storeFile = file(signingPath)
                storePassword = providers.environmentVariable("FREEROOTS_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("FREEROOTS_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("FREEROOTS_KEY_PASSWORD").orNull
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { viewBinding = true; aidl = true }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
    androidResources { additionalParameters.add("--exclude-sources") }
    buildTypes {
        getByName("debug") { isPseudoLocalesEnabled = true }
        getByName("release") {
            if (!providers.environmentVariable("FREEROOTS_KEYSTORE_FILE").orNull.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(project(":core"))
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.customview:customview:1.1.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.maplibre.gl:android-sdk:11.13.5")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}

tasks.register("runtimeDependencyInventory") {
    val report = layout.buildDirectory.file("reports/dependencies/runtime.tsv")
    outputs.file(report)
    outputs.upToDateWhen { false }
    doLast {
        val selected = project.configurations.getByName("releaseRuntimeClasspath").incoming.resolutionResult.allComponents
            .mapNotNull { component -> component.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier }
            .map { item -> "${item.group}\t${item.module}\t${item.version}" }
            .distinct()
            .sorted()
        report.get().asFile.apply { parentFile.mkdirs(); writeText(selected.joinToString("\n", postfix = "\n")) }
    }
}
