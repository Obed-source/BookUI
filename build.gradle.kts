plugins {
    java
}

group = "dev.bookui"

val paperApi: String by project

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/") { content { includeGroup("org.spigotmc") } }
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

// Double page view: needs the Dialog API (Paper 1.21.7+), so it is compiled against Paper 1.21.11
// in its own source set and loaded by reflection only on servers that have the API. The core stays 1.20.6.
val paperDialogApi = "1.21.11-R0.1-SNAPSHOT"

// Spigot has no Adventure: it goes in the jar. Paper has its own and uses that one.
val adventure = "4.26.1"
val bundled by configurations.creating { isTransitive = true }

sourceSets {
    create("dialog") {
        compileClasspath += sourceSets.main.get().output
    }
    // Spigot: texts and dialogs by its own API. Loaded only there.
    create("spigot") {
        compileClasspath += sourceSets.main.get().output
    }
    // Offline layout checker: builds every page with Adventure only (no server) and measures widths/lines.
    create("layoutcheck") {
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath
    }
}

dependencies {
    // Paper API (compileOnly). The only library in the jar is Adventure, for Spigot.
    compileOnly("io.papermc.paper:paper-api:$paperApi")
    listOf("api", "text-minimessage", "text-serializer-gson", "text-serializer-plain").forEach {
        bundled("net.kyori:adventure-$it:$adventure") { exclude(group = "com.google.code.gson"); exclude(group = "org.jetbrains"); exclude(group = "org.jspecify") }
        "spigotCompileOnly"("net.kyori:adventure-$it:$adventure")
    }
    "spigotCompileOnly"("org.spigotmc:spigot-api:1.21.11-R0.2-SNAPSHOT")
    "dialogCompileOnly"("io.papermc.paper:paper-api:$paperDialogApi")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

// ----- Resource pack -------------------------------------------------------
val packDir = layout.projectDirectory.dir("resourcepack")
val generatorClasspath by configurations.creating
dependencies { generatorClasspath("com.google.code.gson:gson:2.11.0") }   // to read the client's font JSON

val generateAssets by tasks.registering(Exec::class) {
    group = "bookui"
    description = "Regenerates textures + font JSON of the resource pack (tools/GenerateAssets.java)."
    val javaExe = javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }
        .get().executablePath.asFile.absolutePath
    commandLine(javaExe, "-cp", generatorClasspath.asPath, "tools/GenerateAssets.java", "resourcepack")
}

// One installable ZIP per book theme: resourcepack/ (glyphs) + themes/<name>/ (book screen textures).
val themes = file("themes").listFiles()!!.filter { it.isDirectory }.map { it.name }.sorted()
val themeZips = themes.map { theme ->
    tasks.register<Zip>("resourcePackZip-$theme") {
        group = "bookui"
        description = "Builds BookUI-ResourcePack-$theme.zip"
        from(packDir)
        from("themes/$theme") { exclude("THEME.md") }
        archiveFileName.set("BookUI-ResourcePack-$theme.zip")
        destinationDirectory.set(layout.buildDirectory.dir("resourcepack"))
        isPreserveFileTimestamps = false   // reproducible zip -> stable SHA-1
        isReproducibleFileOrder = true
    }
}
val resourcePackZip by tasks.registering {
    group = "bookui"
    description = "Builds every theme's resource pack ZIP."
    dependsOn(themeZips)
}

// The books that come with the plugin (demos/<name>/: text + pictures) -> books/<name>.bookui inside the JAR.
val sampleBooks = listOf("server", "classes", "technomagic").map { name ->
    tasks.register<Zip>("sampleBook-$name") {
        from("demos/$name")
        archiveFileName.set("$name.bookui")
        destinationDirectory.set(layout.buildDirectory.dir("books"))
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}

tasks.processResources {
    sampleBooks.forEach { b -> from(b) { into("books") } }
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
    // The ZIP travels inside the JAR so the plugin can read glyph metrics and (optionally) self-host it.
    themeZips.forEach { z -> from(z) { rename { it.replace("BookUI-ResourcePack-", "bookui-pack-") } } }
}

tasks.jar {
    archiveFileName.set("BookUI-${project.version}.jar")
    from(sourceSets["dialog"].output, sourceSets["spigot"].output)
    from({ bundled.map { zipTree(it) } }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/maven/**", "META-INF/versions/**", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class", "META-INF/LICENSE*", "META-INF/proguard/**")
    }
    from("licenses") { into("META-INF/licenses") }
    manifest.attributes("paperweight-mappings-namespace" to "mojang")     // it uses nothing of the game on Paper: no need to translate it
}

val layoutCheck by tasks.registering(JavaExec::class) {
    group = "bookui"
    description = "Builds the book offline and reports page widths / line counts."
    dependsOn(resourcePackZip, "layoutcheckClasses")
    classpath = sourceSets["layoutcheck"].runtimeClasspath
    mainClass.set("dev.bookui.LayoutCheck")
    args(themeZips.first().get().archiveFile.get().asFile.absolutePath, (findProperty("book") ?: "build/books/server.bookui").toString(), *(if (hasProperty("vanilla")) arrayOf("vanilla") else arrayOf()))
}

val filmCheck by tasks.registering(JavaExec::class) {
    group = "bookui"
    description = "Checks that animated pages look the same as drawing them again on every tick, and measures both."
    dependsOn(resourcePackZip, "layoutcheckClasses")
    classpath = sourceSets["layoutcheck"].runtimeClasspath
    mainClass.set("dev.bookui.FilmCheck")
    args(themeZips.first().get().archiveFile.get().asFile.absolutePath)
    args(file("build/books").listFiles()?.filter { it.name.endsWith(".bookui") || it.name.endsWith(".booklab") }?.map { it.absolutePath } ?: listOf<String>())
}

val packCheck by tasks.registering(JavaExec::class) {
    group = "bookui"
    description = "Puts several books in one pack and checks that nothing is stored twice (-Pbooks=a.bb,b.bookui)."
    dependsOn(resourcePackZip, "layoutcheckClasses")
    classpath = sourceSets["layoutcheck"].runtimeClasspath
    mainClass.set("dev.bookui.PackCheck")
    args(themeZips.first().get().archiveFile.get().asFile.absolutePath, "build/packcheck.txt")
    args(findProperty("books")?.toString()?.split(",") ?: file("build/books").listFiles()?.filter { it.name.endsWith(".bookui") }?.map { it.absolutePath } ?: listOf<String>())
}

val skillData by tasks.registering(JavaExec::class) {
    group = "bookui"
    description = "Lists every picture name a book can use (build/skill-names.tsv), for tools/skill_data.py."
    dependsOn(resourcePackZip, "layoutcheckClasses")
    classpath = sourceSets["layoutcheck"].runtimeClasspath
    mainClass.set("dev.bookui.SkillData")
    args(themeZips.first().get().archiveFile.get().asFile.absolutePath)
}

// For other plugins: what they compile against (compileOnly), with its documentation.
val apiJar by tasks.registering(Jar::class) {
    group = "bookui"
    archiveFileName.set("BookUI-API-${project.version}.jar")
    from(sourceSets.main.get().output) { include("dev/bookui/api/**") }
    from(sourceSets.main.get().java) { include("dev/bookui/api/**") }
}

tasks.build { dependsOn(resourcePackZip, apiJar) }
