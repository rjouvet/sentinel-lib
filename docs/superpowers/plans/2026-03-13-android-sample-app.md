# Android Sample App Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a standalone Jetpack Compose Android sample app that demonstrates every public API surface of the Sentinel security library.

**Architecture:** Flat MVVM — one `AndroidViewModel` per screen, each creating its own `SecurityEvaluator` instance. No shared evaluator singleton; each screen owns its evaluation lifecycle. `SecurityEvaluator` is constructed with a fresh `SecurityConfig` per evaluation run.

**Tech Stack:** Kotlin, Jetpack Compose, Material3, Navigation Compose, AndroidX ViewModel, `compileSdk 35`, `minSdk 26`, JVM 17

**Spec:** `docs/superpowers/specs/2026-03-13-sample-apps-design.md`

**Library source:** `android/security-lib/` (included as a Gradle project module via path reference)

---

## Chunk 1: Gradle Scaffold, App Skeleton, Theme

### Task 1: Gradle project scaffold

**Files:**
- Create: `android/sample-app/settings.gradle.kts`
- Create: `android/sample-app/build.gradle.kts`
- Create: `android/sample-app/gradle.properties`
- Create: `android/sample-app/app/build.gradle.kts`

- [ ] **Step 1: Create `android/sample-app/settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SentinelSample"

// Include the Sentinel library as a sibling Gradle module via path reference.
// Note: includeBuild() (composite build) is not used because security-lib has no
// settings.gradle.kts of its own. The multi-project path approach achieves the
// same result: the library is a first-class project module, not a published artifact.
include(":app", ":security-lib")
project(":security-lib").projectDir = File("../security-lib")
```

- [ ] **Step 2: Create `android/sample-app/build.gradle.kts`**

```kotlin
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
}
```

- [ ] **Step 3: Create `android/sample-app/gradle.properties`**

```properties
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

- [ ] **Step 4: Create `android/sample-app/app/build.gradle.kts`**

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.idnow.sentinel.sample"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.idnow.sentinel.sample"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
}

dependencies {
    // Sentinel library (local module)
    implementation(project(":security-lib"))

    // Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Navigation + ViewModel
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Runtime deps for library's compileOnly declarations
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.android.play:integrity:1.4.0")
}
```

- [ ] **Step 5: Verify the project syncs**

```bash
cd android/sample-app
./gradlew :app:dependencies --configuration releaseRuntimeClasspath 2>&1 | grep "io.idnow"
```

Expected: `+--- project :security-lib` in the output.

If the `gradlew` wrapper doesn't exist yet, generate it:
```bash
gradle wrapper --gradle-version 8.11.1
```

- [ ] **Step 6: Commit**

```bash
git add android/sample-app/
git commit -m "build(android-sample): gradle scaffold with security-lib dependency"
```

---

### Task 2: AndroidManifest + Application class + MainActivity

**Files:**
- Create: `android/sample-app/app/src/main/AndroidManifest.xml`
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/SentinelSampleApp.kt`
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/MainActivity.kt`

- [ ] **Step 1: Create `AndroidManifest.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <!-- CAMERA permission ensures getCameraIdList() returns full results on all OEM builds -->
    <uses-permission android:name="android.permission.CAMERA" />

    <application
        android:name=".SentinelSampleApp"
        android:allowBackup="true"
        android:label="Sentinel Sample"
        android:supportsRtl="true"
        android:theme="@style/Theme.AppCompat.DayNight.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 2: Create `SentinelSampleApp.kt`**

```kotlin
package io.idnow.sentinel.sample

import android.app.Application

class SentinelSampleApp : Application()
```

- [ ] **Step 3: Create `MainActivity.kt`**

```kotlin
package io.idnow.sentinel.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.idnow.sentinel.sample.navigation.AppNavGraph
import io.idnow.sentinel.sample.theme.SentinelSampleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SentinelSampleTheme {
                AppNavGraph()
            }
        }
    }
}
```

- [ ] **Step 4: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 5: Commit**

```bash
git add android/sample-app/app/src/
git commit -m "feat(android-sample): MainActivity + Application scaffold"
```

---

### Task 3: Theme

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/theme/Theme.kt`
- Create: `android/sample-app/app/src/main/res/values/themes.xml`

- [ ] **Step 1: Create `Theme.kt`**

```kotlin
package io.idnow.sentinel.sample.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.idnow.sentinel.RiskLevel

@Composable
fun SentinelSampleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(),
        content = content
    )
}

/**
 * Maps a [RiskLevel] to a display color.
 * LOW = green, MEDIUM = amber, HIGH = red, CRITICAL = deep red.
 */
@Composable
fun riskLevelColor(level: RiskLevel): Color = when (level) {
    RiskLevel.LOW -> Color(0xFF4CAF50)
    RiskLevel.MEDIUM -> Color(0xFFFF9800)
    RiskLevel.HIGH -> MaterialTheme.colorScheme.error
    RiskLevel.CRITICAL -> Color(0xFFB71C1C)
}

/** One-line description for each SecurityFlag shown in the Report screen. */
fun flagDescription(flagName: String): String = when (flagName) {
    "DEVICE_ROOTED" -> "Root access detected via su/Magisk"
    "DEVICE_EMULATOR" -> "Running on an Android emulator"
    "DEVICE_JAILBROKEN" -> "Device jailbreak detected"
    "APP_TAMPERED" -> "APK signature mismatch — repackaged binary"
    "FRIDA_DETECTED" -> "Frida instrumentation framework active"
    "XPOSED_DETECTED" -> "Xposed/LSPosed framework installed"
    "SUBSTRATE_DETECTED" -> "Cydia Substrate / libhooker detected"
    "DEBUGGER_ATTACHED" -> "Debugger attached to process"
    "VIRTUAL_CAMERA" -> "Virtual/software camera detected"
    "CAMERA_METADATA_SUSPICIOUS" -> "Frame timestamp anomaly in camera feed"
    "PROXY_DETECTED" -> "HTTP proxy configured on device"
    "VPN_ACTIVE" -> "VPN connection active"
    "USER_CA_INSTALLED" -> "User-installed certificate authority present"
    "SCREEN_CAPTURED" -> "Screen recording or cast active"
    "OVERLAY_DETECTED" -> "Screen overlay (tapjacking risk) detected"
    "ACCESSIBILITY_ACTIVE" -> "Accessibility service with screen access enabled"
    "USB_DEBUGGING_ENABLED" -> "ADB / wireless ADB enabled"
    "DEVELOPMENT_BUILD" -> "Device running userdebug or eng build"
    "BOOTLOADER_UNLOCKED" -> "Bootloader is unlocked"
    "SENSOR_HARDWARE_MISSING" -> "Gyroscope or accelerometer absent"
    "SENSOR_STATIC_VALUES" -> "Sensor reports constant values (emulated)"
    "DEVICE_STATIONARY_DURING_CAPTURE" -> "Device did not move during face capture"
    "VIDEO_INJECTION_SUSPECTED" -> "Face movement with stationary device — injection suspected"
    "DEVICE_INTEGRITY_FAILED" -> "Play Integrity verdict: device integrity not met"
    "LIVENESS_CHECK_FAILED" -> "Passive liveness score below threshold"
    else -> flagName.lowercase().replace('_', ' ')
}
```

- [ ] **Step 2: Create `app/src/main/res/values/themes.xml`** (required for the manifest theme reference)

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.AppCompat.DayNight.NoActionBar" parent="Theme.AppCompat.Light.NoActionBar" />
</resources>
```

- [ ] **Step 3: Add `appcompat` dependency** to `app/build.gradle.kts` dependencies block:

```kotlin
implementation("androidx.appcompat:appcompat:1.7.0")
```

- [ ] **Step 4: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 5: Commit**

```bash
git add android/sample-app/
git commit -m "feat(android-sample): theme + risk level color mapping"
```

---

## Chunk 2: Navigation, Home Screen, Report Screen, Camera Screen

### Task 4: Navigation graph

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/navigation/AppNavGraph.kt`

- [ ] **Step 1: Create `AppNavGraph.kt`**

```kotlin
package io.idnow.sentinel.sample.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import io.idnow.sentinel.SecurityReport
import io.idnow.sentinel.sample.ui.camera.CameraScreen
import io.idnow.sentinel.sample.ui.capture.CaptureScreen
import io.idnow.sentinel.sample.ui.home.HomeScreen
import io.idnow.sentinel.sample.ui.liveness.LivenessScreen
import io.idnow.sentinel.sample.ui.policy.PolicyScreen
import io.idnow.sentinel.sample.ui.report.ReportScreen

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    data object Home     : Screen("home",     "Home",     Icons.Default.Home)
    data object Report   : Screen("report",   "Report",   Icons.Default.Assessment)
    data object Camera   : Screen("camera",   "Camera",   Icons.Default.Videocam)
    data object Capture  : Screen("capture",  "Capture",  Icons.Default.FiberManualRecord)
    data object Liveness : Screen("liveness", "Liveness", Icons.Default.Face)
    data object Policy   : Screen("policy",   "Policy",   Icons.Default.Policy)
}

private val bottomNavScreens = listOf(
    Screen.Home, Screen.Report, Screen.Camera,
    Screen.Capture, Screen.Liveness, Screen.Policy
)

@Composable
fun AppNavGraph() {
    val navController = rememberNavController()
    // Shared state: last SecurityReport, set by Home, read by Policy
    var lastReport by remember { mutableStateOf<SecurityReport?>(null) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                bottomNavScreens.forEach { screen ->
                    NavigationBarItem(
                        selected = currentRoute == screen.route,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = false
                                }
                                launchSingleTop = true
                                restoreState = false
                            }
                        },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = androidx.compose.ui.Modifier.padding(innerPadding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onReportReady = { report ->
                        lastReport = report
                        navController.navigate(Screen.Report.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Screen.Report.route)   { ReportScreen(report = lastReport) }
            composable(Screen.Camera.route)   { CameraScreen() }
            composable(Screen.Capture.route)  { CaptureScreen() }
            composable(Screen.Liveness.route) { LivenessScreen() }
            composable(Screen.Policy.route)   { PolicyScreen(lastReport = lastReport) }
        }
    }
}
```

- [ ] **Step 2: Verify it compiles** (screens will be stubbed in next tasks)

Create stub files for each missing screen so the nav graph compiles:

```kotlin
// HomeScreen.kt stub
package io.idnow.sentinel.sample.ui.home
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.idnow.sentinel.SecurityReport
@Composable fun HomeScreen(onReportReady: (SecurityReport) -> Unit) { Text("Home") }

// ReportScreen.kt stub
package io.idnow.sentinel.sample.ui.report
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.idnow.sentinel.SecurityReport
@Composable fun ReportScreen(report: SecurityReport?) { Text("Report") }

// CameraScreen.kt stub
package io.idnow.sentinel.sample.ui.camera
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
@Composable fun CameraScreen() { Text("Camera") }

// CaptureScreen.kt stub
package io.idnow.sentinel.sample.ui.capture
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
@Composable fun CaptureScreen() { Text("Capture") }

// LivenessScreen.kt stub
package io.idnow.sentinel.sample.ui.liveness
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
@Composable fun LivenessScreen() { Text("Liveness") }

// PolicyScreen.kt stub
package io.idnow.sentinel.sample.ui.policy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.idnow.sentinel.SecurityReport
@Composable fun PolicyScreen(lastReport: SecurityReport?) { Text("Policy") }
```

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 3: Commit stubs**

```bash
git add android/sample-app/
git commit -m "feat(android-sample): navigation graph + screen stubs"
```

---

### Task 5: Home screen

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/home/HomeViewModel.kt`
- Modify: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/home/HomeScreen.kt`

- [ ] **Step 1: Create `HomeViewModel.kt`**

```kotlin
package io.idnow.sentinel.sample.ui.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityReport
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    // Config toggles mirroring SecurityConfig fields
    var enableRootCheck by mutableStateOf(true)
    var enableEmulatorCheck by mutableStateOf(true)
    var enableTamperCheck by mutableStateOf(true)
    var enableCameraCheck by mutableStateOf(true)
    var enableNetworkCheck by mutableStateOf(true)
    var enableScreenCheck by mutableStateOf(true)
    var enableSensorCheck by mutableStateOf(true)
    var enableAttestation by mutableStateOf(false)
    var enableLiveness by mutableStateOf(false)

    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun runEvaluation(onResult: (SecurityReport) -> Unit) {
        viewModelScope.launch {
            isLoading = true
            error = null
            try {
                val config = SecurityConfig(
                    enableRootCheck = enableRootCheck,
                    enableEmulatorCheck = enableEmulatorCheck,
                    enableTamperCheck = enableTamperCheck,
                    enableCameraCheck = enableCameraCheck,
                    enableNetworkCheck = enableNetworkCheck,
                    enableScreenCheck = enableScreenCheck,
                    enableSensorCheck = enableSensorCheck,
                    enableAttestation = enableAttestation,
                    enableLiveness = enableLiveness
                )
                val evaluator = SecurityEvaluator(getApplication(), config)
                val report = evaluator.evaluate()
                onResult(report)
            } catch (e: Exception) {
                error = e.message ?: "Evaluation failed"
            } finally {
                isLoading = false
            }
        }
    }
}
```

- [ ] **Step 2: Replace `HomeScreen.kt` stub with full implementation**

```kotlin
package io.idnow.sentinel.sample.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.idnow.sentinel.SecurityReport

@Composable
fun HomeScreen(
    onReportReady: (SecurityReport) -> Unit,
    vm: HomeViewModel = viewModel()
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Security Config", style = MaterialTheme.typography.titleLarge)
        Text(
            "Toggle which checks to run, then tap Run Evaluation.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        ConfigToggle("Root / Jailbreak check", vm.enableRootCheck)    { vm.enableRootCheck = it }
        ConfigToggle("Emulator / Simulator check", vm.enableEmulatorCheck) { vm.enableEmulatorCheck = it }
        ConfigToggle("Tamper / Signature check", vm.enableTamperCheck) { vm.enableTamperCheck = it }
        ConfigToggle("Camera integrity check", vm.enableCameraCheck)   { vm.enableCameraCheck = it }
        ConfigToggle("Network integrity check", vm.enableNetworkCheck) { vm.enableNetworkCheck = it }
        ConfigToggle("Screen capture check", vm.enableScreenCheck)     { vm.enableScreenCheck = it }
        ConfigToggle("Sensor integrity check", vm.enableSensorCheck)   { vm.enableSensorCheck = it }
        ConfigToggle("Platform attestation (opt-in)", vm.enableAttestation) { vm.enableAttestation = it }
        ConfigToggle("Liveness (opt-in)", vm.enableLiveness)           { vm.enableLiveness = it }

        Spacer(Modifier.height(16.dp))

        vm.error?.let { msg ->
            Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = { vm.runEvaluation(onResult = onReportReady) },
            enabled = !vm.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (vm.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("Run Evaluation")
            }
        }
    }
}

@Composable
private fun ConfigToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
```

- [ ] **Step 3: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 4: Commit**

```bash
git add android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/home/
git commit -m "feat(android-sample): Home screen — config toggles + run evaluation"
```

---

### Task 6: Report screen

**Files:**
- Modify: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/report/ReportScreen.kt`

Note: No ViewModel needed here — the `SecurityReport` is passed directly from the nav graph as a parameter. No state transformation is required on this screen.

- [ ] **Step 1: Replace `ReportScreen.kt` stub with full implementation**

```kotlin
package io.idnow.sentinel.sample.ui.report

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityReport
import io.idnow.sentinel.sample.theme.flagDescription
import io.idnow.sentinel.sample.theme.riskLevelColor

@Composable
fun ReportScreen(report: SecurityReport?) {
    if (report == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(
                "No evaluation run yet.\nGo to Home and tap Run Evaluation.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security Report", style = MaterialTheme.typography.titleLarge)
        }

        // Risk level badge
        item {
            val color = riskLevelColor(report.level)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = color.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Risk Level: ${report.level.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = color
                    )
                    Text(
                        "Score: ${report.score} / 100",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Attestation token (if present)
        report.attestationToken?.let { token ->
            item {
                Text("Attestation Token", style = MaterialTheme.typography.titleSmall)
                Text(
                    token.take(40) + if (token.length > 40) "…" else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Flags
        item {
            val flagCount = report.flags.size
            Text(
                if (flagCount == 0) "No flags detected" else "$flagCount flag(s) detected",
                style = MaterialTheme.typography.titleSmall
            )
        }

        items(report.flags.toList()) { flag ->
            FlagRow(flag.name)
        }
    }
}

@Composable
private fun FlagRow(flagName: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        )
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(flagName, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            Text(
                flagDescription(flagName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
```

- [ ] **Step 3: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 4: Commit**

```bash
git add android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/report/
git commit -m "feat(android-sample): Report screen — risk badge, score, flag list"
```

---

### Task 7: Camera screen

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/camera/CameraViewModel.kt`
- Modify: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/camera/CameraScreen.kt`

- [ ] **Step 1: Create `CameraViewModel.kt`**

```kotlin
package io.idnow.sentinel.sample.ui.camera

import android.app.Application
import android.hardware.camera2.CameraManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityFlag

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    // List of camera IDs on this device
    val cameraIds: List<String> by lazy {
        val manager = getApplication<Application>()
            .getSystemService(Context.CAMERA_SERVICE) as CameraManager
        manager.cameraIdList.toList()
    }

    // Results per camera ID
    val results = mutableStateMapOf<String, Set<SecurityFlag>>()

    var evaluating by mutableStateOf<String?>(null)
        private set

    fun evaluate(cameraId: String) {
        evaluating = cameraId
        val evaluator = SecurityEvaluator(getApplication(), SecurityConfig(enableCameraCheck = true))
        results[cameraId] = evaluator.evaluateCamera(cameraId)
        evaluating = null
    }
}
```

- [ ] **Step 2: Replace `CameraScreen.kt` stub**

```kotlin
package io.idnow.sentinel.sample.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun CameraScreen(vm: CameraViewModel = viewModel()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Camera Evaluation", style = MaterialTheme.typography.titleLarge) }
        item {
            Text(
                "Tap a camera to call evaluateCamera(). No preview is opened — this evaluates camera metadata.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (vm.cameraIds.isEmpty()) {
            item { Text("No cameras found.", style = MaterialTheme.typography.bodyMedium) }
        }

        items(vm.cameraIds) { cameraId ->
            val flags = vm.results[cameraId]
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text("Camera $cameraId", style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                        Button(
                            onClick = { vm.evaluate(cameraId) },
                            enabled = vm.evaluating == null
                        ) { Text("Evaluate") }
                    }
                    when {
                        vm.evaluating == cameraId -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        flags != null && flags.isEmpty() -> Text("No flags", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        flags != null -> flags.forEach { flag ->
                            Text("• ${flag.name}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 3: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 4: Commit**

```bash
git add android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/camera/
git commit -m "feat(android-sample): Camera screen — evaluateCamera() per device"
```

---

## Chunk 3: Capture, Liveness, Policy Screens

### Task 8: Capture window screen

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/capture/CaptureViewModel.kt`
- Modify: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/capture/CaptureScreen.kt`

- [ ] **Step 1: Create `CaptureViewModel.kt`**

```kotlin
package io.idnow.sentinel.sample.ui.capture

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityFlag
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    enum class CaptureState { IDLE, CAPTURING }

    var captureState by mutableStateOf(CaptureState.IDLE)
        private set
    var elapsedSeconds by mutableIntStateOf(0)
        private set
    var flags by mutableStateOf<Set<SecurityFlag>?>(null)
        private set

    // Single evaluator for this screen's capture session
    private val evaluator = SecurityEvaluator(getApplication(), SecurityConfig(enableSensorCheck = true))
    private var timerJob: Job? = null

    fun start() {
        flags = null
        elapsedSeconds = 0
        captureState = CaptureState.CAPTURING
        evaluator.startCaptureWindow()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000)
                elapsedSeconds++
            }
        }
    }

    fun stop() {
        timerJob?.cancel()
        timerJob = null
        flags = evaluator.stopCaptureWindow()
        captureState = CaptureState.IDLE
    }

    override fun onCleared() {
        super.onCleared()
        evaluator.release()
    }
}
```

- [ ] **Step 2: Replace `CaptureScreen.kt` stub**

```kotlin
package io.idnow.sentinel.sample.ui.capture

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun CaptureScreen(vm: CaptureViewModel = viewModel()) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Capture Window", style = MaterialTheme.typography.titleLarge)
        Text(
            "startCaptureWindow() / stopCaptureWindow() demonstrate sensor-motion analysis during a face capture session.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))

        when (vm.captureState) {
            CaptureViewModel.CaptureState.IDLE -> {
                Button(onClick = vm::start, modifier = Modifier.fillMaxWidth()) {
                    Text("Start Capture Window")
                }
            }
            CaptureViewModel.CaptureState.CAPTURING -> {
                Text("Capturing…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text("${vm.elapsedSeconds}s elapsed", style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
                Text(
                    "Move the device to generate sensor data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = vm::stop, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text("Stop Capture Window")
                }
            }
        }

        // Results
        vm.flags?.let { flags ->
            Divider()
            Text("Result:", style = MaterialTheme.typography.titleSmall)
            if (flags.isEmpty()) {
                Text("No flags detected", color = MaterialTheme.colorScheme.primary)
            } else {
                flags.forEach { Text("• ${it.name}", fontFamily = FontFamily.Monospace) }
            }
        }
    }
}
```

- [ ] **Step 3: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 4: Commit**

```bash
git add android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/capture/
git commit -m "feat(android-sample): Capture screen — startCaptureWindow/stopCaptureWindow"
```

---

### Task 9: Liveness screen

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/liveness/LivenessViewModel.kt`
- Modify: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/liveness/LivenessScreen.kt`

- [ ] **Step 1: Create `LivenessViewModel.kt`**

```kotlin
package io.idnow.sentinel.sample.ui.liveness

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.liveness.ChallengeResult
import kotlinx.coroutines.launch

class LivenessViewModel(application: Application) : AndroidViewModel(application) {

    var passiveFlags by mutableStateOf<Set<SecurityFlag>?>(null)
        private set
    var challengeResult by mutableStateOf<ChallengeResult?>(null)
        private set
    var isRunning by mutableStateOf(false)
        private set

    private val evaluator = SecurityEvaluator(
        getApplication(),
        SecurityConfig(enableLiveness = true)
    )

    /**
     * Calls evaluateLiveness() with a blank 1x1 Bitmap.
     * With no model path set, the library returns empty (liveness disabled for scoring).
     * On a real integration, pass an actual camera frame here.
     */
    fun simulatePassiveFrame() {
        viewModelScope.launch {
            isRunning = true
            val blankBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            passiveFlags = evaluator.evaluateLiveness(blankBitmap)
            isRunning = false
        }
    }

    /**
     * Calls startLivenessChallenge() with a null-frame provider.
     * The challenge will time out because no real frames are provided.
     * On a real integration, connect a live camera frame source.
     */
    fun startActiveChallenge() {
        viewModelScope.launch {
            isRunning = true
            // null frameProvider → challenge times out (no face detected → Timeout result)
            challengeResult = evaluator.startLivenessChallenge(frameProvider = { null })
            isRunning = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        evaluator.release()
    }
}
```

- [ ] **Step 2: Replace `LivenessScreen.kt` stub**

```kotlin
package io.idnow.sentinel.sample.ui.liveness

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.idnow.sentinel.liveness.ChallengeResult

@Composable
fun LivenessScreen(vm: LivenessViewModel = viewModel()) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Liveness", style = MaterialTheme.typography.titleLarge)

        // Passive section
        Text("Passive Liveness", style = MaterialTheme.typography.titleMedium)
        Text(
            "Calls evaluateLiveness() with a blank frame. A real integration passes an actual camera frame with a loaded TFLite model.",
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::simulatePassiveFrame,
            enabled = !vm.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Simulate Frame") }

        vm.passiveFlags?.let { flags ->
            if (flags.isEmpty()) {
                Text("Result: empty (no model path set)", color = MaterialTheme.colorScheme.primary)
            } else {
                flags.forEach { Text("• ${it.name}", fontFamily = FontFamily.Monospace) }
            }
        }

        Divider()

        // Active challenge section
        Text("Active Liveness Challenge", style = MaterialTheme.typography.titleMedium)
        Text(
            "Calls startLivenessChallenge() with a null frame provider → times out. A real integration provides a live camera stream.",
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::startActiveChallenge,
            enabled = !vm.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (vm.isRunning) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Start Challenge")
            }
        }

        vm.challengeResult?.let { result ->
            Text("Challenge Result:", style = MaterialTheme.typography.titleSmall)
            val resultText = when (result) {
                is ChallengeResult.Success -> "Success: ${result.challengeType}"
                is ChallengeResult.Failure -> "Failure: ${result.flag}"
                ChallengeResult.Timeout   -> "Timeout (expected with blank frames)"
            }
            Text(resultText, fontFamily = FontFamily.Monospace)
        }
    }
}
```

- [ ] **Step 3: Verify it compiles**

```bash
./gradlew :app:compileDebugKotlin
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 4: Commit**

```bash
git add android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/liveness/
git commit -m "feat(android-sample): Liveness screen — passive frame + active challenge"
```

---

### Task 10: Policy screen

**Files:**
- Create: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/policy/PolicyViewModel.kt`
- Modify: `android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/policy/PolicyScreen.kt`

- [ ] **Step 1: Create `PolicyViewModel.kt`**

```kotlin
package io.idnow.sentinel.sample.ui.policy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityPolicy
import io.idnow.sentinel.SecurityReport

class PolicyViewModel : ViewModel() {

    var blockLevel by mutableStateOf(RiskLevel.HIGH)
    val ignoredFlags = mutableStateMapOf<SecurityFlag, Boolean>()
    // Custom weights per flag. Null = use library default.
    val customWeights = mutableStateMapOf<SecurityFlag, Int>()

    var isBlocked by mutableStateOf<Boolean?>(null)
        private set

    // Hardcoded defaults matching ScoreEngine (ScoreEngine is internal — cannot import it)
    val defaultWeights: Map<SecurityFlag, Int> = mapOf(
        SecurityFlag.DEVICE_ROOTED to 40,
        SecurityFlag.DEVICE_JAILBROKEN to 40,
        SecurityFlag.APP_TAMPERED to 40,
        SecurityFlag.FRIDA_DETECTED to 35,
        SecurityFlag.LIVENESS_CHECK_FAILED to 35,
        SecurityFlag.XPOSED_DETECTED to 30,
        SecurityFlag.SUBSTRATE_DETECTED to 30,
        SecurityFlag.DEBUGGER_ATTACHED to 30,
        SecurityFlag.VIRTUAL_CAMERA to 30,
        SecurityFlag.VIDEO_INJECTION_SUSPECTED to 30,
        SecurityFlag.DEVICE_INTEGRITY_FAILED to 40,
        SecurityFlag.USER_CA_INSTALLED to 20,
        SecurityFlag.SENSOR_HARDWARE_MISSING to 20,
        SecurityFlag.CAMERA_METADATA_SUSPICIOUS to 20,
        SecurityFlag.SCREEN_CAPTURED to 20,
        SecurityFlag.DEVICE_EMULATOR to 25,
        SecurityFlag.BOOTLOADER_UNLOCKED to 25,
        SecurityFlag.SENSOR_STATIC_VALUES to 25,
        SecurityFlag.DEVELOPMENT_BUILD to 15,
        SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE to 15,
        SecurityFlag.PROXY_DETECTED to 15,
        SecurityFlag.OVERLAY_DETECTED to 15,
        SecurityFlag.USB_DEBUGGING_ENABLED to 10,
        SecurityFlag.VPN_ACTIVE to 10,
        SecurityFlag.ACCESSIBILITY_ACTIVE to 10
    )

    fun applyToReport(report: SecurityReport) {
        val policy = SecurityPolicy(
            blockLevel = blockLevel,
            ignoredFlags = ignoredFlags.filterValues { it }.keys.toSet(),
            customWeights = customWeights.toMap()
        )
        isBlocked = report.isBlocked(policy)
    }
}
```

- [ ] **Step 2: Replace `PolicyScreen.kt` stub**

```kotlin
package io.idnow.sentinel.sample.ui.policy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityReport

@Composable
fun PolicyScreen(lastReport: SecurityReport?, vm: PolicyViewModel = viewModel()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Policy", style = MaterialTheme.typography.titleLarge) }

        // Block level picker
        item {
            Text("Block Level", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RiskLevel.entries.forEach { level ->
                    FilterChip(
                        selected = vm.blockLevel == level,
                        onClick = { vm.blockLevel = level },
                        label = { Text(level.name) }
                    )
                }
            }
        }

        // Ignored flags
        item { Text("Ignored Flags", style = MaterialTheme.typography.titleSmall) }

        items(SecurityFlag.entries.toList()) { flag ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(flag.name, Modifier.weight(1f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = vm.ignoredFlags[flag] == true,
                    onCheckedChange = { vm.ignoredFlags[flag] = it }
                )
            }
        }

        // Apply button
        item {
            Divider()
            if (lastReport == null) {
                Text(
                    "Run an evaluation first (Home tab).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Button(
                    onClick = { vm.applyToReport(lastReport) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply to Last Report") }
            }

            vm.isBlocked?.let { blocked ->
                Spacer(Modifier.height(8.dp))
                val (label, color) = if (blocked)
                    "BLOCKED" to MaterialTheme.colorScheme.error
                else
                    "ALLOWED" to MaterialTheme.colorScheme.primary
                Text(label, style = MaterialTheme.typography.titleMedium, color = color)
            }
        }
    }
}
```

- [ ] **Step 3: Verify the full app builds**

```bash
./gradlew :app:assembleDebug
```

Expected: `BUILD SUCCESSFUL` and `app-debug.apk` created in `app/build/outputs/apk/debug/`

- [ ] **Step 4: Commit**

```bash
git add android/sample-app/app/src/main/kotlin/io/idnow/sentinel/sample/ui/policy/
git commit -m "feat(android-sample): Policy screen — blockLevel, ignoredFlags, apply to report"
```

---

### Task 11: Final build verification

- [ ] **Step 1: Full debug build**

```bash
cd android/sample-app
./gradlew :app:assembleDebug 2>&1 | tail -5
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 2: Commit final summary**

```bash
git commit --allow-empty -m "feat(android-sample): complete Android sample app"
```
