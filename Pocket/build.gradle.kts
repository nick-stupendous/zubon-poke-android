import tasks.registerCopyMergedManifestTask
import utils.*
import utils.pocket.*

plugins {
    pocketAndroidApp()
    kotlinKapt()
    kotlinCompose()
    hilt()
    safeArgsKotlin()
    kotlinSerialization()
    licensee()
    aboutLibraries()
}

val versionMajor = 8
val versionMinor = 34
val versionPatch = 0
val versionBuild = 0

android {
base { archivesName.set("Zubon-Poke") }

    namespace = "com.ideashower.readitlater"

    signingConfigs {
        create("release") {
            storeFile = file("local-release.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "pocketlocal123"
            keyAlias = System.getenv("KEY_ALIAS") ?: "localpocket"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "pocketlocal123"
        }
    }

    defaultConfig {
        ndk { abiFilters += listOf("arm64-v8a") }
        resourceConfigurations += listOf("en")
        applicationId = "foss.zubonpoke.app"

        buildStringField("GIT_SHA", getGitSha())
        buildStringField("API_KEY_PHONE", "10000-foss")
        buildStringField("API_KEY_TABLET", "10000-foss")
        buildStringField("API_KEY_AMAZON_PHONE", "10000-foss")
        buildStringField("API_KEY_AMAZON_TABLET", "10000-foss")
        buildStringField("API_DEV_SUFFIX", "")
        buildStringField("UA_PM", "Free")
        buildStringField("AC_I", "")
        buildStringField("ADJUST_APP_TOKEN", "")
        buildStringField("ADJUST_SIGN_UP_EVENT_TOKEN", "")
        buildStringField("SENTRY_DSN", "")

        buildBooleanField("I_B", false)

        resString("google_api_key", "")
        resString("google_crash_reporting_api_key", "")

        versionCode = versionMajor * 10000000 + versionMinor * 100000 + versionPatch * 1000 + versionBuild
        versionName = "$versionMajor.$versionMinor.$versionPatch.$versionBuild"

        vectorDrawables.useSupportLibrary = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions.add(FlavorDimensions.TARGET)
    productFlavors {
        register("foss") {
            isDefault = true
            dimension = FlavorDimensions.TARGET
            buildStringField("MARKET_KEY", "fdroid")
            buildBooleanField("I_B", false)
        }
    }

    buildTypes {
        getByName(BuildTypes.DEBUG) {
            isMinifyEnabled = false
            isDebuggable = true
            applicationIdSuffix = ".debug"
        }

        // Locally signed release APK (for direct install on your phone)
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.txt")
            signingConfig = signingConfigs.getByName("release")
        }

        // F-Droid standard unsigned release APK (F-Droid signs this with its own key)
        register(BuildTypes.UNSIGNED_RELEASE) {
            isMinifyEnabled = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.txt")
            signingConfig = null
            matchingFallbacks.add("release")
        }
    }

    packaging {
        resources {
            excludes.add("META-INF/LICENSE*")
            
            excludes.add("META-INF/NOTICE*")
            
            excludes.add("META-INF/ASL2.0")
            excludes.add("build-data.properties")
            excludes.add("META-INF/CHANGES")
            excludes.add("META-INF/*.kotlin_module")
            excludes.add("kotlin/**")
            excludes.add("DebugProbesKt.bin")
            excludes.add("org/threeten/bp/TZDB.dat")
            excludes.add("META-INF/*.version")
            excludes.add("META-INF/androidx.*")
            excludes.add("META-INF/com.google.*")
            excludes.add("org/commonmark/internal/util/entities.properties")
            excludes.add("okhttp3/internal/publicsuffix/publicsuffixes.gz")
            excludes.add("assets/dexopt/**")
        }
    }

    lint {
        checkReleaseBuilds = false
        checkDependencies = false
    }
    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
    }
    dataBinding {
        enable = true
    }
}

licensee {
    allow("Apache-2.0")
    allow("MIT")
    allowUrl("https://jsoup.org") { because("self-hosted MIT") }
    allow("BSD-2-Clause")
    allowUrl("http://opensource.org")
    allowUrl("https://github.com") { because("self-hosted BSD") }
    allowUrl("https://githubusercontent.com") { because("self-hosted BSD") }
    allow("MPL-1.1")
    allow("CC0-1.0")
    allowUrl("https://android.com") { because("Android SDK") }
}

dependencies {
    implementation(projects.syncPocketAndroid)
    implementation(projects.analytics)
    implementation(projects.pocketUi)

    // Local Database (Room + FTS4)
    val roomVersion = "2.7.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    kapt("androidx.room:room-compiler:$roomVersion")

    // Local Article Parsing (Readability4J + existing Jsoup)
    implementation("net.dankito.readability4j:readability4j:1.0.8")
    implementation(Deps.JSoup.jsoup)

    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.viewbinding)
    implementation(libs.accompanist.drawablepainter)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.fragment)
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation(libs.androidx.fragment.compose)
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.paging)
    implementation(libs.androidx.paging.compose)

    implementation(libs.androidx.browser)
    implementation(libs.androidx.media)
    implementation(libs.androidx.work)

    implementation(Deps.AndroidX.Lifecycle.viewmodel)
    implementation(Deps.AndroidX.Lifecycle.viewmodelKtx)
    implementation(Deps.AndroidX.Lifecycle.viewmodelCompose)

    implementation(libs.kotlinx.serialization.json)

    implementation(libs.dagger.hilt)
    kapt(libs.dagger.hilt.compiler)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logginginterceptor)

    implementation(Deps.Nikartm.imageSupport)
    implementation(libs.markwon)
    implementation(Deps.Jooq.joor)

    implementation(Deps.RxJava.RxAndroid.rxAndroid)
    implementation(Deps.Commons.IO.commonsIo)
    implementation(Deps.Apache.Mime4j.core)
    implementation(Deps.Google.JUniversalCharDet.juniversalchardet)
    implementation(Deps.JakeWharton.ThreeTenAbp.threeTen)
    implementation(libs.aboutlibraries)

    testImplementation(Deps.Mockito.core)
    testImplementation(Deps.AssertJ.core)
    testImplementation(libs.kotlin.junit)
    testImplementation(Deps.MockK.mockk)
    testImplementation(platform(libs.kotlinx.coroutines.bom))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.turbine)

    androidTestImplementation(Deps.AndroidX.Test.rules)
    androidTestImplementation(libs.kotlin.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

kapt {
    arguments {
        arg("dagger.fastInit", "enabled")
        arg("dagger.useBindingGraphFix", "ENABLED")
        arg("dagger.ignoreProvisionKeyWildcards", "ENABLED")
    }
}

registerCopyMergedManifestTask()
