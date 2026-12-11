plugins {
    java
    id("org.springframework.boot") version "3.3.5"
    id("io.spring.dependency-management") version "1.1.6"
}

group = "com.snigdha"
version = "0.1.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
    // Confluent artifacts (Avro serializer for Schema Registry) are not on Maven Central
    maven { url = uri("https://packages.confluent.io/maven/") }
}

val confluentVersion = "7.6.1"
val kerberosVersion = "2.1.1"

dependencies {
    // Web, REST, validation
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // Persistence: JPA / Hibernate on IBM DB2
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("com.ibm.db2:jcc")

    // Batch: nightly settlement reconciliation
    implementation("org.springframework.boot:spring-boot-starter-batch")

    // SOAP: contract-first Spring Web Services with JAXB
    implementation("org.springframework.boot:spring-boot-starter-web-services")
    implementation("wsdl4j:wsdl4j")
    implementation("jakarta.xml.bind:jakarta.xml.bind-api")
    runtimeOnly("org.glassfish.jaxb:jaxb-runtime")

    // Messaging: RabbitMQ (AMQP) and Confluent Kafka with Avro + Schema Registry
    implementation("org.springframework.boot:spring-boot-starter-amqp")
    implementation("org.springframework.kafka:spring-kafka")
    implementation("org.apache.avro:avro:1.11.3")
    implementation("io.confluent:kafka-avro-serializer:$confluentVersion")

    // Security: Kerberos / SPNEGO and SiteMinder-style header pre-authentication
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.security.kerberos:spring-security-kerberos-core:$kerberosVersion")
    implementation("org.springframework.security.kerberos:spring-security-kerberos-web:$kerberosVersion")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
}
