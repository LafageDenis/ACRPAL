package fr.acrpal.feature.parametres

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Filter
import android.widget.TextView
import fr.acrpal.core.geonature.JeuDeDonnees
import java.text.Normalizer

/**
 * Suggestions de jeux de données GeoNature filtrées par le texte saisi : chaque mot tapé
 * doit figurer dans le nom ou le numéro du jeu, sans tenir compte de la casse ni des
 * accents (« stoc bag » trouve « Baguage STOC »). Champ vide : tous les jeux.
 */
internal class JeuxDonneesAdapter(
    context: Context,
    private val tous: List<JeuDeDonnees>,
) : ArrayAdapter<JeuDeDonnees>(context, fr.acrpal.core.ui.R.layout.acrpal_item_liste) {

    private var visibles: List<JeuDeDonnees> = tous

    override fun getCount() = visibles.size
    override fun getItem(position: Int) = visibles[position]

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val vue = (convertView ?: LayoutInflater.from(context)
            .inflate(fr.acrpal.core.ui.R.layout.acrpal_item_liste, parent, false)) as TextView
        vue.text = libelle(visibles[position])
        return vue
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val mots = normaliser(constraint?.toString().orEmpty()).split(' ').filter { it.isNotEmpty() }
            val r = if (mots.isEmpty()) tous else tous.filter { j ->
                val t = normaliser(libelle(j))
                mots.all { it in t }
            }
            return FilterResults().apply { values = r; count = r.size }
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            @Suppress("UNCHECKED_CAST")
            visibles = (results?.values as? List<JeuDeDonnees>) ?: tous
            notifyDataSetChanged()
        }

        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? JeuDeDonnees)?.let(::libelle).orEmpty()
    }

    companion object {
        /** Texte affiché pour un jeu : « Nom (n° 12) ». */
        fun libelle(j: JeuDeDonnees) = "${j.nom} (n° ${j.id})"

        private fun normaliser(s: String) =
            Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    }
}
