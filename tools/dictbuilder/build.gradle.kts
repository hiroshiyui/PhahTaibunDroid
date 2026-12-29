import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Compiles ChhoeTaigi CSV sources, words from Wiktionary and the iCorpus word-frequency corpus (data/sources/) into
// the app's lexicon and word-pair (bigram) assets.
//   ./gradlew :tools:dictbuilder:buildLexicon
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

application {
    mainClass.set("org.ghostsinthelab.app.phahtaibundroid.dictbuilder.MainKt")
}

dependencies {
    implementation(project(":core"))
    testImplementation(libs.junit)
}

val sourcesDir = rootProject.layout.projectDirectory.dir("data/sources")
val wiktionaryWords = rootProject.layout.projectDirectory.file("data/wiktionary-words.tsv")
val commonWords = rootProject.layout.projectDirectory.file("data/common-words.tsv")
val lexiconAsset = rootProject.layout.projectDirectory.file("app/src/main/assets/lexicon.tsv")
val bigramAsset = rootProject.layout.projectDirectory.file("app/src/main/assets/bigrams.tsv")

tasks.register<JavaExec>("buildLexicon") {
    group = "phahtaibun"
    description = "Compiles data/sources/ into app/src/main/assets/lexicon.tsv and bigrams.tsv"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set(application.mainClass)
    args(
        sourcesDir.asFile.absolutePath, wiktionaryWords.asFile.absolutePath, commonWords.asFile.absolutePath,
        lexiconAsset.asFile.absolutePath, bigramAsset.asFile.absolutePath,
    )
}

tasks.register<JavaExec>("compareLexicons") {
    group = "phahtaibun"
    description = "Compares suggestions with an older lexicon: -Pold=<lexicon.tsv> [-Pinputs=\"limtsui beh\"]"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.ghostsinthelab.app.phahtaibundroid.dictbuilder.CompareLexicons")
    args(
        providers.gradleProperty("old").getOrElse(""), lexiconAsset.asFile.absolutePath,
        providers.gradleProperty("inputs").getOrElse(""),
    )
}
