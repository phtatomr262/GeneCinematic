/*
 * GeneCinematicBridge 服务端桥接插件（Paper 1.20.1 / Java 17）
 *
 *   ./gradlew build  ->  build/libs/GeneCinematicBridge-1_0_0.jar
 *
 * 编译期依赖：
 *   - paper-api（repo.papermc.io）
 *   - netty（Maven Central，Paper 运行时自带，只用于粒子包过滤）
 *   - MythicMobs：不从网上拉。src/mmstubs 里是按 MythicMobsPremium-5.7.2.jar 的方法签名写的空壳，
 *     只参与编译、不打进 jar，运行时用服务器上真正的 MythicMobs。
 */
plugins {
    java
}

val buildNumber: String? = System.getenv("BUILD_NUMBER")
group = providers.gradleProperty("group").get()
version = providers.gradleProperty("version").get().let { v -> if (buildNumber != null) "$v.$buildNumber" else v }

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

val mmstubs: SourceSet = sourceSets.create("mmstubs")

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT")
    compileOnly("io.netty:netty-all:4.1.97.Final")
    "mmstubsCompileOnly"("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT")
    compileOnly(mmstubs.output)
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("version", project.version)
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveFileName.set("GeneCinematicBridge-${project.version.toString().replace('.', '_')}.jar")
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
