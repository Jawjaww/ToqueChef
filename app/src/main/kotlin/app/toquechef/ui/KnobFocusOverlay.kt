package app.toquechef.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import app.toquechef.ui.design.FocusRing

/**
 * Couche unique de focus, au-dessus du contenu, du chrome et des overlays.
 *
 * Elle ne participe ni au focus Android ni au tactile. [KnobNav] lui fournit la vue cible ;
 * l'overlay se contente de dessiner dans les coordonnées de la racine 1024×600.
 */
class KnobFocusOverlay(c: Context, private val root: ViewGroup) : View(c) {
    private var target: View? = null
    private var editing = false
    private var pulseStart = 0L
    private var ringScale = 1f
    /** L'animation d'inactivité est armée : elle peut partir après [IDLE_MS] sans mouvement. */
    private var idleArmed = false
    private var idleScheduled = false
    private val rect = Rect()
    private val bounds = RectF()

    private val idlePulse = Runnable {
        idleScheduled = false
        if (!idleArmed || target == null) return@Runnable
        idleArmed = false
        pulseStart = SystemClock.uptimeMillis()
        invalidate()
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * Le contour s'affiche immédiatement, mais **sans animation** : aucun halo au changement de
     * cible. Une seule impulsion part après [IDLE_MS] sans mouvement de molette ni appui.
     */
    fun show(view: View, edit: Boolean, scale: Float = 1f) {
        if (target !== view) {
            target = view
            pulseStart = 0L
            idleArmed = true
            cancelIdle()
            scheduleIdle()
        }
        if (ringScale != scale) ringScale = scale
        editing = edit
        invalidate()
    }

    /** Un cran ou un appui de molette : reporte l'impulsion d'inactivité de [IDLE_MS]. */
    fun onKnobActivity() {
        idleArmed = true
        pulseStart = 0L
        cancelIdle()
        scheduleIdle()
        invalidate()
    }

    fun setEditing(edit: Boolean) {
        if (editing == edit) return
        editing = edit
        invalidate()
    }

    fun hide() {
        cancelIdle()
        idleArmed = false
        pulseStart = 0L
        if (target == null && !editing) return
        target = null
        editing = false
        invalidate()
    }

    fun refresh() {
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val view = target ?: return
        if (!view.isShown || view.width <= 0 || view.height <= 0) return
        // Coordonnées écran, pas coordonnées de layout : le médaillon de pesée est
        // déplacé par translationY, et offsetDescendantRectToMyCoords ignore cette
        // translation. Le contour se retrouvait alors sous le bouton Tare.
        val viewLoc = IntArray(2)
        val selfLoc = IntArray(2)
        view.getLocationOnScreen(viewLoc)
        getLocationOnScreen(selfLoc)
        val left = viewLoc[0] - selfLoc[0]
        val top = viewLoc[1] - selfLoc[1]
        rect.set(left, top, left + view.width, top + view.height)
        if (rect.width() <= 0 || rect.height() <= 0) return
        val now = SystemClock.uptimeMillis()
        bounds.set(rect)
        if (ringScale != 1f) {
            val cx = bounds.centerX()
            val cy = bounds.centerY()
            val halfW = bounds.width() * ringScale / 2f
            val halfH = bounds.height() * ringScale / 2f
            bounds.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        }
        val radius = FocusRing.radiusOf(view, bounds)
        val pulse = if (pulseStart == 0L) {
            1f
        } else {
            ((now - pulseStart) / PULSE_MS.toFloat()).coerceIn(0f, 1f)
        }
        FocusRing.draw(canvas, bounds, radius, editing, pulse, Knobs.isPill(view))
        if (pulse < 1f) {
            postInvalidateDelayed(16)
        } else if (pulseStart != 0L) {
            // Une seule impulsion, puis le contour reste statique : aucun rappel automatique.
            pulseStart = 0L
        }
    }

    private fun scheduleIdle() {
        if (!idleArmed || idleScheduled || target == null) return
        idleScheduled = true
        postDelayed(idlePulse, IDLE_MS)
    }

    private fun cancelIdle() {
        if (!idleScheduled) return
        removeCallbacks(idlePulse)
        idleScheduled = false
    }

    override fun onDetachedFromWindow() {
        cancelIdle()
        idleArmed = false
        pulseStart = 0L
        super.onDetachedFromWindow()
    }

    private companion object {
        /** Immobilité nécessaire avant la seule impulsion. */
        const val IDLE_MS = 5_000L
        const val PULSE_MS = 550L
    }
}
