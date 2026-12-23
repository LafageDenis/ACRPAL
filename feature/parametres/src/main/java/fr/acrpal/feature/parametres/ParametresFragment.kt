package fr.acrpal.feature.parametres

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.acrpal.core.geonature.ErreurGeoNature
import fr.acrpal.core.geonature.JeuDeDonnees
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.ZoneEspece
import fr.acrpal.core.ui.AdaptateurListe
import fr.acrpal.core.ui.Dialogues
import fr.acrpal.core.ui.choisir
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.surChangement
import fr.acrpal.feature.parametres.databinding.FragmentParametresBinding
import fr.acrpal.feature.parametres.databinding.ItemElementBinding
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Paramètres : bagueur, site et protocole par défaut ; liste des espèces proposées
 * (France / Monde, sous-espèces) ; gestion des sites (ajout,
 * modification par appui, suppression) et des bagueurs mémorisés ; connexion à GeoNature
 * (adresse, identifiant, mot de passe, jeu de données).
 */
class ParametresFragment : Fragment() {

    private var _b: FragmentParametresBinding? = null
    private val b get() = _b!!
    private val vm: ParametresViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentParametresBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        definirTitre("Paramètres")

        val protocoles = Protocole.entries
        b.acProtocole.setAdapter(
            AdaptateurListe(requireContext(), protocoles, texte = { it.libelle }, actif = { it.actif })
        )
        b.acProtocole.setOnItemClickListener { _, _, i, _ -> vm.definirProtocoleDefaut(protocoles[i]) }

        // Liste des espèces : état initial lu dans les préférences, puis enregistré à chaque choix.
        b.groupeZone.check(if (vm.zoneEspeces == ZoneEspece.FRANCE) R.id.btn_zone_france else R.id.btn_zone_monde)
        b.groupeZone.addOnButtonCheckedListener { _, id, coche ->
            if (coche) vm.definirZoneEspeces(if (id == R.id.btn_zone_france) ZoneEspece.FRANCE else ZoneEspece.MONDE)
        }
        b.switchSousEspeces.isChecked = vm.sousEspecesVisibles
        b.switchSousEspeces.setOnCheckedChangeListener { _, coche -> vm.definirSousEspecesVisibles(coche) }

        b.btnAjouterSite.setOnClickListener { editerSite(null) }
        b.btnAjouterBagueur.setOnClickListener {
            Dialogues.bagueur(requireContext(), emptyList()) { nom, prenom, role -> vm.ajouterBagueur(nom, prenom, role) }
        }

        configurerGeoNature()

        b.tvVersion.text = requireContext().let { ctx ->
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "ACRPAL — version ${info.versionName}"
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.etat.collect { afficher(it) }
            }
        }
    }

    private fun afficher(e: EtatParametres) {
        // Listes déroulantes : une entrée vide (null) permet de retirer la valeur par défaut.
        val choixBagueurs = listOf(null) + e.bagueurs
        b.acBagueur.setAdapter(AdaptateurListe(requireContext(), choixBagueurs, texte = { it?.nomComplet ?: "" }))
        b.acBagueur.setOnItemClickListener { _, _, i, _ -> vm.definirBagueurDefaut(choixBagueurs[i]) }
        b.acBagueur.choisir(e.bagueurDefaut?.nomComplet)

        val choixSites = listOf(null) + e.sites
        b.acSite.setAdapter(AdaptateurListe(requireContext(), choixSites, texte = { it?.nom ?: "" }))
        b.acSite.setOnItemClickListener { _, _, i, _ -> vm.definirSiteDefaut(choixSites[i]) }
        b.acSite.choisir(e.siteDefaut?.nom)

        b.acProtocole.choisir(e.protocoleDefaut.libelle)

        remplirListe(b.listeSites, e.sites, titre = { it.nom }, sousTitre = { s ->
            if (s.estGeolocalise) String.format(Locale.ROOT, "%.5f, %.5f", s.latitude, s.longitude)
            else "Non géolocalisé"
        }, surClic = ::editerSite) { s ->
            Dialogues.confirmer(requireContext(), "Supprimer le site ?", s.nom, "Supprimer") { vm.supprimerSite(s) }
        }

        remplirListe(b.listeBagueurs, e.bagueurs, titre = { it.nomComplet }, sousTitre = { "Initiales : ${it.initiales} — Rôle : ${it.role.name} (appuyer pour changer)" },
            surClic = vm::basculerRole) { bg ->
            Dialogues.confirmer(requireContext(), "Supprimer le bagueur ?", bg.nomComplet, "Supprimer") {
                vm.supprimerBagueur(bg)
            }
        }
    }

    /**
     * Section GeoNature : chaque champ est enregistré dès sa saisie ; le bouton se connecte
     * et remplit la liste des jeux de données (seuls ceux où l'on peut créer des relevés).
     */
    private fun configurerGeoNature() {
        b.etGnUrl.setText(vm.gnUrl)
        b.etGnLogin.setText(vm.gnLogin)
        b.etGnMdp.setText(vm.gnMotDePasse)
        b.etGnUrl.surChangement { vm.definirGnUrl(it); afficherJeux(emptyList()) }
        b.etGnLogin.surChangement { vm.definirGnLogin(it); afficherJeux(emptyList()) }
        b.etGnMdp.surChangement(vm::definirGnMotDePasse)
        afficherJeux(emptyList())

        b.btnGnConnecter.setOnClickListener {
            b.btnGnConnecter.isEnabled = false
            b.btnGnConnecter.text = "Connexion…"
            vm.connecterGeoNature { resultat ->
                val vue = _b ?: return@connecterGeoNature
                vue.btnGnConnecter.isEnabled = true
                vue.btnGnConnecter.text = "Se connecter et charger les jeux de données"
                resultat.onSuccess { (nom, jeux) ->
                    afficherJeux(jeux)
                    val qui = nom?.let { " ($it)" }.orEmpty()
                    if (jeux.isEmpty()) Dialogues.information(requireContext(), "GeoNature",
                        "Connecté$qui, mais aucun jeu de données ne vous permet de créer des relevés Occtax.")
                    else Toast.makeText(requireContext(), "Connecté$qui : ${jeux.size} jeu${if (jeux.size > 1) "x" else ""} de données", Toast.LENGTH_LONG).show()
                    if (jeux.size == 1) { vm.definirGnJeu(jeux[0]); afficherJeux(jeux) }
                }.onFailure { e ->
                    val msg = (e as? ErreurGeoNature)?.message ?: "Échec de la connexion : ${e.message}"
                    Dialogues.information(requireContext(), "GeoNature", msg)
                }
            }
        }
    }

    /** Liste des jeux de données ; vide : seul le jeu déjà choisi est affiché. */
    private fun afficherJeux(jeux: List<JeuDeDonnees>) {
        val choisi = vm.gnJeuChoisi
        val choix = jeux.ifEmpty { listOfNotNull(choisi) }
        b.acGnJeu.setAdapter(AdaptateurListe(requireContext(), choix, texte = { "${it.nom} (n° ${it.id})" }))
        b.acGnJeu.setOnItemClickListener { _, _, i, _ -> vm.definirGnJeu(choix[i]) }
        b.acGnJeu.choisir(choisi?.takeIf { c -> choix.any { it.id == c.id } }?.let { "${it.nom} (n° ${it.id})" })
        b.tilGnJeu.helperText = if (choisi == null) "Connectez-vous pour choisir le jeu de données" else null
    }

    /** Remplit une petite liste (quelques dizaines d'éléments au plus : pas besoin de RecyclerView). */
    private fun <T> remplirListe(
        conteneur: LinearLayout,
        elements: List<T>,
        titre: (T) -> String,
        sousTitre: (T) -> String,
        surClic: ((T) -> Unit)?,
        surSupprimer: (T) -> Unit,
    ) {
        conteneur.removeAllViews()
        elements.forEach { el ->
            val ligne = ItemElementBinding.inflate(layoutInflater, conteneur, false)
            ligne.tvTitre.text = titre(el)
            ligne.tvSousTitre.text = sousTitre(el)
            ligne.btnSupprimer.setOnClickListener { surSupprimer(el) }
            if (surClic != null) ligne.root.setOnClickListener { surClic(el) }
            conteneur.addView(ligne.root)
        }
    }

    private fun editerSite(site: fr.acrpal.core.model.Site?) {
        Dialogues.site(requireContext(), site, positionActuelle = {
            Localisation.position.value?.let { it.latitude to it.longitude }
        }) { s ->
            vm.enregistrerSite(s) { msg -> Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show() }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
