subprojects {
    group = "me.cedricrev"
    version = "1.0.0" + (findProperty("devBuild")?.let { "-dev+$it" } ?: "")

    repositories {
        mavenCentral()
        maven("https://hub.spigotmc.org/nexus/content/repositories/public/")
        maven("https://libraries.minecraft.net/")
        maven("https://repo.opencollab.dev/main/")
        maven("https://repo.extendedclip.com/releases/")
        maven("https://jitpack.io")
    }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        }

        tasks.withType<JavaCompile>().configureEach {
            options.release.set(21)
            options.encoding = "UTF-8"
            options.compilerArgs.add("-parameters")
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
    }
}
