package fr.acrpal.feature.accueil

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.data.SiteExistantException
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.location.Position
import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.RoleBagueur
import fr.acrpal.core.model.Geo
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Releve
import fr.acrpal.core.model.Site
import fr.acrpal.core.model.StatutReleve
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** État affiché par l'écran d'accueil. */
data class EtatAccueil(
    val sites: List<Site> = emptyList(),
    val site: Site? = null,
    /** Vrai dès que l'utilisateur a choisi un site lui-même : la position ne le change plus. */
    val siteChoisiManuellement: Boolean = false,
    /** Texte d'information sous le champ site (position, site le plus proche…). */
    val infoPosition: String = "Recherche de la position…",
    val protocole: Protocole = Protocole.STOC_ROZO,
    val date: String = Horloge.aujourdhui(),
    /**
     * Heure de début choisie par l'utilisateur (« HH:mm »), ou null = heure actuelle :
     * tant qu'elle n'est pas modifiée, c'est l'heure de l'appui sur « Démarrer » qui est retenue.
     */
    val heureDebutChoisie: String? = null,
    val equipe: List<Bagueur> = emptyList(),
    val bagueursConnus: List<Bagueur> = emptyList(),
    /** Dernier relevé non terminé, proposé à la reprise. */
    val releveEnCours: Releve? = null,
) {
    /** Le bouton « Démarrer le relevé » n'apparaît que si tout est renseigné. */
    val peutDemarrer: Boolean
        get() = site != null && protocole.actif && date.isNotEmpty() && equipe.isNotEmpty()
}

/**
 * Logique de l'écran d'accueil : valeurs par défaut (paramètres), proposition du site le
 * plus proche selon la position GPS, constitution de l'équipe et création du relevé.
 */
class AccueilViewModel(application: Application) : AndroidViewModel(application) {

    private val donnees = Donnees.de(application)

    private val _etat = MutableStateFlow(EtatAccueil())
    val etat: StateFlow<EtatAccueil> = _etat.asStateFlow()

    init {
        viewModelScope.launch {
            initialiser()
            // Chaque nouvelle position peut changer le site le plus proche.
            Localisation.position.filterNotNull().collect { proposerSitePlusProche(it) }
        }
    }

    /** Applique les paramètres par défaut (site, protocole, bagueur). */
    private suspend fun initialiser() {
        val prefs = donnees.preferences
        val sites = donnees.sites.tous()
        val bagueurs = donnees.bagueurs.tous()
        val bagueurDefaut = bagueurs.firstOrNull { it.id == prefs.bagueurParDefautId }
        val enCours = donnees.releves.tous().firstOrNull { it.statut == StatutReleve.EN_COURS }
        _etat.update {
            it.copy(
                sites = sites,
                site = it.site ?: sites.firstOrNull { s -> s.id == prefs.siteParDefautId },
                protocole = prefs.protocoleParDefaut,
                equipe = if (it.equipe.isEmpty()) listOfNotNull(bagueurDefaut) else it.equipe,
                bagueursConnus = bagueurs,
                releveEnCours = enCours,
                infoPosition = if (Localisation.permissionAccordee(getApplication())) {
                    it.infoPosition
                } else {
                    "Localisation non autorisée : site par défaut utilisé"
                },
            )
        }
        Localisation.position.value?.let { proposerSitePlusProche(it) }
    }

    /** Recharge les listes (au retour des paramètres, par exemple). */
    fun rafraichir() {
        viewModelScope.launch { initialiser() }
    }

    private fun proposerSitePlusProche(p: Position) {
        _etat.update { e ->
            val plusProche = Geo.sitePlusProche(p.latitude, p.longitude, e.sites)
            when {
                plusProche == null -> e.copy(infoPosition = "Position : ${coord(p)} — aucun site géolocalisé")
                e.siteChoisiManuellement -> e.copy(
                    infoPosition = "Site le plus proche : ${plusProche.first.nom} (${distance(plusProche.second)})"
                )
                else -> e.copy(
                    site = plusProche.first,
                    infoPosition = "Site le plus proche proposé (${distance(plusProche.second)})",
                )
            }
        }
    }

    fun choisirSite(site: Site) =
        _etat.update { it.copy(site = site, siteChoisiManuellement = true) }

    fun choisirProtocole(p: Protocole) {
        if (p.actif) _etat.update { it.copy(protocole = p) }
    }

    fun choisirDate(iso: String) = _etat.update { it.copy(date = iso) }

    fun choisirHeureDebut(hhmm: String) = _etat.update { it.copy(heureDebutChoisie = hhmm) }

    /** Ajoute un site, le mémorise et le sélectionne. */
    fun ajouterSite(site: Site, surErreur: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val id = donnees.sites.enregistrer(site)
                val sites = donnees.sites.tous()
                _etat.update {
                    it.copy(sites = sites, site = sites.firstOrNull { s -> s.id == id }, siteChoisiManuellement = true)
                }
                // Met à jour l'information « site le plus proche » avec le nouveau site.
                Localisation.position.value?.let { p -> proposerSitePlusProche(p) }
            } catch (e: SiteExistantException) {
                surErreur(e.message.orEmpty())
            }
        }
    }

    /** Ajoute un bagueur à l'équipe (et le mémorise pour les prochaines fois). */
    fun ajouterBagueur(nom: String, prenom: String, role: RoleBagueur) {
        viewModelScope.launch {
            val b = donnees.bagueurs.ajouter(nom, prenom, role)
            val connus = donnees.bagueurs.tous()
            _etat.update { e ->
                // Déjà dans l'équipe : on met seulement son rôle à jour.
                val equipe = if (e.equipe.any { it.id == b.id }) e.equipe.map { if (it.id == b.id) b else it }
                else e.equipe + b
                e.copy(equipe = equipe, bagueursConnus = connus)
            }
        }
    }

    fun retirerBagueur(b: Bagueur) = _etat.update { e -> e.copy(equipe = e.equipe.filter { it.id != b.id }) }

    /**
     * Bascule le rôle BG ↔ SG d'un bagueur de l'équipe (appui sur sa puce). Le nouveau
     * rôle est aussi mémorisé : il sera proposé au prochain relevé.
     */
    fun basculerRole(b: Bagueur) {
        val nouveau = b.copy(role = b.role.autre())
        _etat.update { e -> e.copy(equipe = e.equipe.map { if (it.id == b.id) nouveau else it }) }
        viewModelScope.launch { donnees.bagueurs.changerRole(b.id, nouveau.role) }
    }

    /**
     * Crée le relevé en base et renvoie son identifiant via [surCree].
     * [lineaireFilets] : linéaire de filets en mètres (null si non renseigné).
     */
    fun demarrer(lineaireFilets: Double?, surCree: (Long) -> Unit) {
        val e = _etat.value
        val site = e.site ?: return
        if (!e.peutDemarrer) return
        viewModelScope.launch {
            val id = donnees.releves.creer(
                Releve(
                    date = e.date, siteId = site.id, siteNom = site.nom,
                    protocole = e.protocole, bagueurs = e.equipe,
                    heureDebut = e.heureDebutChoisie ?: Horloge.heure(),
                    lineaireFilets = lineaireFilets,
                )
            )
            surCree(id)
        }
    }

    private fun distance(m: Double) =
        if (m < 1000) "${m.toInt()} m" else String.format(java.util.Locale.FRANCE, "%.1f km", m / 1000)

    private fun coord(p: Position) =
        String.format(java.util.Locale.ROOT, "%.5f, %.5f", p.latitude, p.longitude)
}
