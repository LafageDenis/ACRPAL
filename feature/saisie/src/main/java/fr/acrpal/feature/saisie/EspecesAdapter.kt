package fr.acrpal.feature.saisie

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import fr.acrpal.core.data.EspeceRepository
import fr.acrpal.core.model.Espece
import fr.acrpal.core.model.FiltreEspeces
import fr.acrpal.feature.saisie.databinding.ItemSuggestionEspeceBinding

/**
 * Suggestions d'espèces pendant la frappe du code.
 * Le filtrage s'exécute sur un fil d'arrière-plan (géré par [Filter]) : la saisie reste
 * fluide malgré les ~10 000 espèces du référentiel.
 */
internal class EspecesAdapter(
    private val repo: EspeceRepository,
    /** Espèces à proposer (France / Monde, sous-espèces). */
    private val filtre: FiltreEspeces,
    /** Nombre de captures par espèce : les plus capturées sont proposées en premier. */
    private val captures: () -> Map<String, Int>,
) : BaseAdapter(), Filterable {

    private var resultats: List<Espece> = emptyList()

    override fun getCount() = resultats.size
    override fun getItem(position: Int): Espece = resultats[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val b = convertView?.let { ItemSuggestionEspeceBinding.bind(it) }
            ?: ItemSuggestionEspeceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val e = getItem(position)
        // Les espèces déjà capturées affichent leur nombre de captures.
        val n = captures()[e.code] ?: 0
        b.tvCode.text = if (n > 0) "${e.code}   ★ $n" else e.code
        b.tvNom.text = if (e.nomVern.isEmpty()) e.lbNom else "${e.lbNom} — ${e.nomVern}"
        return b.root
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val liste = repo.suggerer(constraint?.toString().orEmpty(), captures(), filtre)
            return FilterResults().apply { values = liste; count = liste.size }
        }

        @Suppress("UNCHECKED_CAST")
        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            resultats = (results?.values as? List<Espece>).orEmpty()
            if (resultats.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
        }

        /** Texte inscrit dans le champ quand une suggestion est choisie : le code seul. */
        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? Espece)?.code.orEmpty()
    }
}
