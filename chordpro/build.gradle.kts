// chordpro: a ChordPro song and synced lyrics in, its chords timed out. Pure Kotlin, no Android:
// its tests run on the JVM in seconds (bin/gradle :chordpro:test).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation(libs.junit)
}
