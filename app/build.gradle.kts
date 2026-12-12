import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing lives outside the repo. Leave release output unsigned until its owner signs it.
val signing = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "dev.david.tessel"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kreatonik.tessel"
        minSdk = 26
        targetSdk = 37
        val revision = providers.gradleProperty("tesselSourceRevision").orNull ?: runCatching {
            providers.exec {
                workingDir(rootProject.rootDir)
                commandLine("git", "rev-parse", "HEAD")
                isIgnoreExitValue = true
            }.standardOutput.asText.get().trim()
        }.getOrNull()
        val sourceRevision = revision?.takeIf { it.matches(Regex("[0-9a-f]{7,64}")) } ?: "unknown"
        buildConfigField("String", "TESSEL_SOURCE_REVISION", "\"$sourceRevision\"")
        for ((key,field) in mapOf("tesselBillingOrigin" to "BILLING_ORIGIN","tesselAccountOrigin" to "ACCOUNT_ORIGIN","tesselGoogleAudience" to "GOOGLE_AUDIENCE","tesselArenaOrigin" to "ARENA_ORIGIN")) {
            val value=providers.gradleProperty(key).orNull.orEmpty()
            require(value.all { it.isLetterOrDigit() || it in ":/-._" })
            buildConfigField("String",field,"\"" + value + "\"")
        }
        versionCode = 90
        versionName = "1.1.0-alpha.18.43"
        providers.gradleProperty("tesselTestVersionCode").orNull?.let { approvedCode ->
            val code = approvedCode.toInt()
            require(code > 90) { "A TESSEL test release must advance beyond Build 90." }
            versionCode = code
            versionName = "1.1.0-arsenal.test.$code"
        }
        resValue("string", "app_name", "Tessel")
    }

    signingConfigs {
        if (signing.isNotEmpty()) {
            create("release") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // lets a debug build sit next to a release install on the same phone, under its own name
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "Tessel Test")
            if (providers.gradleProperty("tesselOptimizedTest").orNull == "true") {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("com.android.billingclient:billing:8.3.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.play.services.nearby)
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    debugImplementation("com.google.android.gms:play-services-ads:25.5.0")
    debugImplementation("com.google.android.ump:user-messaging-platform:4.0.0")
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// The README pictures are drawn by the game's own renderer on a computer, through
// Robolectric's real Android graphics. They only run when asked: ./gradlew shots
val shots = providers.gradleProperty("shots").isPresent ||
    gradle.startParameter.taskNames.any { it.endsWith("shots") }
tasks.withType<Test>().configureEach {
    if (!shots) exclude("**/Screenshots*")
    systemProperty("shots.dir", rootProject.file(providers.gradleProperty("tesselShotsDir").orElse("docs").get()).absolutePath)
    if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    }
}
tasks.register("shots") {
    dependsOn("testDebugUnitTest")
}

// Export only an owner-signed release to dist/.
tasks.register<Copy>("distApk") {
    dependsOn(providers.provider {
        require(signing.isNotEmpty()) { "Configure the release signing identity before running distApk." }
        "assembleRelease"
    })
    from(layout.buildDirectory.dir("outputs/apk/release")) { include("*.apk") }
    into(rootProject.layout.projectDirectory.dir("dist"))
    rename { "tesselv${android.defaultConfig.versionName}.apk" }
}

// The checked-in output also supports standalone kotlinc. Android builds refresh it before compilation.
val generateBalance = tasks.register<Exec>("generateBalance") {
    workingDir(rootProject.projectDir)
    val generator = rootProject.file("tools/balance/generate.py")
    inputs.files(generator, rootProject.file("tools/balance/schema.json"), file("src/main/assets/balance/data.json"))
    outputs.file(file("src/main/kotlin/dev/david/tessel/core/balance/GameBalance.kt"))
    commandLine(providers.environmentVariable("PYTHON").getOrElse(if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"), generator)
}
tasks.named("preBuild") { dependsOn(generateBalance) }
