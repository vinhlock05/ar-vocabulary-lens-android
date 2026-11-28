import java.nio.file.Files
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "vn.edu.se405.arvocabulary"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.edu.se405.arvocabulary"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += "tflite" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation("com.google.ar:core:1.56.0")
    implementation("com.google.mediapipe:tasks-vision:0.10.32")
    testImplementation("junit:junit:4.13.2")
}

// Windows Java argument files can misdecode non-ASCII classpath entries. A manifest
// uses percent-encoded URIs and preserves Vietnamese project paths for test workers.
tasks.withType<Test>().configureEach {
    if (System.getProperty("os.name").startsWith("Windows") && rootDir.path.any { it.code > 127 }) {
        doFirst {
            val manifest = Manifest().apply {
                mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
                mainAttributes[Attributes.Name.CLASS_PATH] =
                    classpath.files.joinToString(" ") { it.toURI().toASCIIString() }
            }
            val classpathJar = Files.createTempFile("ar-vocabulary-test-cp-", ".jar").toFile()
            classpathJar.deleteOnExit()
            JarOutputStream(classpathJar.outputStream(), manifest).use { }
            classpath = files(classpathJar)
        }
    }
}
