plugins {
    kotlin("jvm") version "1.9.23"
    application
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

group = "com.escaperoom"
version = "1.0.0"

repositories {
    mavenCentral()
}

val vertxVersion = "4.5.7"

dependencies {
    implementation(platform("io.vertx:vertx-stack-depchain:$vertxVersion"))
    implementation("io.vertx:vertx-core")
    implementation("io.vertx:vertx-web")
    implementation("io.vertx:vertx-jdbc-client")
    implementation("io.vertx:vertx-sql-client")
    implementation("io.vertx:vertx-lang-kotlin")
    implementation("io.vertx:vertx-lang-kotlin-coroutines")
    implementation("org.xerial:sqlite-jdbc:3.45.3.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.1")

    testImplementation("io.vertx:vertx-junit5")
    testImplementation("io.vertx:vertx-web-client")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}

tasks.test {
    useJUnitPlatform()
}

application {
    mainClass.set("com.escaperoom.MainVerticle")
}

kotlin {
    jvmToolchain(19)
}

tasks.shadowJar {
    archiveClassifier.set("fat")
    manifest {
        attributes["Main-Class"] = "com.escaperoom.MainVerticle"
    }
    mergeServiceFiles()
}

tasks.named("build") {
    dependsOn(tasks.shadowJar)
}

