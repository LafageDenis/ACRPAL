package fr.acrpal.feature.saisie

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import fr.acrpal.feature.saisie.databinding.ItemSuggestionEspeceBinding

/** Une suggestion du champ BAGUE. */
internal data class LigneBague(
    /** Numéro inscrit dans le champ si la suggestion est choisie. */
    val numero: String,
    /** Seconde ligne (espèce, date, série…). */
    val detail: String,
    /** Espèce à reporter dans ESPECE si elle est vide (contrôle), sinon null. */
    val espece: String? = null,
)

/**
 * Suggestions du champ BAGUE pendant la frappe. Le contenu dépend de l'ACTION et est
 * calculé par [suggerer] (cf. SaisieOiseauFragment) :
 *  - contrôle : bagues posées sur le site (cf. SuggestionBagues) ;
 *  - baguage : numéros suivants des autres séries posées dans le relevé
 *    (cf. NumerotationBague.suitesDesSeries).
 *
 * [suggerer] est appelé sur le fil d'arrière-plan du filtre : il ne doit lire que des
 * valeurs déjà calculées, jamais les vues.
 */
internal class BaguesAdapter(
    private val suggerer: (saisie: String) -> List<LigneBague>,
) : BaseAdapter(), Filterable {

    private var resultats: List<LigneBague> = emptyList()

    override fun getCount() = resultats.size
    override fun getItem(position: Int): LigneBague = resultats[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val b = convertView?.let { ItemSuggestionEspeceBinding.bind(it) }
            ?: ItemSuggestionEspeceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val l = getItem(position)
        b.tvCode.text = l.numero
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
            resultats = (results?.values as? List<LigneBague>).orEmpty()
            if (resultats.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
        }

        /** Texte inscrit dans le champ quand une suggestion est choisie : le numéro seul. */
        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? LigneBague)?.numero.orEmpty()
    }
}
