import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}

// The parity test replays vectors written by packages/game-core (TypeScript), so the phone
// and the server are proven to score a round the same way.
val vectorsFile = rootProject.file("../../packages/game-core/fixtures/vectors.json")

tasks.withType<Test>().configureEach {
    useJUnit()
    inputs.file(vectorsFile)
    systemProperty("soymeksika.vectors", vectorsFile.absolutePath)
}
