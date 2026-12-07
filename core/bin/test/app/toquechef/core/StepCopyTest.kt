package app.toquechef.core

import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram
import app.toquechef.core.recipes.ToolHint
import app.toquechef.core.recipes.accessoryOf
import app.toquechef.core.recipes.contextWithoutTool
import app.toquechef.core.recipes.isToolLabel
import app.toquechef.core.recipes.stepHeadline
import app.toquechef.core.recipes.stepSubtitle
import app.toquechef.core.recipes.weighText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lecture du texte des étapes (ex-CookScreen) : les cas limites qui ont déjà cassé
 * l'affichage — phrases complètes prises pour un outil, tête vide, Turbo sans panneau.
 */
class StepCopyTest {

    // ------------------------------------------------------------------ titre

    @Test fun headlineIsTheFirstWordInCapitals() {
        assertEquals("VERSEZ", stepHeadline(Step("Versez doucement dans le bol"), null, 0))
        val turbo = StepMachine(program = StepProgram.TURBO, pulses = 5)
        assertEquals("TURBO", stepHeadline(Step(""), turbo, 0))
    }

    @Test fun headlineFallsBackToStepNumber() {
        assertEquals("ÉTAPE 3", stepHeadline(Step(""), null, 2))
        // Un premier mot purement ponctué n'est pas un titre.
        assertEquals("ÉTAPE 1", stepHeadline(Step("… suite du texte"), null, 0))
    }

    // ------------------------------------------------------------------ sous-titre

    @Test fun subtitleTurnsDansLeIntoToolSeparator() {
        assertEquals("la farine · Bol", stepSubtitle(Step("Mélangez la farine dans le bol"), null))
        assertEquals("la pâte · Pétrin", stepSubtitle(Step("Pétrissez la pâte dans le pétrin"), null))
    }

    @Test fun subtitleKeepsEverythingWhenTheHeadIsEmpty() {
        // « dans le bol » en tête de phrase : pas de tête à séparer, le texte reste entier.
        assertEquals("dans le bol", stepSubtitle(Step("Versez dans le bol"), null))
    }

    @Test fun subtitleRefusesFullSentencesAsTools() {
        // Une phrase coupée par un point n'est pas un nom d'outil : elle reste dans le texte.
        val sub = stepSubtitle(Step("Lavez les légumes dans le panier. Séchez-les"), null)
        assertEquals("les légumes dans le panier. Séchez-les", sub)
        assertFalse(sub.contains(" · "))
    }

    @Test fun subtitleHandlesSingleWordAndNoPreposition() {
        assertEquals("Mélangez", stepSubtitle(Step("Mélangez"), null))
        assertEquals("le sucre", stepSubtitle(Step("Ajoutez le sucre"), null))
    }

    // ------------------------------------------------------------------ nom d'outil

    @Test fun toolLabelIsShortAndWithoutPeriod() {
        assertTrue(isToolLabel("bol"))
        assertTrue(isToolLabel("panier de cuisson"))
        assertTrue(isToolLabel("un deux trois quatre"))
        assertFalse(isToolLabel("un deux trois quatre cinq"))
        assertFalse(isToolLabel("bol. x"))
        assertFalse(isToolLabel(""))
    }

    // ------------------------------------------------------------------ outil de l'étape

    @Test fun accessoryOfFindsTheNamedTool() {
        val tool = accessoryOf(Step("Mélangez la farine dans le bol"), null)
        assertEquals(ToolHint("accessories/mixing_bowl_256.webp", "Bol", false), tool)
    }

    @Test fun kneadIsPresentedInTheBowl() {
        val tool = accessoryOf(Step("Pétrissez la pâte dans le pétrin"), null)
        assertEquals("accessories/knead_256.webp", tool?.asset)
        assertTrue(tool?.intoBowl == true)
    }

    @Test fun turboHasNoAccessoryPanel() {
        assertNull(accessoryOf(Step("Hachez", StepMachine(program = StepProgram.TURBO, pulses = 5)), null))
    }

    @Test fun unknownToolOrNoSeparatorMeansNoAccessory() {
        assertNull(accessoryOf(Step("Nettoyez dans le saladiseur"), null))
        assertNull(accessoryOf(Step("Mélangez la farine"), null))
    }

    // ------------------------------------------------------------------ contexte sans l'outil

    @Test fun contextWithoutToolDropsTheSeparatorAndTail() {
        val step = Step("Mélangez la farine dans le bol")
        val tool = accessoryOf(step, null)
        assertEquals("la farine", contextWithoutTool(step, null, tool))
        // Sans outil reconnu, le contexte garde tout.
        assertEquals("la farine · Bol", contextWithoutTool(step, null, null))
    }

    // ------------------------------------------------------------------ pesée

    @Test fun weighTextFormatsMeasuredAndTarget() {
        assertEquals("120 g / 330 g", weighText(120, 330, true))
        assertEquals("120 g", weighText(120, 0, true))
        assertEquals("— g / 330 g", weighText(0, 330, false))
        assertEquals("— g", weighText(0, 0, false))
    }
}