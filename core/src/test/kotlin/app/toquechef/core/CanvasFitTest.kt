package app.toquechef.core

import app.toquechef.core.design.CanvasFit
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasFitTest {

    @Test fun targetScreenIsOneToOne() {
        assertEquals(1f, CanvasFit.scaleFor(1024, 600), 0.0001f)
        assertEquals(1f, CanvasFit.scaleFor(600, 1024), 0.0001f) // orientation indifférente
    }

    @Test fun statusBarStealsSixtyPixels() {
        // Si la barre d'état n'était pas masquée, la vue ne recevrait que 540 px de haut : tout
        // rétrécirait de 10 %, et les captures ne correspondraient plus au rendu.
        assertEquals(0.9f, CanvasFit.scaleFor(1024, 540), 0.0001f)
    }

    @Test fun largerScreensScaleEverythingUp() {
        assertEquals(1.8f, CanvasFit.scaleFor(2400, 1080), 0.0001f)
        // Ancien canevas de l'émulateur : 1,0, donc les unités y valaient déjà des pixels.
        assertEquals(1f, CanvasFit.scaleFor(1333, 600), 0.01f)
    }

    @Test fun emptySizeDoesNotDivideByZero() {
        assertEquals(1f, CanvasFit.scaleFor(0, 0), 0.0001f)
    }
}
