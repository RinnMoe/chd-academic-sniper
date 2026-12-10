plugins { kotlin("multiplatform") version "2.0.21" }
kotlin {
    jvm()
    jvmToolchain(17)
    sourceSets {
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
