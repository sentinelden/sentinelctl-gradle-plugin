plugins {
    `java-gradle-plugin`
}

group = "com.sentinelden"
version = "0.1.0"

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

gradlePlugin {
    website.set("https://sentinelden.com/audit")
    vcsUrl.set("https://github.com/sentinelden/sentinelctl-gradle-plugin")
    plugins {
        create("sentinelctl") {
            id = "com.sentinelden.sentinelctl"
            implementationClass = "com.sentinelden.sentinelctl.SentinelctlPlugin"
            displayName = "sentinelctl audit"
            description = "Audits Android builds with sentinelctl, the free SentinelDen Studio CLI, and fails the build on findings. The build is never uploaded."
            tags.set(listOf("security", "android", "mobile", "sast", "sbom", "masvs"))
        }
    }
}
