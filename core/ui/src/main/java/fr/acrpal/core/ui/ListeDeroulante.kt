package fr.acrpal.core.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Filter
import android.widget.TextView
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import fr.acrpal.core.model.CodeLibelle

/**
 * Adaptateur de menu déroulant qui :
 *  - affiche toujours TOUTE la liste (l'adaptateur standard filtre sur le texte du champ,
 *    ce qui ne laisse voir que l'élément déjà choisi) ;
 *  - affiche « — » pour l'entrée vide (permet d'effacer un champ facultatif) ;
 *  - peut griser des éléments non sélectionnables.
 */
class AdaptateurListe<T>(
    context: Context,
    private val elements: List<T>,
    private val texte: (T) -> String = { it.toString() },
    private val actif: (T) -> Boolean = { true },
) : ArrayAdapter<T>(context, R.layout.acrpal_item_liste, elements) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val vue = (convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.acrpal_item_liste, parent, false)) as TextView
        val element = elements[position]
        vue.text = texte(element).ifEmpty { "—" }
        vue.isEnabled = actif(element)
        vue.alpha = if (actif(element)) 1f else 0.4f
        return vue
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) =
        getView(position, convertView, parent)

    override fun isEnabled(position: Int): Boolean = actif(elements[position])

    override fun areAllItemsEnabled(): Boolean = elements.all(actif)

    /** Filtre neutre : renvoie toujours tous les éléments. */
    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?) =
            FilterResults().apply { values = elements; count = elements.size }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) =
            notifyDataSetChanged()

        override fun convertResultToString(resultValue: Any?): CharSequence =
            @Suppress("UNCHECKED_CAST") texte(resultValue as T)
    }
}

/**
 * Transforme un [MaterialAutoCompleteTextView] (placé dans un TextInputLayout de style
 * ExposedDropdownMenu) en menu déroulant de codes.
 *
 * @param codes      liste de codes à proposer.
 * @param facultatif ajoute une entrée vide en tête de liste (champ effaçable).
 * @param infobulle  affiche le libellé du code choisi pendant 1 seconde.
 * @param surChoix   appelé avec le code choisi ("" si l'entrée vide est choisie).
 */
fun MaterialAutoCompleteTextView.configurerCodes(
    codes: List<CodeLibelle>,
    facultatif: Boolean = true,
    infobulle: Boolean = true,
    surChoix: (String) -> Unit = {},
) {
    val elements = if (facultatif) listOf(CodeLibelle("")) + codes else codes
    setAdapter(AdaptateurListe(context, elements, texte = { it.code }))
    setOnItemClickListener { _, _, position, _ ->
        val choix = elements[position]
        if (infobulle && choix.libelle.isNotEmpty()) Infobulle.afficher(this, choix.libelle)
        surChoix(choix.code)
    }
}

/** Code actuellement sélectionné (null si vide). */
val MaterialAutoCompleteTextView.codeChoisi: String?
    get() = text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

/** Sélectionne un code sans déclencher le filtrage ni ouvrir la liste. */
fun MaterialAutoCompleteTextView.choisir(code: String?) {
    setText(code.orEmpty(), false)
}
