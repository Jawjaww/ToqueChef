package app.toquechef.ui.screens

import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import app.toquechef.core.i18n.tr
import app.toquechef.ui.Icon
import app.toquechef.ui.Knobs
import app.toquechef.ui.MainActivity
import app.toquechef.ui.Ui

/**
 * Briques communes aux pages de réglages.
 *
 * Extraites telles quelles de l'ancienne page unique : même dessin, mêmes tailles, même
 * comportement. Elles servent aux six pages et évitent d'en dupliquer le code.
 */
object SettingsWidgets {

    /** Carte de section : icône, titre, puis le contenu. */
    fun section(c: Context, parent: LinearLayout, title: String, icon: Icon.Kind): LinearLayout {
        val card = Ui.card(c, 24f)
        val head = Ui.horizontal(c)
        head.addView(Icon(c, icon, Ui.ACCENT), LinearLayout.LayoutParams(Ui.u(24), Ui.u(24)).apply { rightMargin = Ui.u(10) })
        head.addView(Ui.text(c, title, 21f, Ui.TEXT, Ui.MEDIUM))
        card.addView(head, Ui.lp(b = 10))
        parent.addView(card, Ui.lp(b = 16))
        return card
    }

    fun field(c: Context, value: String, hint: String) = EditText(c).apply {
        setText(value)
        this.hint = hint
        setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.uf(19f))
        setTextColor(Ui.TEXT)
        setHintTextColor(Ui.TEXT3)
        setSingleLine()
        background = Ui.round(Ui.SURFACE2, 16f, Ui.STROKE, 1f)
        setPadding(Ui.u(14), 0, Ui.u(14), 0)
    }

    fun numberField(c: Context, value: String, hint: String) = field(c, value, hint).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
    }

    /** Interrupteur Oui/Non, dans la famille des pastilles. */
    fun toggle(c: Context, label: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = Ui.horizontal(c)
        row.addView(Ui.text(c, label, 20f, Ui.TEXT), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        var state = initial
        val sw = Ui.text(c, "", 20f, Ui.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
        fun paint() {
            sw.text = if (state) tr("Oui") else tr("Non")
            sw.setTextColor(if (state) Ui.ON_BLOOM else Ui.TEXT2)
            sw.isSelected = state
            Ui.focusable(sw, 24f, normal = if (state) Ui.BLOOM_DEEP else Ui.SURFACE3, pressed = Ui.SURFACE2, selected = Ui.BLOOM_DEEP)
        }
        paint()
        sw.setOnFocusChangeListener { _, _ -> paint() }
        sw.setOnClickListener { state = !state; paint(); onChange(state) }
        row.addView(sw, LinearLayout.LayoutParams(Ui.u(84), Ui.u(46)))
        return row
    }

    /** Ligne qui mène à un autre écran. */
    fun link(c: Context, label: String, onClick: () -> Unit): LinearLayout {
        val row = Ui.horizontal(c)
        row.setPadding(0, Ui.u(14), 0, Ui.u(14))
        row.addView(Ui.text(c, label, 20f, Ui.TEXT), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Icon(c, Icon.Kind.CHEVRON, Ui.TEXT3), LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)))
        Ui.focusable(row, 8f, normal = android.graphics.Color.TRANSPARENT, pressed = Ui.SURFACE3)
        Knobs.rounded(row, 14f)
        row.isClickable = true
        row.setOnClickListener { onClick() }
        return row
    }

    /**
     * Menu déroulant : la valeur choisie, puis une liste dans l'overlay commun.
     *
     * Un PopupWindow a sa propre fenêtre : il ne reçoit pas les touches routées par MainActivity
     * et ne peut pas participer au focus trap. On utilise donc le même overlay que les dialogues.
     */
    fun dropdown(a: MainActivity, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit): View {
        val c = a
        val box = Ui.horizontal(c)
        box.setPadding(Ui.u(16), 0, Ui.u(14), 0)
        Ui.focusable(box, 16f, normal = Ui.SURFACE2, pressed = Ui.SURFACE3)
        val label = options.firstOrNull { it.first == selected }?.second ?: options.first().second
        box.addView(Ui.text(c, label, 20f, Ui.TEXT), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        box.addView(Icon(c, Icon.Kind.CHEVRON, Ui.TEXT2).apply { rotation = 90f }, LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)))
        box.isClickable = true
        box.setOnClickListener {
            val card = Ui.card(c, 22f, Ui.SURFACE)
            card.setPadding(Ui.u(12), Ui.u(14), Ui.u(12), Ui.u(14))
            val list = Ui.vertical(c)
            for ((code, name) in options) {
                val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
                row.setPadding(Ui.u(18), Ui.u(14), Ui.u(14), Ui.u(14))
                row.addView(Ui.text(c, name, 20f, if (code == selected) Ui.ACCENT else Ui.TEXT, Ui.MEDIUM), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
                if (code == selected) row.addView(Icon(c, Icon.Kind.CHECK, Ui.ACCENT), LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)))
                row.background = Ui.pressable(Ui.round(0, 0f), 0f)
                row.isClickable = true
                row.setOnClickListener {
                    a.closeOverlay()
                    if (code != selected) onPick(code)
                }
                list.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP))
            }
            if (options.size > 7) {
                card.addView(Ui.scrollBar(c, list), Ui.lp(Ui.MATCH, 0, 1f))
                a.showOverlay(card, width = 600, height = 500)
            } else {
                card.addView(list, Ui.lp(Ui.MATCH, Ui.WRAP))
                a.showOverlay(card, width = 600)
            }
        }
        return box
    }
}
