import groovy.json.JsonOutput
import java.util.zip.ZipFile
import org.w3c.dom.Element
import org.gradle.maven.MavenModule
import org.gradle.maven.MavenPomArtifact
import org.gradle.api.artifacts.result.ResolvedArtifactResult
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

val personalPreview = providers.gradleProperty("personalPreview").orNull == "true"

android {
    namespace = "com.aqua_ix.youbimiku"
    compileSdk = 36
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    defaultConfig {
        applicationId = "comviewaquahp.google.sites.youbimiku"
        minSdk = 24
        targetSdk = 36
        versionCode = 114
        manifestPlaceholders["productLabel"] = "ユビキタ初音ミク"
        versionName = "10.0"
    }
    if (personalPreview) {
        buildTypes.getByName("debug") {
            applicationIdSuffix = ".preview"
            manifestPlaceholders["productLabel"] = "ユビキタ初音ミク Preview"
        }
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    buildFeatures { resValues = true; compose = true; buildConfig = true }
    sourceSets.maybeCreate("showcase").res.srcDir("../../companion/ui/src/jvmMain/resources")
    flavorDimensions += "distribution"
    productFlavors {
        create("product") {
            dimension = "distribution"
            fun setting(key: String) = providers.gradleProperty(key).orNull.orEmpty().also {
                require(it.matches(Regex("[a-zA-Z0-9_-]*")))
            }
            resValue("string", "games_project_id", setting("gamesProjectId"))
            for (key in listOf("levelPlayAppKey", "levelPlayRewardedId", "achievementFirstChat",
                "achievementHundredChats", "achievementPet", "achievementFocus", "achievementWeek",
                "achievementMiku", "achievementRin", "achievementLen")) {
                buildConfigField("String", key, "\"${setting(key)}\"")
            }
            val endpoint = providers.gradleProperty("chatEndpoint").orNull.orEmpty()
            require(endpoint.isEmpty() || Regex("https://[a-zA-Z0-9.-]+/v1/chat").matches(endpoint))
            buildConfigField("String", "CHAT_ENDPOINT", "\"$endpoint\"")
        }
        create("showcase") {
            dimension = "distribution"
            applicationId = "com.aqua_ix.companion.showcase"
        }
    }
}

val verifyReleaseModels = tasks.register("verifyReleaseModels") {
    val models = layout.projectDirectory.dir("src/product/assets/models")
    inputs.dir(models)
    doLast {
        for (id in listOf("miku", "rin", "len")) {
            val file = models.file("$id.vrm").asFile
            check(file.isFile && file.length() > 12 && file.inputStream().use {
                it.readNBytes(4).contentEquals("glTF".toByteArray())
            }) { "Missing or invalid VRM: $file" }
        }
    }
}

tasks.matching { it.name == "preProductReleaseBuild" }.configureEach {
    dependsOn(verifyReleaseModels)
}

tasks.matching { it.name.startsWith("processShowcase") && it.name.endsWith("GoogleServices") }
    .configureEach { enabled = false }

dependencies {
    implementation(project(":companion:ui"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    "productImplementation"(project(":companion:database"))
    "productImplementation"("com.google.android.gms:play-services-games-v2:20.1.2")
    "productImplementation"("com.unity3d.ads-mediation:mediation-sdk:9.1.0")
    constraints { "productImplementation"("com.unity3d.ads-mediation:adquality-sdk:9.1.0") { version { strictly("9.1.0") } } }
    "productImplementation"(project(":providers:cloudflare"))
    "productImplementation"("io.ktor:ktor-client-okhttp:3.3.2")
    "productImplementation"(platform("com.google.firebase:firebase-bom:34.5.0"))
    "productImplementation"("com.google.firebase:firebase-auth")
    "productImplementation"("com.google.firebase:firebase-appcheck-playintegrity")
    "productImplementation"("com.google.firebase:firebase-analytics")
    "productImplementation"("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    listOf("https.proxyHost", "https.proxyPort", "javax.net.ssl.trustStore").forEach { key ->
        System.getProperty(key)?.let { systemProperty(key, it) }
    }
}

abstract class BundleVrm : Exec() {
    @get:OutputDirectory abstract val output: DirectoryProperty

    init {
        commandLine("node", "build.mjs")
        argumentProviders.add(CommandLineArgumentProvider { listOf(output.get().asFile.absolutePath) })
    }
}

androidComponents.onVariants(androidComponents.selector().withFlavor("distribution" to "product")) { variant ->
    val vrmDir = rootProject.file("providers/vrm")
    val task = tasks.register<BundleVrm>("bundle${variant.name.replaceFirstChar { it.uppercase() }}Vrm") {
        workingDir(vrmDir)
        inputs.files(listOf("build.mjs", "package.json", "package-lock.json", "motion.js", "viewer.js", "index.html")
            .map { vrmDir.resolve(it) })
    }
    variant.sources.assets?.addGeneratedSourceDirectory(task, BundleVrm::output)
}

object LicensePom {
    fun parser() = DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder()

    private fun Element.children(tag: String) = (0 until childNodes.length)
        .mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == tag }

    fun licenses(root: Element) = root.children("licenses").flatMap { it.children("license") }

    fun parent(root: Element): String? {
        val parent = root.children("parent").firstOrNull() ?: return null
        return listOf("groupId", "artifactId", "version").joinToString(":") {
            parent.children(it).single().textContent.trim()
        }
    }

    fun coordinates(root: Element): String {
        val parent = root.children("parent").firstOrNull()
        return listOf("groupId", "artifactId", "version").joinToString(":") { key ->
            (root.children(key).firstOrNull() ?: parent!!.children(key).single()).textContent.trim()
        }
    }
}

abstract class DependencyList : DefaultTask() {
    @get:Input abstract val modules: ListProperty<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE)
    abstract val poms: ConfigurableFileCollection
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val jars: ConfigurableFileCollection
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun generate() {
        val parser = LicensePom.parser()
        val descriptors = poms.files.map { parser.parse(it).documentElement }.associateBy(LicensePom::coordinates)
        val notices = mutableListOf<Map<String, String>>()
        for (module in modules.get()) {
            val (_, name, version) = module.split(':')
            val visited = mutableSetOf<String>()
            var key = module
            var licenses: List<Element>
            while (true) {
                check(visited.add(key)) { "Parent cycle for $module" }
                val pom = checkNotNull(descriptors[key]) { "No POM for $key" }
                licenses = LicensePom.licenses(pom)
                if (licenses.isNotEmpty()) break
                key = checkNotNull(LicensePom.parent(pom)) { "Missing license for $module" }
            }
            val terms = licenses.map { license ->
                val title = license.getElementsByTagName("name").item(0).textContent.trim()
                val url = license.getElementsByTagName("url").item(0)?.textContent.orEmpty().trim()
                when {
                    title.contains("Apache") && title.contains("2.0") -> "Apache 2.0" to ""
                    title == "BSD-3-Clause" && name == "datastore-preferences-external-protobuf" -> "Protobuf · BSD-3-Clause" to ""
                    title.contains("MIT") -> {
                        val jar = jars.files.single { it.name == "$name-$version.jar" }
                        val text = ZipFile(jar).use { archive ->
                            val entry = checkNotNull(archive.getEntry("META-INF/LICENSE.txt")) { "Missing license in $jar" }
                            archive.getInputStream(entry).bufferedReader().use { it.readText() }
                        }
                        "MIT" to text
                    }
                    else -> title to url
                }
            }
            for ((title, text) in terms) {
                val file = when (title) {
                    "Apache 2.0" -> "Apache.txt"
                    "Protobuf · BSD-3-Clause" -> "Protobuf.txt"
                    else -> ""
                }
                notices.add(mapOf("module" to module, "title" to title, "file" to file, "text" to text))
            }
        }
        val dir = output.get().asFile.apply { mkdirs() }
        dir.resolve("dependencies.txt").delete()
        dir.resolve("licenses.json").writeText(JsonOutput.toJson(notices))
    }
}

androidComponents.onVariants { variant ->
    val runtime = variant.runtimeConfiguration
    val ids = providers.provider {
        runtime.incoming.resolutionResult.allComponents.map { it.id }
            .filterIsInstance<org.gradle.api.artifacts.component.ModuleComponentIdentifier>()
    }
    val factory = project.dependencies
    val offline = gradle.startParameter.isOffline
    val cache = gradle.gradleUserHomeDir.resolve("caches/modules-2/files-2.1")
    val metadata = ids.map { modules ->
        val files = if (offline) {
            // Gradle caches descriptor POMs even when @pom was never requested as an artifact.
            modules.map { id ->
                val dir = cache.resolve("${id.group}/${id.module}/${id.version}")
                dir.walk().filter { it.name == "${id.module}-${id.version}.pom" }.singleOrNull()
                    ?: error("Missing or ambiguous cached POM for $id. Run without --offline.")
            }
        } else {
            val result = factory.createArtifactResolutionQuery().forComponents(modules)
                .withArtifacts(MavenModule::class.java, MavenPomArtifact::class.java).execute()
            result.resolvedComponents.flatMap { component ->
                component.getArtifacts(MavenPomArtifact::class.java).filterIsInstance<ResolvedArtifactResult>().map { it.file }
            }
        }
        val result = files.toMutableSet()
        val parser = LicensePom.parser()
        val pending = ArrayDeque(files)
        while (pending.isNotEmpty()) {
            val root = parser.parse(pending.removeFirst()).documentElement
            if (LicensePom.licenses(root).isNotEmpty()) continue
            val parent = LicensePom.parent(root) ?: continue
            val (group, name, version) = parent.split(':')
            val file = if (offline) {
                cache.resolve("$group/$name/$version").walk().single { it.name == "$name-$version.pom" }
            } else {
                factory.createArtifactResolutionQuery().forModule(group, name, version)
                    .withArtifacts(MavenModule::class.java, MavenPomArtifact::class.java).execute()
                    .resolvedComponents.single().getArtifacts(MavenPomArtifact::class.java)
                    .filterIsInstance<ResolvedArtifactResult>().single().file
            }
            if (result.add(file)) pending.addLast(file)
        }
        result
    }
    val task = tasks.register<DependencyList>("write${variant.name.replaceFirstChar { it.uppercase() }}Dependencies") {
        modules.set(ids.map { modules -> modules.map { it.displayName }.sorted() })
        poms.from(metadata)
        jars.from(runtime.incoming.artifactView {
            componentFilter { it is org.gradle.api.artifacts.component.ModuleComponentIdentifier }
        }.files.filter { it.extension == "jar" })
    }
    variant.sources.assets?.addGeneratedSourceDirectory(task, DependencyList::output)
}

abstract class PersonalConnection : DefaultTask() {
    @get:InputFile abstract val connection: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun generate() {
        val value = connection.get().asFile.readText().trim()
        require(Regex("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}").matches(value))
        val file = output.file("personal.connection").get().asFile
        file.parentFile.mkdirs()
        file.writeText(value)
    }
}

providers.gradleProperty("previewConnection").orNull?.let { path ->
    require(personalPreview)
    require(!providers.gradleProperty("chatEndpoint").orNull.isNullOrBlank())
    androidComponents.onVariants(androidComponents.selector().withName("productDebug")) { variant ->
        val task = tasks.register<PersonalConnection>("preparePersonalConnection") {
            connection.set(rootProject.file(path))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, PersonalConnection::output)
    }
}
