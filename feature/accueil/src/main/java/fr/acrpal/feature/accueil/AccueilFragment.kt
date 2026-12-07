package fr.acrpal.feature.accueil

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.chip.Chip
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.ui.AdaptateurListe
import fr.acrpal.core.ui.Dialogues
import fr.acrpal.core.ui.FiltreDecimal
import fr.acrpal.core.ui.choisir
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.navigateur
import fr.acrpal.core.ui.valeurDecimale
import fr.acrpal.feature.accueil.databinding.FragmentAccueilBinding
import kotlinx.coroutines.launch

/**
 * Écran d'accueil : choix du site, du protocole, de la date, de l'heure de début, du
 * linéaire de filets et des bagueurs, puis bouton « Démarrer le relevé ».
 */
class AccueilFragment : Fragment() {

    private var _b: FragmentAccueilBinding? = null
    private val b get() = _b!!
    private val vm: AccueilViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentAccueilBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        definirTitre("Nouveau relevé")

        // Protocole : STOC Capture visible mais grisé (non sélectionnable).
        val protocoles = Protocole.entries
        b.acProtocole.setAdapter(
            AdaptateurListe(requireContext(), protocoles, texte = { it.libelle }, actif = { it.actif })
        )
        b.acProtocole.setOnItemClickListener { _, _, pos, _ -> vm.choisirProtocole(protocoles[pos]) }

        b.acSite.setOnItemClickListener { _, _, pos, _ -> vm.choisirSite(vm.etat.value.sites[pos]) }
        b.btnAjouterSite.setOnClickListener {
            Dialogues.site(requireContext(), positionActuelle = ::positionActuelle) { site ->
                vm.ajouterSite(site) { msg -> Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show() }
            }
        }

        b.etDate.setOnClickListener { choisirDate() }
        b.tilDate.setEndIconOnClickListener { choisirDate() }
        b.etHeureDebut.setOnClickListener { choisirHeureDebut() }
        b.tilHeureDebut.setEndIconOnClickListener { choisirHeureDebut() }

        // Linéaire de filets (m) : facultatif, 1 décimale maximum. Lu au démarrage du relevé.
        b.etLineaireFilets.filters = arrayOf(FiltreDecimal(1))

        b.btnAjouterBagueur.setOnClickListener {
            Dialogues.bagueur(requireContext(), vm.etat.value.bagueursConnus) { nom, prenom, role ->
                vm.ajouterBagueur(nom, prenom, role)
            }
        }

        b.btnDemarrer.setOnClickListener {
            vm.demarrer(b.etLineaireFilets.valeurDecimale()) { id -> navigateur.versListeOiseaux(id) }
        }

        // Observation de l'état, uniquement quand l'écran est visible.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.etat.collect { afficher(it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.rafraichir() // les sites / bagueurs ont pu être modifiés dans les paramètres
    }

    private fun afficher(e: EtatAccueil) {
        b.acSite.setAdapter(AdaptateurListe(requireContext(), e.sites))
        b.acSite.choisir(e.site?.nom)
        b.tvInfoPosition.text = e.infoPosition
        b.acProtocole.choisir(e.protocole.libelle)
        b.etDate.setText(Horloge.isoVersAffichage(e.date))
        // Heure actuelle tant que l'utilisateur ne l'a pas changée (rafraîchie à chaque retour).
        b.etHeureDebut.setText(e.heureDebutChoisie ?: Horloge.heure())

        // Équipe : une puce par bagueur, avec ses initiales et son rôle ; un appui sur la
        // puce bascule le rôle BG ↔ SG ; la croix retire le bagueur.
        b.chipsBagueurs.removeAllViews()
        e.equipe.forEach { bagueur ->
            b.chipsBagueurs.addView(Chip(requireContext()).apply {
                text = "${bagueur.nomComplet} (${bagueur.initiales}) · ${bagueur.role.name}"
                setOnClickListener { vm.basculerRole(bagueur) }
                isCloseIconVisible = true
                setOnCloseIconClickListener { vm.retirerBagueur(bagueur) }
            })
        }
        b.tvAucunBagueur.visibility = if (e.equipe.isEmpty()) View.VISIBLE else View.GONE

        b.btnDemarrer.visibility = if (e.peutDemarrer) View.VISIBLE else View.GONE

        val enCours = e.releveEnCours
        b.btnReprendre.visibility = if (enCours != null) View.VISIBLE else View.GONE
        if (enCours != null) {
            b.btnReprendre.text =
                "Reprendre le relevé en cours\n${Horloge.isoVersAffichage(enCours.date)} — ${enCours.siteNom}"
            b.btnReprendre.setOnClickListener { navigateur.versListeOiseaux(enCours.id) }
        }
    }

    /** Sélecteur d'heure natif d'Android, au format 24 h. */
    private fun choisirHeureDebut() {
        val (h, m) = Horloge.decomposerHeure(b.etHeureDebut.text?.toString())
        TimePickerDialog(requireContext(), { _, heures, minutes ->
            vm.choisirHeureDebut(Horloge.heure(heures, minutes))
        }, h, m, true).show()
    }

    /** Sélecteur de date natif d'Android (aucune dépendance). */
    private fun choisirDate() {
        val (a, m, j) = Horloge.decomposer(vm.etat.value.date)
        DatePickerDialog(requireContext(), { _, annee, mois, jour ->
            vm.choisirDate(Horloge.iso(annee, mois + 1, jour))
        }, a, m - 1, j).show()
    }

    private fun positionActuelle(): Pair<Double, Double>? =
        Localisation.position.value?.let { it.latitude to it.longitude }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null // évite de retenir la vue après sa destruction (fuite mémoire)
    }
}
