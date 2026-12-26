version = "0.1.24"

dependencies {
    compileOnly("com.google.code.gson:gson:2.11.0")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

tasks.processResources {
    filteringCharset = "UTF-8"
}

// BreezyCore 0.1.22 adds private admin-action notifications on top of 0.1.21.
