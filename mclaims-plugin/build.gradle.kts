plugins {
    java
    alias(libs.plugins.shadow)
}

dependencies {
    compileOnly(libs.spigot.api)
    compileOnly(libs.brigadier)
    compileOnly(libs.placeholderapi) { isTransitive = false }

    implementation(project(":mclaims-api"))
    implementation(libs.mseries.core)

    testImplementation(libs.spigot.api)
    testImplementation(libs.placeholderapi) { isTransitive = false }
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
    testRuntimeOnly(libs.sqlite.jdbc)
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching(listOf("plugin.yml", "paper-plugin.yml")) {
        expand(props)
    }
}

tasks.shadowJar {
    archiveClassifier.set("")
    archiveFileName.set("MClaims-${project.version}.jar")

    val lib = "me.cedricrev.mclaims.lib"
    relocate("me.cedricrev.mseries.core", "$lib.core")
    relocate("org.incendo.cloud", "$lib.cloud")
    relocate("io.leangen.geantyref", "$lib.geantyref")
    relocate("net.kyori", "$lib.kyori")
    relocate("com.zaxxer.hikari", "$lib.hikari")

    dependencies {
        exclude(dependency("org.slf4j:.*"))
        exclude(dependency("com.google.code.gson:.*"))
        exclude(dependency("org.checkerframework:.*"))
        exclude(dependency("org.apiguardian:.*"))
        exclude(dependency("org.jetbrains:annotations"))
        exclude(dependency("org.jspecify:.*"))
    }
    exclude("META-INF/maven/**")
    exclude("META-INF/services/javax.annotation.processing.Processor")
    exclude("META-INF/gradle/**")
    mergeServiceFiles()
}

tasks.jar {
    enabled = false
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
