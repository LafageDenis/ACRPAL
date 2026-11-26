package fr.acrpal.feature.releves

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.StatutReleve
import fr.acrpal.feature.releves.databinding.ItemReleveBinding

/** Lignes de la table 2. */
internal class RelevesAdapter(
    private val surConsulter: (Releve) -> Unit,
    private val surExporter: (Releve) -> Unit,
    private val surAppuiLong: (Releve) -> Unit,
) : ListAdapter<LigneReleve, RelevesAdapter.Ligne>(DIFF) {

    class Ligne(val b: ItemReleveBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Ligne(ItemReleveBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Ligne, position: Int) {
        val (r, nb) = getItem(position)
        holder.b.tvDate.text = Horloge.isoVersAffichage(r.date)
        holder.b.tvSite.text = r.siteNom
        val statut = if (r.statut == StatutReleve.EN_COURS) " • en cours" else ""
        holder.b.tvDetails.text = "$nb oiseau${if (nb > 1) "x" else ""}$statut"
        holder.b.btnConsulter.setOnClickListener { surConsulter(r) }
        holder.b.btnExporter.setOnClickListener { surExporter(r) }
        holder.b.root.setOnLongClickListener { surAppuiLong(r); true }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<LigneReleve>() {
            override fun areItemsTheSame(a: LigneReleve, b: LigneReleve) = a.releve.id == b.releve.id
            override fun areContentsTheSame(a: LigneReleve, b: LigneReleve) = a == b
        }
    }
}
