version = "0.1.17"

dependencies {
    compileOnly("com.google.code.gson:gson:2.11.0")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
}

tasks.processResources {
    filteringCharset = "UTF-8"
}

// BreezyCore 0.1.17 silent admin-action notifications.
