plugins {
    `java-library`
    `maven-publish`
}

java {
    withSourcesJar()
}

dependencies {
    compileOnly(libs.spigot.api)

    testImplementation(libs.spigot.api)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "mclaims-api"
            from(components["java"])
        }
    }
}
