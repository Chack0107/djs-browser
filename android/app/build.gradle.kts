import java.util.Properties

plugins { id("com.android.application") }

// Mismo motor que la versión de escritorio (runtime/gecko). Al subirlo, probar en el emulador.
val gecko = "162.0.20261218144139"

// La llave de firma vive fuera del repositorio. Sin ella no se puede actualizar la app instalada.
val firma = Properties().apply {
    val f = file("${System.getProperty("user.home")}/.config/djs-browser-android/firma.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// El inicio es el mismo del PC (newtab/index.html) empaquetado como extensión interna, más movil.css y movil.js.
val inicio = layout.buildDirectory.dir("inicio")
val armarInicio by tasks.registering {
    val pagina = rootDir.resolve("../newtab")
    val extra = projectDir.resolve("src/main/inicio")
    val salida = inicio
    inputs.dir(pagina)
    inputs.dir(extra)
    outputs.dir(salida)
    doLast {
        val d = salida.get().asFile.resolve("inicio")
        d.deleteRecursively()
        d.mkdirs()
        for (c in listOf("fonts", "wallpapers")) pagina.resolve(c).copyRecursively(d.resolve(c))
        for (c in listOf("movil.css", "movil.js")) extra.resolve(c).copyTo(d.resolve(c))
        var h = pagina.resolve("index.html").readText()
        fun cambia(a: String, b: String) { check(h.split(a).size == 2) { "newtab/index.html cambió: no encuentro «$a»" }; h = h.replace(a, b) }
        // Una extensión no admite código dentro del HTML: va en su propio archivo.
        val desde = h.indexOf("<script>")
        val hasta = h.lastIndexOf("</script>")
        check(desde > 0 && hasta > desde && h.indexOf("<script", desde + 1) < 0)
        d.resolve("inicio.js").writeText(h.substring(desde + 8, hasta))
        h = h.substring(0, desde) + "<script src=\"movil.js\"></script><script src=\"inicio.js\">" + h.substring(hasta)
        cambia("<html lang=\"es\">", "<html lang=\"es\" class=\"movil\">")
        cambia("script-src 'unsafe-inline'", "script-src 'self'")
        cambia("style-src 'unsafe-inline'", "style-src 'self' 'unsafe-inline'")
        cambia("initial-scale=1", "initial-scale=1, maximum-scale=1, user-scalable=no")
        cambia("</style>", "</style>\n<link rel=\"stylesheet\" href=\"movil.css\">")
        d.resolve("inicio.html").writeText(h)
        // Gecko solo recarga la extensión si cambia su versión.
        val huella = d.walk().filter { it.isFile }.sortedBy { it.path }.fold(7) { a, f -> 31 * a + f.readBytes().contentHashCode() }
        d.resolve("manifest.json").writeText(extra.resolve("manifest.json").readText().replace("@VERSION@", "1.${Math.floorMod(huella, 60000)}.${Math.floorMod(huella / 60000, 60000)}"))
    }
}

android {
    namespace = "com.djsstudios.browser"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.djsstudios.browser"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.1"
    }
    flavorDimensions += "abi"
    productFlavors {
        create("celular") { dimension = "abi"; ndk { abiFilters += "arm64-v8a" } }
        create("emulador") { dimension = "abi"; ndk { abiFilters += "x86_64" } }
    }
    signingConfigs {
        if (firma.containsKey("archivo")) create("djs") {
            storeFile = file(firma.getProperty("archivo"))
            storePassword = firma.getProperty("clave")
            keyAlias = "djs"
            keyPassword = firma.getProperty("clave")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("djs") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
    sourceSets["main"].assets.directories.add(inicio.get().asFile.path)
    androidResources { noCompress += "ja" }
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    implementation("androidx.core:core:1.19.1") // la misma que trae GeckoView
    "celularImplementation"("org.mozilla.geckoview:geckoview-arm64-v8a:$gecko")
    "emuladorImplementation"("org.mozilla.geckoview:geckoview-x86_64:$gecko")
}

tasks.named("preBuild") { dependsOn(armarInicio) }
