package fr.acrpal.feature.releves

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.acrpal.core.export.ConstructeurTableau
import fr.acrpal.core.export.FormatExport
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Releve
import fr.acrpal.core.ui.Dialogues
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.navigateur
import fr.acrpal.feature.releves.databinding.FragmentMesRelevesBinding
import kotlinx.coroutines.launch

/**
 * « Mes relevés » (table 2) : DATE, SITE, CONSULTER, EXPORTER.
 *
 * Export en deux étapes :
 *  1. choix du format (CSV ou EXCEL) ;
 *  2. choix de la destination : partage (e-mail, messagerie…) ou enregistrement sur le
 *     téléphone via le sélecteur de fichiers d'Android (aucune permission de stockage
 *     nécessaire).
 */
class MesRelevesFragment : Fragment() {

    private var _b: FragmentMesRelevesBinding? = null
    private val b get() = _b!!
    private val vm: MesRelevesViewModel by viewModels()

    /** Export en attente du choix d'emplacement par l'utilisateur. */
    private var exportEnAttente: Pair<Releve, FormatExport>? = null

    // Un lanceur par type MIME (le type est fixé à la création du contrat).
    private val enregistrerCsv = registerForActivityResult(
        ActivityResultContracts.CreateDocument(FormatExport.CSV.typeMime)
    ) { uri -> uri?.let { ecrire(it) } }

    private val enregistrerExcel = registerForActivityResult(
        ActivityResultContracts.CreateDocument(FormatExport.EXCEL.typeMime)
    ) { uri -> uri?.let { ecrire(it) } }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentMesRelevesBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        definirTitre("Mes relevés")
        val adapter = RelevesAdapter(
            surConsulter = { navigateur.versListeOiseaux(it.id) },
            surExporter = ::choisirFormat,
            surAppuiLong = { r ->
                Dialogues.confirmer(
                    requireContext(), "Supprimer ce relevé ?",
                    "${Horloge.isoVersAffichage(r.date)} — ${r.siteNom}\n" +
                        "Tous les oiseaux saisis seront définitivement supprimés.",
                    "Supprimer"
                ) { vm.supprimer(r) }
            },
        )
        b.rvReleves.layoutManager = LinearLayoutManager(requireContext())
        b.rvReleves.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.lignes.collect { lignes ->
                    if (lignes == null) return@collect
                    adapter.submitList(lignes)
                    b.tvVide.visibility = if (lignes.isEmpty()) View.VISIBLE else View.GONE
                    b.rvReleves.visibility = if (lignes.isEmpty()) View.GONE else View.VISIBLE
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.charger()
    }

    /** Étape 1 : popup de choix du format. */
    private fun choisirFormat(releve: Releve) {
        val formats = FormatExport.entries
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Format d'export")
            .setItems(formats.map { it.libelle }.toTypedArray()) { _, i ->
                choisirDestination(releve, formats[i])
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    /** Étape 2 : partager (e-mail…) ou enregistrer sur le téléphone. */
    private fun choisirDestination(releve: Releve, format: FormatExport) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Fichier ${format.libelle}")
            .setItems(arrayOf("Partager (e-mail, messagerie…)", "Enregistrer sur le téléphone")) { _, i ->
                if (i == 0) partager(releve, format) else enregistrer(releve, format)
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun partager(releve: Releve, format: FormatExport) {
        vm.exporterVersCache(releve, format) { resultat ->
            resultat.onSuccess { fichier ->
                val ctx = context ?: return@onSuccess
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.exports", fichier)
                val intention = Intent(Intent.ACTION_SEND).apply {
                    type = format.typeMime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(
                        Intent.EXTRA_SUBJECT,
                        "Baguage ${Horloge.isoVersAffichage(releve.date)} — ${releve.siteNom}"
                    )
                    putExtra(Intent.EXTRA_TEXT, "Données de baguage (${releve.protocole.libelle}) en pièce jointe.")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intention, "Partager le fichier"))
            }.onFailure { erreur(it) }
        }
    }

    private fun enregistrer(releve: Releve, format: FormatExport) {
        exportEnAttente = releve to format
        val nom = ConstructeurTableau.nomFichier(releve, format)
        when (format) {
            FormatExport.CSV -> enregistrerCsv.launch(nom)
            FormatExport.EXCEL -> enregistrerExcel.launch(nom)
        }
    }

    private fun ecrire(uri: android.net.Uri) {
        val (releve, format) = exportEnAttente ?: return
        exportEnAttente = null
        vm.exporterVersUri(releve, format, uri) { resultat ->
            resultat.onSuccess {
                context?.let { Toast.makeText(it, "Fichier enregistré", Toast.LENGTH_SHORT).show() }
            }.onFailure { erreur(it) }
        }
    }

    private fun erreur(e: Throwable) {
        context?.let { Toast.makeText(it, "Échec de l'export : ${e.message}", Toast.LENGTH_LONG).show() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
