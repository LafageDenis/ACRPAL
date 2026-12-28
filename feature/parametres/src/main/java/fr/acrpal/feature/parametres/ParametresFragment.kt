package fr.acrpal.feature.parametres

import android.os.Bundle
import android.transition.TransitionManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.checkbox.MaterialCheckBox
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.acrpal.core.geonature.ErreurGeoNature
import fr.acrpal.core.geonature.JeuDeDonnees
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.meteo.ErreurMeteo
import fr.acrpal.core.model.AgregationMeteo
import fr.acrpal.core.model.ChampSaisie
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
import kotlin.math.roundToInt

/**
 * Paramètres : bagueur, site et protocole par défaut ; liste des espèces proposées
 * (France / Monde, sous-espèces) ; champs affichés dans le formulaire de saisie ; gestion des sites (ajout,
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

        configurerChoixChamps()

        b.btnAjouterSite.setOnClickListener { editerSite(null) }
        b.btnAjouterBagueur.setOnClickListener {
            Dialogues.bagueur(requireContext(), emptyList()) { nom, prenom, role -> vm.ajouterBagueur(nom, prenom, role) }
        }

        configurerGeoNature()
        configurerMeteo()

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
     * Accordéon « Choix des champs » : une case par champ du formulaire de saisie (ordre par
     * défaut) ; décocher masque le champ. ACTION, CENTRE, BAGUE, ESPECE, SEXE et AGE restent
     * toujours affichés (cases cochées et grisées).
     */
    private fun configurerChoixChamps() {
        val masques = vm.champsMasques
        ChampSaisie.ORDRE_DEFAUT.forEach { champ ->
            val case = MaterialCheckBox(requireContext()).apply {
                text = if (champ.obligatoire) "${champ.libelle} *" else champ.libelle
                isChecked = !champ.masquable || champ !in masques
                isEnabled = champ.masquable
                setOnCheckedChangeListener { _, coche -> vm.afficherChamp(champ, coche) }
            }
            b.grilleChoixChamps.addView(case, GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f),
            ).apply { width = 0 })
        }
        b.enteteChoixChamps.setOnClickListener {
            val ouvrir = !b.groupeChoixChamps.isVisible
            TransitionManager.beginDelayedTransition(b.root as ViewGroup)
            b.groupeChoixChamps.isVisible = ouvrir
            b.ivChevronChamps.animate().rotation(if (ouvrir) 180f else 0f).setDuration(200).start()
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
        b.etGnUrl.surChangement { vm.definirGnUrl(it); afficherJeux() }
        b.etGnLogin.surChangement { vm.definirGnLogin(it); afficherJeux() }
        b.etGnMdp.surChangement(vm::definirGnMotDePasse)
        configurerRechercheJeu()
        afficherJeux()

        b.btnGnConnecter.setOnClickListener {
            b.btnGnConnecter.isEnabled = false
            b.btnGnConnecter.text = "Connexion…"
            vm.connecterGeoNature { resultat ->
                val vue = _b ?: return@connecterGeoNature
                vue.btnGnConnecter.isEnabled = true
                vue.btnGnConnecter.text = "Se connecter et charger les jeux de données"
                resultat.onSuccess { (nom, jeux) ->
                    afficherJeux()
                    val qui = nom?.let { " ($it)" }.orEmpty()
                    if (jeux.isEmpty()) Dialogues.information(requireContext(), "GeoNature",
                        "Connecté$qui, mais aucun jeu de données ne vous permet de créer des relevés Occtax.")
                    else Toast.makeText(requireContext(), "Connecté$qui : ${jeux.size} jeu${if (jeux.size > 1) "x" else ""} de données", Toast.LENGTH_LONG).show()
                    if (jeux.size == 1) { vm.definirGnJeu(jeux[0]); afficherJeux() }
                }.onFailure { e ->
                    val msg = (e as? ErreurGeoNature)?.message ?: "Échec de la connexion : ${e.message}"
                    Dialogues.information(requireContext(), "GeoNature", msg)
                }
            }
        }
    }

    /**
     * Section Météo : la clé OpenWeather est enregistrée dès sa saisie ; « Tester la clé »
     * demande la météo actuelle à la position du téléphone (à défaut, au centre de la France).
     */
    private fun configurerMeteo() {
        b.etMeteoCle.setText(vm.cleMeteo)
        b.etMeteoCle.surChangement { vm.cleMeteo = it }
        vm.erreurCollecteMeteo?.let { erreur ->
            b.tvMeteoEtat.text = "${b.tvMeteoEtat.text}\n\nDernière collecte : $erreur"
        }
        b.btnMeteoTester.setOnClickListener {
            val p = Localisation.position.value
            b.btnMeteoTester.isEnabled = false
            b.btnMeteoTester.text = "Interrogation d'OpenWeather…"
            vm.testerMeteo(p?.latitude ?: 46.6, p?.longitude ?: 2.4) { resultat ->
                val vue = _b ?: return@testerMeteo
                vue.btnMeteoTester.isEnabled = true
                vue.btnMeteoTester.text = "Tester la clé"
                val ou = if (p != null) "à votre position" else "au centre de la France (position inconnue)"
                val msg = resultat.fold(
                    onSuccess = { m ->
                        val detail = listOfNotNull(
                            m.temperature?.let { String.format(Locale.FRANCE, "%.1f °C", it) },
                            m.ventKmh?.let { v -> "vent ${v.roundToInt()} km/h" + (m.ventDegres?.let { " " + AgregationMeteo.direction(it) } ?: "") },
                            m.humidite?.let { "humidité ${it.roundToInt()} %" },
                            String.format(Locale.FRANCE, "pluie %.1f mm sur la dernière heure", m.pluie1h),
                        ).joinToString(", ")
                        "Clé valide. Météo actuelle $ou : $detail."
                    },
                    onFailure = { e -> (e as? ErreurMeteo)?.message ?: "Échec : ${e.message}" },
                )
                Dialogues.information(requireContext(), "Météo", msg)
            }
        }
    }

    /**
     * Jeu de données : champ de RECHERCHE. Taper du texte filtre les jeux chargés (mots du
     * nom ou numéro, sans casse ni accents) ; un appui sur le champ montre toute la liste.
     * Le jeu n'est retenu qu'en choisissant une suggestion : en quittant le champ, le texte
     * revient au jeu retenu.
     */
    private fun configurerRechercheJeu() {
        val champ = b.acGnJeu
        champ.threshold = 1
        champ.setOnItemClickListener { parent, _, i, _ ->
            vm.definirGnJeu(parent.getItemAtPosition(i) as JeuDeDonnees)
            champ.clearFocus()
            majAideJeu()
        }
        // Le libellé du jeu retenu est effacé dès qu'on touche le champ : on tape directement
        // la recherche (sans quoi le texte s'ajouterait au libellé).
        fun preparerRecherche() {
            if (champ.text?.toString() == vm.gnJeuChoisi?.let(JeuxDonneesAdapter::libelle)) champ.setText("", true)
            if ((champ.adapter?.count ?: 0) > 0) champ.post { if (champ.hasFocus()) champ.showDropDown() }
        }
        champ.setOnClickListener { preparerRecherche() }
        champ.setOnFocusChangeListener { _, focus ->
            if (focus) {
                preparerRecherche()
            } else {
                champ.choisir(vm.gnJeuChoisi?.let(JeuxDonneesAdapter::libelle))
            }
            majAideJeu()
        }
    }

    /** (Re)remplit les suggestions avec les derniers jeux chargés et affiche le jeu retenu. */
    private fun afficherJeux() {
        val jeux = vm.gnJeux.ifEmpty { listOfNotNull(vm.gnJeuChoisi) }
        b.acGnJeu.setAdapter(JeuxDonneesAdapter(requireContext(), jeux))
        if (!b.acGnJeu.hasFocus()) b.acGnJeu.choisir(vm.gnJeuChoisi?.let(JeuxDonneesAdapter::libelle))
        majAideJeu()
    }

    private fun majAideJeu() {
        b.tilGnJeu.helperText = when {
            vm.gnJeux.isEmpty() && vm.gnJeuChoisi == null -> "Connectez-vous pour choisir le jeu de données"
            b.acGnJeu.hasFocus() -> "Tapez une partie du nom ou le numéro, puis choisissez"
            vm.gnJeuChoisi == null -> "Aucun jeu choisi"
            else -> null
        }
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
