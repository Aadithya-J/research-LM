plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.researchlm"
version = "0.1.0"

base {
    archivesName.set("researchlm-backend")
}

description = "ResearchLM - Java Backend"

java {
    toolchain {
        // CI and the container use Java 21. A local override lets developers
        // compile with an installed newer JDK when toolchain provisioning is
        // unavailable, while --release below keeps the bytecode compatible.
        val configuredToolchain = (project.findProperty("javaToolchainVersion") as String?)?.toIntOrNull() ?: 21
        languageVersion = JavaLanguageVersion.of(configuredToolchain)
    }
}

repositories {
    mavenCentral()
}

// Mockito's inline mock maker needs instrumentation on recent JDKs. Supplying
// Mockito as a test JVM agent keeps tests reliable on developer machines and CI
// without requiring self-attachment permissions.
val mockitoAgent = configurations.create("mockitoAgent") {
    isTransitive = false
}

extra["springAiVersion"] = "1.0.0"

dependencyManagement {
    imports {
        mavenBom("org.springframework.ai:spring-ai-bom:${property("springAiVersion")}")
    }
}

dependencies {
    // Core Spring
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // Messaging
    implementation("org.springframework.kafka:spring-kafka")

    // DB + migrations
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // OpenAPI
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.9")

    // Observability
    implementation("io.micrometer:micrometer-registry-prometheus")

    // AI
    implementation("org.springframework.ai:spring-ai-starter-vector-store-qdrant")

    // S3-compatible object storage (MinIO locally, R2-compatible endpoints in production)
    implementation("io.minio:minio:8.2.2")

    // Text extraction for uploaded PDF, DOCX, PPTX, and XLSX sources
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
    implementation("org.apache.poi:poi-ooxml:5.5.1")

    // Utilities
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")
    implementation("net.logstash.logback:logstash-logback-encoder:8.0")
    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    mockitoAgent("org.mockito:mockito-core")
    testImplementation("org.springframework.kafka:spring-kafka-test")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:kafka")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
    // Resolve the test-only agent when a test task actually runs. Resolving
    // it during configuration makes production bootJar depend on the test
    // cache and can fail in a clean Docker build with a stale metadata entry.
    doFirst {
        jvmArgs("-javaagent:${mockitoAgent.singleFile.absolutePath}")
    }
    maxParallelForks = 1
    maxHeapSize = "768m"
    jvmArgs("-XX:MaxMetaspaceSize=384m", "-XX:+UseSerialGC")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}
