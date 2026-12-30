buildscript {
    if (project.hasProperty("preview")) configurations.classpath { resolutionStrategy.force("org.jetbrains.kotlin:kotlin-reflect:2.2.10") }
    dependencies {
        classpath("com.android.tools.build:gradle:9.2.1")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.10")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.2.10")
        if (!project.hasProperty("preview")) {
            classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.2.10-2.0.2")
            classpath("com.google.dagger:hilt-android-gradle-plugin:2.57.2")
        }
    }
    repositories { google(); mavenCentral() }
}
apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")
apply(plugin = "org.jetbrains.kotlin.plugin.compose")
val preview = project.hasProperty("preview")
val qa = project.hasProperty("qa")
val production = project.hasProperty("production")
require(!production || (!qa && !preview && !project.hasProperty("coverage") && !project.hasProperty("filamentPreview"))) {
    "Production cannot be combined with QA, preview or coverage flags"
}
fun signingValue(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
    ?: error("Missing $name. Run tools/production.ps1 or configure a protected build environment.")
val useFilament = !preview || project.hasProperty("filamentPreview")
if (!preview) {
    apply(plugin = "com.google.devtools.ksp")
    apply(plugin = "com.google.dagger.hilt.android")
}
configure<com.android.build.gradle.AppExtension> {
    namespace = "dev.arrowflow"
    compileSdkVersion(36)
    defaultConfig {
        applicationId = if (preview) "dev.arrowflow.preview" else "dev.arrowflow"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes.getByName("debug") {
        if (qa) applicationIdSuffix = ".qa"
        if (project.hasProperty("coverage")) enableUnitTestCoverage = true
    }
    if (qa) buildTypes.getByName("release") { applicationIdSuffix = ".qa" }
    if (production) {
        val upload = signingConfigs.create("upload") {
            val key = file(signingValue("ARROWFLOW_STORE_FILE")).canonicalFile
            require(key.isFile && !key.toPath().startsWith(rootProject.projectDir.canonicalFile.toPath()))
            storeFile = key
            storePassword = signingValue("ARROWFLOW_STORE_PASSWORD")
            keyAlias = signingValue("ARROWFLOW_KEY_ALIAS")
            require(!keyAlias.equals("androiddebugkey",ignoreCase=true))
            keyPassword = signingValue("ARROWFLOW_KEY_PASSWORD")
        }
        buildTypes.getByName("release") {
            signingConfig = upload
            isDebuggable = false
            isJniDebuggable = false
        }
    }
    sourceSets.getByName("main").java.srcDir(if (preview) "src/preview/java" else "src/full/java")
    sourceSets.getByName("main").java.srcDir(if (useFilament) "src/filament/java" else "src/portable/java")
    if (qa && !preview) sourceSets.getByName("androidTest").java.srcDir("src/qaTest/java")
    buildFeatures.compose = true
    buildFeatures.buildConfig = true
    // Only the signed production release can request inventory. AdMob identifiers are public.
    buildTypes.all {
        val liveAds = production && name == "release"
        val publisher = if (liveAds) "ca-app-pub-5594088118480842" else "ca-app-pub-3940256099942544"
        manifestPlaceholders["admobId"] = publisher + if(liveAds) "~5566977121" else "~3347511713"
        fun unit(id:String) = "\"" + publisher + "/" + (if(liveAds) id else "5224354917") + "\""
        buildConfigField("String", "REVIVE_UNIT", unit("3944629062"))
        buildConfigField("String", "HINT_UNIT", unit("2609641296"))
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
configure<org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension> { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
dependencies {
    "implementation"("com.google.android.gms:play-services-ads:25.1.0")
    "implementation"("com.google.android.ump:user-messaging-platform:4.0.0")
    "implementation"("androidx.activity:activity-compose:1.10.1")
    "implementation"("androidx.compose.material3:material3:1.5.0-alpha17")
    "implementation"("androidx.navigation:navigation-compose:2.9.4")
    "implementation"("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    "implementation"("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    "implementation"("androidx.datastore:datastore-preferences-android:1.1.1")
    "implementation"("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    "testImplementation"("junit:junit:4.13.2")
    "androidTestImplementation"("androidx.test:runner:1.7.0")
    "androidTestImplementation"("androidx.test.ext:junit:1.3.0")
    "androidTestImplementation"("androidx.test.espresso:espresso-core:3.7.0")
    "androidTestImplementation"("androidx.compose.ui:ui-test-junit4:1.11.0-beta02")
    if (!preview) {
        "implementation"("androidx.room:room-runtime:2.8.4")
        "ksp"("androidx.room:room-compiler:2.8.4")
        "implementation"("com.google.dagger:hilt-android:2.57.2")
        "ksp"("com.google.dagger:hilt-compiler:2.57.2")
    }
    if (useFilament) {
        "implementation"("com.google.android.filament:filament-android:1.64.1")
        "implementation"("com.google.android.filament:gltfio-android:1.64.1")
    }
}
if (preview) configurations.configureEach { resolutionStrategy.force("androidx.window:window:1.5.1","androidx.autofill:autofill:1.3.0") }

tasks.register("qaHost") {
    group = "verification"
    dependsOn("test", "lintDebug", "assembleRelease")
    if (project.hasProperty("coverage")) dependsOn("createDebugUnitTestCoverageReport")
}
tasks.register("qaDevice") {
    group = "verification"
    if (qa && !preview) dependsOn("connectedDebugAndroidTest")
    else doFirst { error("Use -Pqa with the full Android build") }
}

val bundleTools = configurations.create("bundleTools")
dependencies.add(bundleTools.name, "com.android.tools.build:bundletool:1.18.3")
tasks.register<JavaExec>("bundleCheck") {
    group = "verification"
    classpath = bundleTools
    mainClass.set("com.android.tools.build.bundletool.BundleToolMain")
    val input = layout.buildDirectory.file("outputs/bundle/release/app-release.aab").get().asFile
    args("validate", "--bundle=$input")
    mustRunAfter("bundleRelease")
}
tasks.register("playCandidate") {
    group = "build"
    if (!production) doFirst { error("Use tools/production.ps1 or -Pproduction with signing secrets") }
    else dependsOn("bundleRelease","bundleCheck")
}
