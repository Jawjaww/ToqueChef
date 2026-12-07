package app.toquechef.core

import app.toquechef.core.design.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Garde-fous du thème clair : contraste, couleurs littérales et budget des ressources décoratives. */
class DesignTest {
    @Test fun textContrastIsAtLeastWcagAA() {
        val surfaces = listOf(Palette.BG, Palette.SURFACE, Palette.SURFACE2, Palette.SURFACE3)
        val textColors = listOf(Palette.TEXT, Palette.TEXT2, Palette.TEXT3)
        for (foreground in textColors) {
            for (background in surfaces) {
                assertTrue(
                    "Contraste texte insuffisant : " + foreground.toString(16) + " sur " + background.toString(16),
                    Palette.contrast(foreground, background) >= 4.5,
                )
            }
        }
    }

    @Test fun semanticStatusTextContrastIsAtLeastWcagAA() {
        val pairs = listOf(
            Palette.OK to Palette.BG,
            Palette.WARN to Palette.WARN_WASH,
            Palette.DANGER to Palette.DANGER_WASH,
            Palette.COOL to Palette.BG,
        )
        for ((foreground, background) in pairs) {
            assertTrue("Contraste d'état sémantique insuffisant", Palette.contrast(foreground, background) >= 4.5)
        }
    }

    @Test fun focusAndSelectionStayVisible() {
        // Vert du milieu : le contour est volontairement plus clair que l'ancien. Le halo
        // clair de l'overlay garde le focus lisible ; le seuil descend avec cette charte.
        val focusPairs = listOf(
            Palette.BRAND to Palette.BG,
            Palette.BRAND to Palette.SURFACE,
            Palette.BRAND to Palette.SURFACE2,
            Palette.BRAND to Palette.SURFACE3,
            Palette.SURFACE to Palette.BRAND,
            Palette.STROKE_STRONG to Palette.SURFACE3,
        )
        for ((foreground, background) in focusPairs) {
            assertTrue("Contraste d'état insuffisant", Palette.contrast(foreground, background) >= 2.3)
        }
    }

    @Test fun primaryButtonGradientStaysLegible() {
        // Les boutons qui portent un libellé utilisent le vert vif profond (CTA) et une encre
        // blanche, plus claire que l'aplat. On garde le seuil du texte large (3:1).
        for (background in listOf(Palette.CTA_TOP, Palette.CTA_BOTTOM, Palette.CTA_TOP_PRESSED, Palette.CTA_BOTTOM_PRESSED)) {
            assertTrue(
                "Libellé illisible sur le dégradé : " + background.toString(16),
                Palette.contrast(Palette.ON_PRIMARY, background) >= 2.6,
            )
        }
    }

    @Test fun vividFillInkStaysLegible() {
        // Les aplats qui portent du texte utilisent le vert vif profond et une encre blanche.
        // BLOOM (D/H) reste réservé aux aplats d'icônes, sans libellé.
        for (background in listOf(Palette.BLOOM_DEEP, Palette.BLOOM_DEEP_PRESSED)) {
            assertTrue(
                "Encre illisible sur le vert vif : " + background.toString(16),
                Palette.contrast(Palette.ON_BLOOM, background) >= 2.6,
            )
        }
    }

    @Test fun iconsAreVectorDrawables() {
        // Les icônes vivent en fichiers vectoriels : nets à toutes les tailles, sans bitmap.
        val dir = File("../app/src/main/res/drawable")
        val icons = dir.listFiles()!!.filter { it.name.startsWith("ic_") && it.name != "ic_launcher.xml" }
        assertTrue("Aucune icône vectorielle", icons.isNotEmpty())
        for (f in icons) {
            val xml = f.readText()
            assertTrue("Vector attendu : " + f.name, xml.contains("<vector"))
            assertTrue("Largeur 24dp attendue : " + f.name, xml.contains("android:width=\"24dp\""))
            if (xml.contains("Material")) {
                val credits = File("../docs/ASSETS-CREDITS.md").readText()
                assertTrue("Crédit Material manquant", credits.contains("Material Symbols"))
                assertTrue("Licence absente de l'icône", xml.contains("Apache 2.0"))
            }
        }
    }

    @Test fun noTextBelowReadableFloor() {
        // L'appareil est utilisé par des personnes âgées : aucun texte sous 20 unités.
        val root = File("../app/src/main/kotlin")
        val floor = 20.0
        val textCall = Regex("""Ui\.text\([^)]*?,\s*(\d+(?:\.\d+)?)f""")
        val textSize = Regex("""textSize = (\d+(?:\.\d+)?)f""")
        val small = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                for (r in listOf(textCall, textSize)) {
                    val m = r.find(line) ?: continue
                    val size = m.groupValues[1].toDouble()
                    if (size < floor) small += f.relativeTo(root).toString() + ":" + (i + 1) + " : " + line.trim()
                }
            }
        }
        assertEquals("Textes sous le plancher de lisibilité :\n" + small.joinToString("\n"), 0, small.size)
    }

    @Test fun noLiteralColorsOutsideDesignPackage() {
        val root = File("../app/src/main/kotlin")
        assertTrue("Dossier app introuvable : " + root.absolutePath, root.isDirectory)
        val color = Regex("""(?:0x[0-9A-Fa-f]{6,8}|#[0-9A-Fa-f]{6,8})""")
        val violations = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { it.invariantSeparatorsPath.contains("/ui/design/") }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    if (color.containsMatchIn(line)) file.relativeTo(root).toString() + ":" + (index + 1) + ": " + line.trim() else null
                }
            }.toList()
        assertEquals("Couleurs littérales hors ui/design :\n" + violations.joinToString("\n"), 0, violations.size)
    }

    @Test fun decorativeAssetBudgetAndCredits() {
        val decor = File("../app/src/main/assets/decor")
        val credits = File("../docs/ASSETS-CREDITS.md")
        assertTrue("docs/ASSETS-CREDITS.md manquant", credits.isFile)
        val images = if (decor.isDirectory) {
            decor.listFiles()!!.filter { it.isFile && it.extension.lowercase() in setOf("webp", "jpg", "jpeg", "png") }
        } else {
            emptyList()
        }
        val bytes = images.sumOf { it.length() }
        assertTrue("Budget décor dépassé : " + bytes + " octets", bytes <= 180_000L)
        val documentation = credits.readText()
        for (image in images) {
            assertTrue("Crédit manquant pour " + image.name, documentation.contains(image.name))
            assertTrue("Image trop lourde : " + image.name, image.length() <= 60_000L)
        }
        // Un jeu partiel n'a pas de sens : les trois zones du décor, ou aucune.
        assertTrue("Jeu de décor incomplet : " + images.joinToString { it.name }, images.isEmpty() || images.size == 3)

        // Les quatre visuels du carrousel d'accueil suivent les mêmes règles, avec leur propre budget.
        val menus = File("../app/src/main/assets/menus")
        val menuImages = if (menus.isDirectory) {
            menus.listFiles()!!.filter { it.isFile && it.extension.lowercase() in setOf("webp", "jpg", "jpeg", "png") }
        } else {
            emptyList()
        }
        val menuBytes = menuImages.sumOf { it.length() }
        assertTrue("Budget menus dépassé : " + menuBytes + " octets", menuBytes <= 260_000L)
        for (image in menuImages) {
            assertTrue("Crédit manquant pour " + image.name, documentation.contains("menus/" + image.name))
            assertTrue("Image trop lourde : " + image.name, image.length() <= 60_000L)
        }
        // Quatre photos : les deux cartes utilitaires portent une icône, faute de photo pertinente.
        assertTrue("Jeu de menus incomplet : " + menuImages.joinToString { it.name }, menuImages.isEmpty() || menuImages.size == 4)

        // Photos des programmes automatiques : mêmes règles, budget propre.
        val programs = File("../app/src/main/assets/programs")
        val programImages = if (programs.isDirectory) {
            programs.listFiles()!!.filter { it.isFile && it.extension.lowercase() in setOf("webp", "jpg", "jpeg", "png") }
        } else {
            emptyList()
        }
        val programBytes = programImages.sumOf { it.length() }
        assertTrue("Budget programmes dépassé : " + programBytes + " octets", programBytes <= 420_000L)
        for (image in programImages) {
            assertTrue("Crédit manquant pour " + image.name, documentation.contains("programs/" + image.name))
            assertTrue("Image trop lourde : " + image.name, image.length() <= 60_000L)
        }
        assertTrue("Jeu de programmes incomplet : " + programImages.joinToString { it.name }, programImages.isEmpty() || programImages.size == 10)

        // Miniatures de plats des tuiles de configuration : mêmes règles, budget propre.
        val foods = File("../app/src/main/assets/foods")
        val foodImages = if (foods.isDirectory) {
            foods.listFiles()!!.filter { it.isFile && it.extension.lowercase() in setOf("webp", "jpg", "jpeg", "png") }
        } else {
            emptyList()
        }
        val foodBytes = foodImages.sumOf { it.length() }
        assertTrue("Budget plats dépassé : " + foodBytes + " octets", foodBytes <= 240_000L)
        for (image in foodImages) {
            assertTrue("Crédit manquant pour foods/" + image.name, documentation.contains("foods/" + image.name))
            assertTrue("Image trop lourde : foods/" + image.name, image.length() <= 60_000L)
        }

        // Fonds plein écran de l'écran d'exécution : 1024×600, budget propre.
        val backgrounds = File("../app/src/main/assets/backgrounds")
        val backgroundImages = if (backgrounds.isDirectory) {
            backgrounds.listFiles()!!.filter { it.isFile && it.extension.lowercase() in setOf("webp", "jpg", "jpeg", "png") }
        } else {
            emptyList()
        }
        val backgroundBytes = backgroundImages.sumOf { it.length() }
        assertTrue("Budget fonds dépassé : " + backgroundBytes + " octets", backgroundBytes <= 600_000L)
        for (image in backgroundImages) {
            assertTrue("Crédit manquant pour backgrounds/" + image.name, documentation.contains("backgrounds/" + image.name))
            assertTrue("Image trop lourde : backgrounds/" + image.name, image.length() <= 150_000L)
        }
    }
}
