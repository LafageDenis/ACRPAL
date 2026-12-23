package fr.acrpal.feature.saisie

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import fr.acrpal.feature.saisie.databinding.ItemSuggestionEspeceBinding

/** Une suggestion d'un champ à saisie libre (BAGUE, CENTRE). */
internal data class LigneSuggestion(
    /** Valeur inscrite dans le champ si la suggestion est choisie. */
    val valeur: String,
    /** Seconde ligne (ex. dernière bague de la série et espèce ; pays et ville du centre). */
    val detail: String,
)

/**
 * Suggestions pendant la frappe, calculées par [suggerer] (cf. SaisieOiseauFragment) :
 *  - BAGUE : en baguage, numéros suivants des autres séries posées dans le relevé
 *    (cf. NumerotationBague.suitesDesSeries) ; rien en contrôle ;
 *  - CENTRE : centres de baguage EURING (cf. Referentiels.CENTRES).
 *
 * [suggerer] est appelé sur le fil d'arrière-plan du filtre : il ne doit lire que des
 * valeurs déjà calculées, jamais les vues.
 */
internal class SuggestionsAdapter(
    private val suggerer: (saisie: String) -> List<LigneSuggestion>,
) : BaseAdapter(), Filterable {

    private var resultats: List<LigneSuggestion> = emptyList()

    override fun getCount() = resultats.size
    override fun getItem(position: Int): LigneSuggestion = resultats[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val b = convertView?.let { ItemSuggestionEspeceBinding.bind(it) }
            ?: ItemSuggestionEspeceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val l = getItem(position)
        b.tvCode.text = l.valeur
        b.tvNom.text = l.detail
        return b.root
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val liste = suggerer(constraint?.toString().orEmpty())
            return FilterResults().apply { values = liste; count = liste.size }
        }

        @Suppress("UNCHECKED_CAST")
        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            resultats = (results?.values as? List<LigneSuggestion>).orEmpty()
            if (resultats.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
        }

        /** Texte inscrit dans le champ quand une suggestion est choisie : la valeur seule. */
        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? LigneSuggestion)?.valeur.orEmpty()
    }
}
