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
import androidx.appcompat.app.AlertDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import fr.acrpal.core.export.ConstructeurSynthese
import fr.acrpal.feature.releves.databinding.DialogueSyntheseBinding
import fr.acrpal.core.export.FormatExport
import fr.acrpal.core.geonature.ErreurGeoNature
import fr.acrpal.core.geonature.ResultatEnvoi
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.StatutReleve
import fr.acrpal.core.ui.Dialogues
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.navigateur
import fr.acrpal.feature.releves.databinding.FragmentMesRelevesBinding
import kotlinx.coroutines.launch

/**
 * « Mes relevés » (table 2) : DATE, SITE, CONSULTER, EXPORTER.
 *
 * Export en deux étapes :
 *  1. choix du format (CSV, EXCEL ou GeoNature) ;
 *  2. choix de la destination : partage (e-mail, messagerie…) ou enregistrement sur le
 *     téléphone via le sélecteur de fichiers d'Android (aucune permission de stockage
 *     nécessaire).
 *
 * GeoNature : pas de fichier ; aperçu de la synthèse (individus par espèce, âge et sexe)
 * puis envoi direct au serveur configuré dans les Paramètres.
 *
 * Bouton « Synthèse PDF » : choix des sites et des dates, puis même choix de destination.
 */
class MesRelevesFragment : Fragment() {

    private var _b: FragmentMesRelevesBinding? = null
    private val b get() = _b!!
    private val vm: MesRelevesViewModel by viewModels()

    /** Export en attente du choix d'emplacement par l'utilisateur. */
    private var exportEnAttente: DemandeExport? = null

    // Un lanceur par type MIME (le type est fixé à la création du contrat).
    private val enregistrerCsv = registerForActivityResult(
        ActivityResultContracts.CreateDocument(FormatExport.CSV.typeMime)
    ) { uri -> uri?.let { ecrire(it) } }

    private val enregistrerExcel = registerForActivityResult(
        ActivityResultContracts.CreateDocument(FormatExport.EXCEL.typeMime)
    ) { uri -> uri?.let { ecrire(it) } }

    private val enregistrerPdf = registerForActivityResult(
        ActivityResultContracts.CreateDocument(ConstructeurSynthese.TYPE_MIME)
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
        b.btnSynthese.setOnClickListener { choisirSynthese() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.lignes.collect { lignes ->
                    if (lignes == null) return@collect
                    adapter.submitList(lignes)
                    b.tvVide.visibility = if (lignes.isEmpty()) View.VISIBLE else View.GONE
                    b.rvReleves.visibility = if (lignes.isEmpty()) View.GONE else View.VISIBLE
                    b.btnSynthese.isEnabled = lignes.isNotEmpty()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.charger()
    }

    /** Étape 1 : popup de choix du format (fichiers, ou envoi vers GeoNature en dernier). */
    private fun choisirFormat(releve: Releve) {
        val formats = FormatExport.entries
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Format d'export")
            .setItems((formats.map { it.libelle } + LIBELLE_GEONATURE).toTypedArray()) { _, i ->
                if (i == formats.size) preparerGeoNature(releve)
                else choisirDestination(DemandeExport.UnReleve(releve, formats[i]), "Fichier ${formats[i].libelle}")
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    /**
     * Synthèse PDF : choix des sites et des dates (tout coché au départ). Un tableau sera
     * produit pour chaque couple (site, date) sélectionné ayant au moins un relevé.
     */
    private fun choisirSynthese() {
        val (sites, dates) = vm.choixSynthese()
        val d = DialogueSyntheseBinding.inflate(layoutInflater)
        fun puces(groupe: ChipGroup, valeurs: List<String>, texte: (String) -> String) = valeurs.map { v ->
            (layoutInflater.inflate(R.layout.item_puce_filtre, groupe, false) as Chip).apply {
                text = texte(v); tag = v; isChecked = true
                groupe.addView(this)
            }
        }
        val pucesSites = puces(d.groupeSites, sites) { it }
        val pucesDates = puces(d.groupeDates, dates, Horloge::isoVersAffichage)
        // « Tout / rien » : tout décoche si tout est coché, sinon tout coche.
        fun basculer(liste: List<Chip>) { val etat = !liste.all { it.isChecked }; liste.forEach { it.isChecked = etat } }
        d.btnTousSites.setOnClickListener { basculer(pucesSites) }
        d.btnToutesDates.setOnClickListener { basculer(pucesDates) }

        val dialogue = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Synthèse PDF")
            .setView(d.root)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Générer", null)
            .show()
        dialogue.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val sitesChoisis = pucesSites.filter { it.isChecked }.mapTo(HashSet()) { it.tag as String }
            val datesChoisies = pucesDates.filter { it.isChecked }.mapTo(HashSet()) { it.tag as String }
            val existe = vm.lignes.value.orEmpty()
                .any { it.releve.siteNom in sitesChoisis && it.releve.date in datesChoisies }
            if (!existe) {
                Toast.makeText(requireContext(), "Aucun relevé pour cette sélection", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            dialogue.dismiss()
            choisirDestination(DemandeExport.Synthese(sitesChoisis, datesChoisies), "Synthèse PDF")
        }
    }

    /** Étape 2 : partager (e-mail…) ou enregistrer sur le téléphone. */
    private fun choisirDestination(demande: DemandeExport, titre: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(titre)
            .setItems(arrayOf("Partager (e-mail, messagerie…)", "Enregistrer sur le téléphone")) { _, i ->
                if (i == 0) partager(demande) else enregistrer(demande)
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun partager(demande: DemandeExport) {
        vm.exporterVersCache(demande) { resultat ->
            resultat.onSuccess { fichier ->
                val ctx = context ?: return@onSuccess
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.exports", fichier)
                val intention = Intent(Intent.ACTION_SEND).apply {
                    type = demande.typeMime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    when (demande) {
                        is DemandeExport.UnReleve -> {
                            val r = demande.releve
                            putExtra(Intent.EXTRA_SUBJECT, "Baguage ${Horloge.isoVersAffichage(r.date)} — ${r.siteNom}")
                            putExtra(Intent.EXTRA_TEXT, "Données de baguage (${r.protocole.libelle}) en pièce jointe.")
                        }
                        is DemandeExport.Synthese -> {
                            putExtra(Intent.EXTRA_SUBJECT, "Synthèse des captures de baguage")
                            putExtra(Intent.EXTRA_TEXT, "Synthèse des captures (PDF) en pièce jointe.")
                        }
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intention, "Partager le fichier"))
            }.onFailure { erreur(it) }
        }
    }

    private fun enregistrer(demande: DemandeExport) {
        exportEnAttente = demande
        val lanceur = when (demande) {
            is DemandeExport.Synthese -> enregistrerPdf
            is DemandeExport.UnReleve -> when (demande.format) {
                FormatExport.CSV -> enregistrerCsv
                FormatExport.EXCEL -> enregistrerExcel
            }
        }
        lanceur.launch(demande.nomFichier)
    }

    private fun ecrire(uri: android.net.Uri) {
        val demande = exportEnAttente ?: return
        exportEnAttente = null
        vm.exporterVersUri(demande, uri) { resultat ->
            resultat.onSuccess {
                context?.let { Toast.makeText(it, "Fichier enregistré", Toast.LENGTH_SHORT).show() }
            }.onFailure { erreur(it) }
        }
    }

    // ---------------------------------------------------------------- GeoNature

    /** Aperçu de ce qui sera envoyé, puis confirmation. */
    private fun preparerGeoNature(releve: Releve) {
        vm.preparerGeoNature(releve) { resultat ->
            val ctx = context ?: return@preparerGeoNature
            resultat.onFailure { e ->
                if (e is ErreurGeoNature && !vm.geoNatureConfiguree()) {
                    MaterialAlertDialogBuilder(ctx)
                        .setTitle(LIBELLE_GEONATURE)
                        .setMessage(e.message)
                        .setNegativeButton("Annuler", null)
                        .setPositiveButton("Paramètres") { _, _ -> navigateur.versParametres() }
                        .show()
                } else Dialogues.information(ctx, LIBELLE_GEONATURE, e.message ?: e.toString())
            }.onSuccess { a ->
                val s = a.synthese
                val message = buildString {
                    append("${Horloge.isoVersAffichage(a.releve.date)} — ${a.releve.siteNom}\n")
                    append("Jeu de données : ${a.jeuDonnees}\n")
                    if (a.originePosition == "oiseaux") append("Position : moyenne des positions des captures (site non géolocalisé)\n")
                    append("\n${s.nbIndividus} individu${if (s.nbIndividus > 1) "s" else ""}, ")
                    append("${s.nbEspeces} espèce${if (s.nbEspeces > 1) "s" else ""}")
                    if (s.nbMorts > 0) append(", dont ${s.nbMorts} mort${if (s.nbMorts > 1) "s" else ""}")
                    append(" :\n")
                    s.occurrences.forEach { o -> append("• ${o.libelle} : ${o.nombre}\n") }
                    if (s.ignores.isNotEmpty()) {
                        append("\nNon envoyés (espèce sans correspondance TAXREF ou non saisie) :\n")
                        s.ignores.forEach { (code, n) -> append("• $code : $n\n") }
                    }
                    if (a.releve.statut == StatutReleve.EN_COURS) {
                        append("\n⚠ Relevé en cours : les oiseaux saisis ensuite ne seront pas envoyés.\n")
                    }
                    a.releve.geoNature?.takeIf { it.estEnvoye }?.let {
                        append("\n⚠ Déjà envoyé le ${it.envoyeLe} (relevé GeoNature n° ${it.idReleve}). ")
                        append("Un nouvel envoi créera un second relevé.")
                    }
                }
                if (s.occurrences.isEmpty()) {
                    Dialogues.information(ctx, LIBELLE_GEONATURE, message + "\nRien à envoyer.")
                    return@onSuccess
                }
                val dejaEnvoye = a.releve.geoNature?.estEnvoye == true
                MaterialAlertDialogBuilder(ctx)
                    .setTitle("Envoyer à GeoNature ?")
                    .setMessage(message.trimEnd())
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton(if (dejaEnvoye) "Renvoyer" else "Envoyer") { _, _ -> envoyerGeoNature(a, dejaEnvoye) }
                    .show()
            }
        }
    }

    private fun envoyerGeoNature(apercu: ApercuGeoNature, nouveau: Boolean) {
        val ctx = requireContext()
        val attente = MaterialAlertDialogBuilder(ctx)
            .setTitle(LIBELLE_GEONATURE)
            .setMessage("Envoi en cours…")
            .setCancelable(false)
            .show()
        vm.envoyerGeoNature(apercu, nouveau) { resultat ->
            attente.dismiss()
            val c = context ?: return@envoyerGeoNature
            resultat.onSuccess { r ->
                val msg = when (r) {
                    is ResultatEnvoi.Cree -> "Relevé GeoNature n° ${r.idReleve} créé : ${r.nbOccurrences} espèce" +
                        "${if (r.nbOccurrences > 1) "s" else ""}, ${r.nbIndividus} individu${if (r.nbIndividus > 1) "s" else ""}." +
                        if (r.refusees.isEmpty()) "" else
                            "\n\nRefusées par GeoNature, non importées :\n" +
                                r.refusees.joinToString("\n") { "• ${it.nomCite} (${it.nombre}) : ${it.motif}" }
                    is ResultatEnvoi.DejaPresent -> "Ce relevé était déjà dans GeoNature (relevé n° ${r.idReleve}) : " +
                        "un envoi précédent avait abouti. Rien n'a été recréé."
                }
                Dialogues.information(c, LIBELLE_GEONATURE, msg)
            }.onFailure { e ->
                Dialogues.information(c, "Échec de l'envoi", (e as? ErreurGeoNature)?.message ?: "Erreur : ${e.message}")
            }
        }
    }

    private fun erreur(e: Throwable) {
        context?.let { Toast.makeText(it, "Échec de l'export : ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private companion object {
        const val LIBELLE_GEONATURE = "GeoNature"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
