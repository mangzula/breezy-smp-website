version = "0.1.66"

dependencies {
    compileOnly("com.google.code.gson:gson:2.11.0")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("net.dmulloy2:ProtocolLib:5.4.0")
}

tasks.processResources {
    filteringCharset = "UTF-8"
}

// BreezyCore 0.1.61 shows home names only in the Java homes list.

// Rebuild 0.1.61 after the homes-list label correction.

// 0.1.62: compact, two-column homes dialogs and short static action labels.

// Rebuild compact homes dialog patch.

// Final CI trigger for compact home dialogs 0.1.62.

// 0.1.63: static settings labels, compact Money formatting, and /friends alias.

// Trigger final CI with the Breezy SMP pause-menu label and colored settings icons.
