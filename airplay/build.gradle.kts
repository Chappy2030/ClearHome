// AirPlay receiver library: java-airplay by Sergei Fedorov (MIT, see LICENSE), with small changes
// so it runs on Android 11 (no Linux epoll, no Java 17+ only calls, made-up device ID).
plugins {
    id("com.android.library")
}

android {
    namespace = "com.github.serezhka.airplay"
    compileSdk = 37
    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    api("org.slf4j:slf4j-api:2.0.17")
    implementation("com.googlecode.plist:dd-plist:1.30")
    implementation("net.i2p.crypto:eddsa:0.3.0")
    implementation("org.whispersystems:curve25519-java:0.5.0")
    implementation("org.jmdns:jmdns:3.6.1")
    implementation("io.netty:netty-codec-http:4.2.20.Final")
    implementation("io.netty:netty-handler:4.2.20.Final")
    implementation("io.netty:netty-transport:4.2.20.Final")
    implementation("io.lindstrom:m3u8-parser:0.30")
    compileOnly("org.projectlombok:lombok:1.18.48")
    annotationProcessor("org.projectlombok:lombok:1.18.48")
}
