import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import java.time.OffsetDateTime

plugins {
    id("java")
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.intellij.platform") version "2.1.0"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
        intellijDependencies()
    }
}

dependencies {
    intellijPlatform {
        // Build against a locally-installed IDE when `localIdePath` is set (e.g.
        // the user's GoLand), so the plugin compiles and is verified against the
        // exact platform it will run on. Otherwise download the configured
        // IntelliJ IDEA Community version.
        val localIde = providers.gradleProperty("localIdePath").orNull
        val buildingAgainstLocalIde = !localIde.isNullOrBlank()
        if (buildingAgainstLocalIde) {
            local(localIde!!)
        } else {
            create(
                providers.gradleProperty("platformType"),
                providers.gradleProperty("platformVersion"),
            )
        }
        bundledPlugins(
            providers.gradleProperty("platformBundledPlugins").map { it.split(',').map(String::trim) },
        )
        // The JSON support is part of the core IntelliJ IDEA Community distribution
        // (so it compiles by default there), but a separately-bundled plugin in
        // product IDEs like GoLand — declare it only when building against a local
        // IDE, so the config-schema classes are on the classpath there too.
        if (buildingAgainstLocalIde) {
            bundledPlugin("com.intellij.modules.json")
        }

        pluginVerifier()
        zipSigner()
        instrumentationTools()
        testFramework(TestFrameworkType.Platform)
    }

    // BasePlatformTestCase (JUnit 3/4) needs the JUnit 4 API on the test classpath.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")
}

kotlin {
    jvmToolchain(providers.gradleProperty("javaVersion").get().toInt())
    compilerOptions {
        // Allow compiling against a newer IDE (e.g. GoLand 2026.1) whose platform
        // classes carry a newer Kotlin metadata version than this build's compiler.
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

intellijPlatform {
    // The plugin's settings are simple; skip the headless searchable-options build.
    buildSearchableOptions = false

    pluginConfiguration {
        id = providers.gradleProperty("pluginId")
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")

        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            // No upper bound: the plugin uses only stable platform APIs, so it stays
            // compatible with current and future IDE builds (e.g. GoLand 2026.1+).
            untilBuild = provider { null }
        }
    }

    pluginVerification {
        ides {
            recommended()
        }
    }
}

// Assemble a TextMate bundle from the shared gad-textmate bundle (its package.json
// already declares the languages + grammars) and copy the config JSON schemas, so
// highlighting and schema validation share a single source of truth across the
// editor plugins.
//
// By default this resolves the `gad-textmate` git submodule vendored in this repo.
// Run `git submodule update --init` (the release workflow checks out submodules)
// so it is populated; otherwise the bundle would be empty and the plugin would
// ship with no syntax highlighting. Override the location with `-PtextmateDir=…`.
val textmateDir = layout.projectDirectory.dir(
    providers.gradleProperty("textmateDir").getOrElse("gad-textmate"),
)

// Fail loudly if the grammars are missing, rather than silently packaging an empty
// TextMate bundle (which installs cleanly but highlights nothing). This is a
// standalone task rather than a `doFirst` on the Copy below, because a Copy with a
// missing/empty source is treated as NO-SOURCE and its actions are skipped — the
// exact case we must catch. A plain task with no outputs always runs. Capture plain
// File values so the check stays configuration-cache-safe.
val checkGrammars by tasks.registering {
    val syntaxesDir = textmateDir.dir("syntaxes").asFile
    val bundleRoot = textmateDir.asFile
    doLast {
        val hasGrammars = syntaxesDir.isDirectory &&
            (syntaxesDir.listFiles { f -> f.name.endsWith(".tmLanguage.json") }?.isNotEmpty() ?: false)
        require(hasGrammars) {
            "gad-textmate grammars not found under $bundleRoot — run " +
                "`git submodule update --init` (or pass -PtextmateDir=<path>)."
        }
    }
}

// A TextMate bundle is a VS Code-style directory: package.json + the grammars and
// language-configuration files it references. Ship the gad-textmate files verbatim.
val bundleGad by tasks.registering(Copy::class) {
    dependsOn(checkGrammars)
    from(textmateDir) {
        include("package.json")
        include("syntaxes/**")
        include("language-configuration.json")
        include("gadx-language-configuration.json")
    }
    into(layout.buildDirectory.dir("generated-resources/bundles/gad"))
}

val copySchemas by tasks.registering(Copy::class) {
    from(textmateDir.dir("schemas")) { include("*.schema.json") }
    into(layout.buildDirectory.dir("generated-resources/schemas"))
}

// Bake the plugin version and the current git commit (id + time) into a
// properties file packaged with the plugin, so the About settings page can show
// exactly which build is installed.
val generateBuildInfo by tasks.registering {
    val outFile = layout.buildDirectory.file("generated-resources/gad-build.properties")
    val pluginVersion = providers.gradleProperty("pluginVersion")
    outputs.file(outFile)
    // what it writes (the commit, the time) is no input Gradle knows of: always
    // made again, or the first build's stays in every plugin after it
    outputs.upToDateWhen { false }
    doLast {
        fun git(vararg a: String): String = try {
            val p = ProcessBuilder(listOf("git") + a).redirectErrorStream(true).start()
            val s = p.inputStream.bufferedReader().readText().trim()
            p.waitFor()
            if (p.exitValue() == 0) s else ""
        } catch (e: Exception) {
            ""
        }
        val builtAt = OffsetDateTime.now().toString()
        val f = outFile.get().asFile
        f.parentFile.mkdirs()
        f.writeText(
            buildString {
                appendLine("version=${pluginVersion.get()}")
                appendLine("commit=${git("rev-parse", "HEAD")}")
                appendLine("commitShort=${git("rev-parse", "--short", "HEAD")}")
                appendLine("commitTime=${git("show", "-s", "--format=%cI", "HEAD")}")
                appendLine("buildTime=$builtAt")
            },
        )
    }
}

sourceSets {
    main {
        resources.srcDir(layout.buildDirectory.dir("generated-resources"))
    }
}

tasks.named("processResources") {
    dependsOn(bundleGad, copySchemas, generateBuildInfo)
}

// BasePlatformTestCase runs on the JUnit 4 runner (no useJUnitPlatform()).
