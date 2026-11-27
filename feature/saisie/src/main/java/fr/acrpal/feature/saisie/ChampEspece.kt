package fr.acrpal.feature.saisie

import android.content.Context
import android.util.AttributeSet
import com.google.android.material.R as MaterialR
import com.google.android.material.textfield.MaterialAutoCompleteTextView

/**
 * Champ ESPECE : un champ à suggestions qui accepte de proposer une liste même quand il
 * est vide (les 10 espèces les plus capturées).
 *
 * Le composant standard exige au moins 1 caractère (« threshold ») et referme la liste
 * sinon ; on lève cette contrainte. Le filtrage reste fait par EspecesAdapter.
 */
class ChampEspece @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = MaterialR.attr.autoCompleteTextViewStyle,
) : MaterialAutoCompleteTextView(context, attrs, defStyleAttr) {

    override fun enoughToFilter(): Boolean = true
}
