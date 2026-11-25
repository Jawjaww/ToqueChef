package app.toque.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import app.toque.ui.design.FocusRing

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
    private var lastPulseAt = 0L
    private var ringScale = 1f
    private val rect = Rect()
    private val bounds = RectF()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun show(view: View, edit: Boolean, scale: Float = 1f) {
        val now = SystemClock.uptimeMillis()
        if (target !== view) {
            pulseStart = now
            lastPulseAt = now
        }
        if (ringScale != scale) ringScale = scale
        target = view
        editing = edit
        invalidate()
    }

    fun setEditing(edit: Boolean) {
        if (editing == edit) return
        editing = edit
        invalidate()
    }

    fun hide() {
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
        rect.set(0, 0, view.width, view.height)
        try {
            root.offsetDescendantRectToMyCoords(view, rect)
        } catch (e: IllegalArgumentException) {
            return
        }
        if (rect.width() <= 0 || rect.height() <= 0) return
        val now = SystemClock.uptimeMillis()
        if (now - lastPulseAt >= REPEAT_MS) {
            pulseStart = now
            lastPulseAt = now
        }
        bounds.set(rect)
        if (ringScale != 1f) {
            val cx = bounds.centerX()
            val cy = bounds.centerY()
            val halfW = bounds.width() * ringScale / 2f
            val halfH = bounds.height() * ringScale / 2f
            bounds.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        }
        val radius = FocusRing.radiusOf(view, bounds)
        val pulse = ((now - pulseStart) / PULSE_MS.toFloat()).coerceIn(0f, 1f)
        FocusRing.draw(canvas, bounds, radius, editing, pulse)
        if (pulse < 1f) {
            postInvalidateDelayed(16)
        } else {
            // Une impulsion toutes les sept secondes : assez pour être vue, assez calme pour
            // ne pas distraire. Une seule invalidation différée, pas de boucle à 60 fps.
            postInvalidateDelayed((REPEAT_MS - (now - lastPulseAt)).coerceAtLeast(16))
        }
    }

    private companion object {
        const val PULSE_MS = 550L
        const val REPEAT_MS = 7_000L
    }
}
