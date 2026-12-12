package fr.acrpal.feature.saisie

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import fr.acrpal.core.model.BaguePosee
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.SuggestionBagues
import fr.acrpal.feature.saisie.databinding.ItemSuggestionEspeceBinding

/**
 * Suggestions du champ BAGUE pendant la frappe, pour un contrôle : bagues posées sur le
 * site du relevé (restreintes à l'espèce saisie, le cas échéant), cf. [SuggestionBagues].
 * En baguage (ACTION = B), aucune suggestion.
 */
internal class BaguesAdapter(
    /** Vrai si l'ACTION choisie est un contrôle. */
    private val actif: () -> Boolean,
    /** Bagues posées sur le site (chargées avec le contexte du formulaire). */
    private val posees: () -> List<BaguePosee>,
    /** Code ESPECE valide saisi, ou null. */
    private val espece: () -> String?,
) : BaseAdapter(), Filterable {

    private var resultats: List<BaguePosee> = emptyList()

    override fun getCount() = resultats.size
    override fun getItem(position: Int): BaguePosee = resultats[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val b = convertView?.let { ItemSuggestionEspeceBinding.bind(it) }
            ?: ItemSuggestionEspeceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val p = getItem(position)
        b.tvCode.text = p.bague
        // Ligne courte (la liste n'a que la largeur du champ) : code espèce + date de pose.
        b.tvNom.text = "${p.espece ?: "espèce ?"} • ${Horloge.isoVersAffichage(p.date)}"
        return b.root
    }

    override fun getFilter(): Filter = object : Filter() {
        // Les fonctions fournies sont lues ici, sur le fil d'arrière-plan du filtre :
        // elles ne renvoient que des valeurs déjà calculées (pas d'accès aux vues).
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val liste = if (actif()) {
                SuggestionBagues.suggerer(posees(), constraint?.toString().orEmpty(), espece())
            } else emptyList()
            return FilterResults().apply { values = liste; count = liste.size }
        }

        @Suppress("UNCHECKED_CAST")
        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            resultats = (results?.values as? List<BaguePosee>).orEmpty()
            if (resultats.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
        }

        /** Texte inscrit dans le champ quand une suggestion est choisie : le numéro seul. */
        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? BaguePosee)?.bague.orEmpty()
    }
}
