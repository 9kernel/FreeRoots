plugins {
    id("com.android.application") version "8.13.2" apply false
    kotlin("android") version "2.2.21" apply false
    kotlin("jvm") version "2.2.21" apply false
    kotlin("plugin.serialization") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.2.21-2.0.4" apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
}
detekt {
    source.setFrom("core/src/main", "app/src/main")
    buildUponDefaultConfig = true
    baseline = file("config/detekt-baseline.xml")
    config.setFrom("config/detekt.yml")
}
