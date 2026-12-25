version = "0.1.16"

dependencies {
    compileOnly("com.google.code.gson:gson:2.11.0")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

tasks.processResources {
    filteringCharset = "UTF-8"
}

// BreezyCore 0.1.16 crate shop and lucky key drops.
