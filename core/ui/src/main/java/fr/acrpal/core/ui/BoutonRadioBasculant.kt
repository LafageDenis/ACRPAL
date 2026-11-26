package fr.acrpal.core.ui

import android.content.Context
import android.util.AttributeSet
import com.google.android.material.radiobutton.MaterialRadioButton

/**
 * Bouton radio qui peut être décoché par un second appui.
 *
 * Le cahier des charges demande des « radio boutons » pour PC et PI (coché = 1, sinon 0).
 * Un bouton radio standard ne peut pas être décoché seul : cette variante bascule à
 * chaque appui, tout en gardant l'apparence attendue.
 */
class BoutonRadioBasculant @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : MaterialRadioButton(context, attrs) {
    override fun toggle() {
        isChecked = !isChecked
    }
}
