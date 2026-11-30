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
    namespace = "com.ideashower.readitlater"
    defaultConfig {
        applicationId = "com.ideashower.readitlater.local"

        buildStringField("GIT_SHA", getGitSha())
        buildStringField("API_KEY_PHONE", "local")
        buildStringField("API_KEY_TABLET", "local")
        buildStringField("API_KEY_AMAZON_PHONE", "local")
        buildStringField("API_KEY_AMAZON_TABLET", "local")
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
        register(Flavors.DEVELOP) {
            isDefault = true
            dimension = FlavorDimensions.TARGET
            applicationIdSuffix = ".dev"
            buildStringField("MARKET_KEY", "local")
            buildBooleanField("I_B", true)
        }

        register(Flavors.PLAY) {
            dimension = FlavorDimensions.TARGET
            buildStringField("MARKET_KEY", "local")
        }
    }

    buildTypes {
        getByName(BuildTypes.DEBUG) {
            isMinifyEnabled = false
            isDebuggable = true
            matchingFallbacks.add("release")
        }

        register(BuildTypes.UNSIGNED_RELEASE) {
            isMinifyEnabled = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.txt")
            signingConfig = null
            matchingFallbacks.add("release")
        }
    }

    setupVariantFilters()

    packaging {
        resources {
            merges.add("META-INF/LICENSE.txt")
            merges.add("META-INF/LICENSE")
            merges.add("META-INF/NOTICE.txt")
            merges.add("META-INF/NOTICE")
            merges.add("META-INF/ASL2.0")
            excludes.add("build-data.properties")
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
    allowUrl("https://jsoup.org/license") { because("self-hosted MIT") }
    allow("BSD-2-Clause")
    allowUrl("http://opensource.org/licenses/BSD-2-Clause")
    allowUrl("https://github.com/facebook/shimmer-android/blob/master/LICENSE") { because("self-hosted BSD") }
    allowUrl("https://raw.githubusercontent.com/ThreeTen/threetenbp/master/LICENSE.txt") { because("self-hosted BSD") }
    allow("MPL-1.1")
    allow("CC0-1.0")
    allowUrl("https://developer.android.com/studio/terms.html") { because("Android SDK") }
}

dependencies {
    // Active local modules (replaces projects.syncPocketAndroid & projects.analytics)
    implementation(projects.pocketUi)
    implementation(projects.utils)
    implementation(projects.utilsAndroid)

    // Local Database (Room + FTS4)
    val roomVersion = "2.6.1"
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

    debugImplementation(libs.leakcanary)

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
