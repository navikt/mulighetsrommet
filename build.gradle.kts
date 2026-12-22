import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jlleitschuh.gradle.ktlint.KtlintExtension

group = "no.nav.mulighetsrommet"
version = "0.0.1"

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint) apply false
}

allprojects {
    // Apply ktlint for all projects
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    configure<KtlintExtension> {
        version = rootProject.libs.ktlint.get().version
    }

    dependencyLocking {
        lockMode = LockMode.STRICT
        lockAllConfigurations()
    }

    tasks.register("lockConfigurations") {
        description = "Locks all resolvable configurations"
        doLast {
            configurations.filter { it.isCanBeResolved }.forEach { runCatching { it.resolve() } }
        }
    }

    tasks.withType<KotlinCompile> {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
            freeCompilerArgs.add("-Xname-based-destructuring=complete")
        }
    }

    tasks.withType<JavaCompile> {
        targetCompatibility = "21"
        options.encoding = "UTF-8"
    }

    tasks.withType<Test> {
        val isCI = System.getenv("CI") == "true"

        failFast = isCI

        useJUnitPlatform()

        // Run tests in parallel
        maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).takeIf { it > 0 } ?: 1

        testLogging {
            showCauses = true
            showExceptions = true
            exceptionFormat = if (isCI) {
                TestExceptionFormat.FULL
            } else {
                TestExceptionFormat.SHORT
            }
            events(TestLogEvent.SKIPPED, TestLogEvent.FAILED)
        }
    }

    repositories {
        mavenCentral()

        maven {
            // Needed for kafka
            url = uri("https://packages.confluent.io/maven/")
        }

        maven {
            // Needed for Nav-packages
            url = uri("https://github-package-registry-mirror.gc.nav.no/cached/maven-release")
        }
    }
}

subprojects {
    // Vi har ikke Jackson som en direkte avhengighet, men flere biblioteker drar det inn transitivt.
    // Disse constraintene lar oss overstyre versjonene sentralt når CVE-er dukker opp.
    fun addJacksonVersionConstraints(configurationName: String) {
        dependencies {
            constraints {
                add(configurationName, rootProject.libs.jackson2.bom) {
                    because("CVE i transitive avhengigheter til Jackson 2")
                }
                add(configurationName, rootProject.libs.jackson3.bom) {
                    because("CVE i transitive avhengigheter til Jackson 3")
                }
            }
        }
    }

    fun addNettyVersionConstraints(configurationName: String) {
        dependencies {
            constraints {
                add(configurationName, rootProject.libs.netty.bom) {
                    because("CVE i transitive avhengigheter til Netty")
                }
            }
        }
    }

    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        addJacksonVersionConstraints("implementation")
        addNettyVersionConstraints("implementation")
    }

    pluginManager.withPlugin("java-test-fixtures") {
        addJacksonVersionConstraints("testFixturesImplementation")
        addNettyVersionConstraints("testFixturesImplementation")
    }
}

tasks.register("writeLocks") {
    val configCacheRequested = (gradle as org.gradle.api.internal.GradleInternal)
        .services.get(BuildFeatures::class.java)
        .configurationCache.requested.getOrElse(false)
    if (!gradle.startParameter.isWriteDependencyLocks || configCacheRequested) {
        throw GradleException(":writeLocks must be run with: ./gradlew writeLocks --write-locks --no-configuration-cache")
    }

    dependsOn(subprojects.map { "${it.path}:lockConfigurations" })
}
