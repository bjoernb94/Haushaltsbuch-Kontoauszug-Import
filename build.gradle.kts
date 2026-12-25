import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.maven.publish)
}

group = "io.github.bjoernb94"

kotlin {
	// Die öffentliche Schnittstelle braucht ausdrückliche Sichtbarkeit und Typen.
	explicitApi()
	// Bytecode höchstens für die Java-Version des Backends (java.version in dessen pom.xml).
	jvmToolchain(25)

	jvm {
		compilerOptions {
			jvmTarget.set(JvmTarget.JVM_25)
		}
	}

	sourceSets {
		// Nur auf der JVM: Text aus PDFs auslesen (Apache-2.0). Der gemeinsame Code liest danach den Text.
		jvmMain.dependencies {
			implementation(libs.pdfbox)
		}
		commonTest.dependencies {
			implementation(kotlin("test"))
		}
		// Prüft aus Java heraus, dass sich die Schnittstelle im Backend ohne Kotlin-Kenntnisse nutzen lässt.
		jvmTest.dependencies {
			implementation(project.dependencies.platform(libs.junit.bom))
			implementation(libs.junit.jupiter)
			runtimeOnly(libs.junit.platform.launcher)
		}
	}
}

tasks.withType<Test>().configureEach {
	useJUnitPlatform()
}

mavenPublishing {
	configure(KotlinMultiplatform(javadocJar = JavadocJar.Empty(), sourcesJar = true))
	publishToMavenCentral(automaticRelease = true)
	// Signiert nur, wenn ein Schlüssel da ist (Release-Workflow); publishToMavenLocal geht auch ohne.
	if (providers.gradleProperty("signingInMemoryKey").isPresent) {
		signAllPublications()
	}
	coordinates(group.toString(), rootProject.name, version.toString())

	pom {
		name.set("Haushaltsbuch Kontoauszug-Import")
		description.set("Liest Kontoauszüge von Banken (CSV, PDF, CAMT.053) für das Haushaltsbuch.")
		url.set("https://github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import")
		licenses {
			license {
				name.set("GNU Affero General Public License v3.0 or later")
				url.set("https://www.gnu.org/licenses/agpl-3.0.txt")
				distribution.set("repo")
			}
		}
		developers {
			developer {
				id.set("bjoernb94")
				url.set("https://github.com/bjoernb94")
			}
		}
		scm {
			url.set("https://github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import")
			connection.set("scm:git:https://github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import.git")
			developerConnection.set("scm:git:ssh://git@github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import.git")
		}
	}
}
