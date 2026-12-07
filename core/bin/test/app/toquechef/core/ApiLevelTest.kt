package app.toquechef.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Android 6 (API 23) n'a pas les méthodes « default » Java 8 de la bibliothèque : les appeler
 * compile, mais lève `NoSuchMethodError` à l'exécution. C'est exactement ce qui a fermé l'appli à
 * la synchro Lidl en 0.6.38 (`LinkedHashMap.putIfAbsent`). Ce test refuse ces appels dans l'appli.
 */
class ApiLevelTest {
    @Test fun noJava8LibraryCallsOnApi23() {
        val root = File("../app/src/main/kotlin")
        assertTrue("Dossier app introuvable : ${root.absolutePath}", root.isDirectory)
        val forbidden = listOf(
            ".putIfAbsent(",
            ".computeIfAbsent(",
            ".computeIfPresent(",
            ".removeIf(",
            ".stream()",
            "java.util.function",
            "java.time.",
            "java.util.Optional",
        )
        val found = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                for (call in forbidden) {
                    if (line.contains(call)) {
                        found += file.relativeTo(root).toString() + ":" + (index + 1) + " : " + line.trim()
                    }
                }
            }
        }
        assertTrue(
            "Appels Java 8 indisponibles sur Android 6 (API 23) :\n" + found.joinToString("\n"),
            found.isEmpty(),
        )
    }
}
