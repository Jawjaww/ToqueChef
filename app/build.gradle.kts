import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.toquechef"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.toquechef"
        minSdk = 23          // Android 6.0, celui du Monsieur Cuisine Connect
        targetSdk = 28
        // Pour publier une mise à jour : augmenter les deux valeurs puis pousser sur GitHub
        // (la version est publiée automatiquement, voir .github/workflows/release.yml).
        versionCode = 82
        versionName = "0.7.3"
    }

    signingConfigs {
        // Clé officielle : jamais dans le dépôt, uniquement dans les secrets GitHub du dépôt
        // (voir .github/workflows/release.yml, qui la dépose avant de compiler). Un build local
        // sans la clé produit une release non signée ; les builds debug utilisent la clé de test
        // standard d'Android : ils s'installent les uns sur les autres, jamais sur la version
        // officielle.
        if (System.getenv("TOQUE_KEYSTORE") != null) {
            create("toquechef") {
                storeFile = file(System.getenv("TOQUE_KEYSTORE"))
                storeType = "PKCS12"
                storePassword = System.getenv("TOQUE_STORE_PASSWORD")
                keyAlias = "toque"
                keyPassword = System.getenv("TOQUE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Clé de test standard d'Android (celle par défaut), jamais la clé officielle.
        }
        release {
            // R8 : shrinking et obfuscation de la release installée sur le robot.
            isMinifyEnabled = true
            if (System.getenv("TOQUE_KEYSTORE") != null) {
                signingConfig = signingConfigs.getByName("toquechef")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets["main"].java.srcDirs("src/main/kotlin")

    lint {
        // Le lint tourne sur les builds release et bloque sur les erreurs : les avertissements
        // restent visibles dans le rapport (app/build/reports), les erreurs sont des vrais bugs.
        abortOnError = true
        checkReleaseBuilds = true
        // Chaque règle désactivée a sa raison écrite ; une règle qui gêne est désactivée ici,
        // une par une, jamais le lint entier.
        disable += setOf(
            "ExpiredTargetSdkVersion", // target 28 : le robot est un Android 6, c'est la cible
            "OldTargetApi",            // idem
            "SetTextI18n",             // l'i18n passe par tr(), pas par les ressources Android : lint ne le voit pas
            "ViewConstructor",         // les vues custom sont construites en code, jamais gonflées depuis du XML
        )
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
}

dependencies {
    implementation(project(":core"))
}
