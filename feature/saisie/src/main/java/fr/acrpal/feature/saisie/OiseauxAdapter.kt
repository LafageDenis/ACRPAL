package fr.acrpal.feature.saisie

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import fr.acrpal.core.model.Oiseau
import fr.acrpal.feature.saisie.databinding.ItemOiseauBinding

/**
 * Lignes de la table 1. ListAdapter + DiffUtil : seules les lignes modifiées sont
 * redessinées (fluide même avec plusieurs centaines d'oiseaux).
 */
internal class OiseauxAdapter(
    private val surClic: (Oiseau) -> Unit,
    private val surAppuiLong: (Oiseau) -> Unit,
) : ListAdapter<Oiseau, OiseauxAdapter.Ligne>(DIFF) {

    class Ligne(val b: ItemOiseauBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Ligne(ItemOiseauBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Ligne, position: Int) {
        val o = getItem(position)
        holder.b.tvAction.text = o.action
        holder.b.tvBague.text = o.bague?.toString() ?: "—"
        holder.b.tvEspece.text = o.espece ?: "—"
        holder.b.root.setOnClickListener { surClic(o) }
        holder.b.root.setOnLongClickListener { surAppuiLong(o); true }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<Oiseau>() {
            override fun areItemsTheSame(a: Oiseau, b: Oiseau) = a.id == b.id
            override fun areContentsTheSame(a: Oiseau, b: Oiseau) = a == b
        }
    }
}
