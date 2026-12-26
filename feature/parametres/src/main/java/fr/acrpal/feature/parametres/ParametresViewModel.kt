package fr.acrpal.feature.parametres

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.data.SiteExistantException
import fr.acrpal.core.geonature.ClientGeoNature
import fr.acrpal.core.geonature.ConfigGeoNature
import fr.acrpal.core.geonature.ErreurGeoNature
import fr.acrpal.core.geonature.JeuDeDonnees
import fr.acrpal.core.meteo.ClientOpenWeather
import fr.acrpal.core.meteo.ErreurMeteo
import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.MesureMeteo
import fr.acrpal.core.model.ChampSaisie
import fr.acrpal.core.model.RoleBagueur
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Site
import fr.acrpal.core.model.ZoneEspece
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EtatParametres(
    val sites: List<Site> = emptyList(),
    val bagueurs: List<Bagueur> = emptyList(),
    val siteDefaut: Site? = null,
    val bagueurDefaut: Bagueur? = null,
    val protocoleDefaut: Protocole = Protocole.STOC_ROZO,
)

class ParametresViewModel(application: Application) : AndroidViewModel(application) {

    private val donnees = Donnees.de(application)
    private val prefs = donnees.preferences

    private val _etat = MutableStateFlow(EtatParametres())
    val etat: StateFlow<EtatParametres> = _etat.asStateFlow()

    init { recharger() }

    private fun recharger() {
        viewModelScope.launch {
            val sites = donnees.sites.tous()
            val bagueurs = donnees.bagueurs.tous()
            _etat.value = EtatParametres(
                sites = sites,
                bagueurs = bagueurs,
                siteDefaut = sites.firstOrNull { it.id == prefs.siteParDefautId },
                bagueurDefaut = bagueurs.firstOrNull { it.id == prefs.bagueurParDefautId },
                protocoleDefaut = prefs.protocoleParDefaut,
            )
        }
    }

    /** Réglages actuels de la liste des espèces (lus une fois à l'ouverture de l'écran). */
    val zoneEspeces: ZoneEspece get() = prefs.zoneEspeces
    val sousEspecesVisibles: Boolean get() = prefs.sousEspecesVisibles

    /** Champs du formulaire de saisie masqués (Choix des champs). */
    val champsMasques: Set<ChampSaisie> get() = prefs.champsMasques

    fun afficherChamp(champ: ChampSaisie, visible: Boolean) {
        prefs.champsMasques = if (visible) prefs.champsMasques - champ else prefs.champsMasques + champ
    }

    fun definirZoneEspeces(z: ZoneEspece) { prefs.zoneEspeces = z }
    fun definirSousEspecesVisibles(v: Boolean) { prefs.sousEspecesVisibles = v }

    fun definirSiteDefaut(site: Site?) { prefs.siteParDefautId = site?.id; recharger() }
    fun definirBagueurDefaut(b: Bagueur?) { prefs.bagueurParDefautId = b?.id; recharger() }
    fun definirProtocoleDefaut(p: Protocole) { if (p.actif) prefs.protocoleParDefaut = p; recharger() }

    fun enregistrerSite(site: Site, surErreur: (String) -> Unit) {
        viewModelScope.launch {
            try {
                donnees.sites.enregistrer(site)
            } catch (e: SiteExistantException) {
                surErreur(e.message.orEmpty())
            }
            recharger()
        }
    }

    fun supprimerSite(site: Site) {
        viewModelScope.launch {
            donnees.sites.supprimer(site.id)
            if (prefs.siteParDefautId == site.id) prefs.siteParDefautId = null
            recharger()
        }
    }

    fun ajouterBagueur(nom: String, prenom: String, role: RoleBagueur) {
        viewModelScope.launch { donnees.bagueurs.ajouter(nom, prenom, role); recharger() }
    }

    /** Bascule le rôle mémorisé (BG ↔ SG) d'un bagueur. */
    fun basculerRole(b: Bagueur) {
        viewModelScope.launch { donnees.bagueurs.changerRole(b.id, b.role.autre()); recharger() }
    }

    // ---------------------------------------------------------------- GeoNature

    private val gn = donnees.geoNature

    /** Réglages GeoNature (lus une fois à l'ouverture de l'écran). */
    val gnUrl: String get() = gn.url
    val gnLogin: String get() = gn.login
    val gnMotDePasse: String get() = gn.motDePasse
    val gnJeuChoisi: JeuDeDonnees? get() = gn.idJeuDonnees?.let { JeuDeDonnees(it, gn.nomJeuDonnees) }
    /** Jeux de données du dernier chargement (recherche hors connexion). */
    val gnJeux: List<JeuDeDonnees> get() = gn.jeuxDeDonnees.map { (id, nom) -> JeuDeDonnees(id, nom) }

    fun definirGnUrl(v: String) { if (v.trim() != gn.url) { gn.url = v; oublierJeu() } }
    fun definirGnLogin(v: String) { if (v.trim() != gn.login) { gn.login = v; oublierJeu() } }
    fun definirGnMotDePasse(v: String) { if (v != gn.motDePasse) gn.motDePasse = v }
    fun definirGnJeu(j: JeuDeDonnees) { gn.idJeuDonnees = j.id; gn.nomJeuDonnees = j.nom }

    /** Un autre serveur ou un autre compte : l'ancien jeu de données ne vaut plus. */
    private fun oublierJeu() { gn.idJeuDonnees = null; gn.nomJeuDonnees = ""; gn.jeuxDeDonnees = emptyList() }

    /**
     * Se connecte à GeoNature et charge les jeux de données où l'utilisateur peut créer des
     * relevés Occtax. [ensuite] reçoit le nom de l'utilisateur connecté et les jeux.
     */
    fun connecterGeoNature(ensuite: (Result<Pair<String?, List<JeuDeDonnees>>>) -> Unit) {
        viewModelScope.launch {
            val resultat = withContext(Dispatchers.IO) {
                runCatching {
                    val config = ConfigGeoNature(gn.url, gn.login, gn.motDePasse)
                    if (!config.estComplete) throw ErreurGeoNature("Renseignez l'adresse, l'identifiant et le mot de passe.")
                    val client = ClientGeoNature(config)
                    val session = client.connecter()
                    session.nomComplet to client.jeuxDeDonnees(session)
                }
            }
            resultat.onSuccess { (_, jeux) -> gn.jeuxDeDonnees = jeux.map { it.id to it.nom } }
            ensuite(resultat)
        }
    }

    // ---------------------------------------------------------------- Météo

    /** Clé d'API OpenWeather (enregistrée dès sa saisie). */
    var cleMeteo: String
        get() = donnees.meteo.cleOpenWeather
        set(v) { donnees.meteo.cleOpenWeather = v }

    /** Dernière erreur de la collecte automatique (null : aucune, ou dernière mesure réussie). */
    val erreurCollecteMeteo: String? get() = donnees.collecteMeteo.derniereErreur

    /**
     * Teste la clé : météo actuelle en ([latitude], [longitude]). [ensuite] reçoit la mesure
     * ou l'erreur (message en français dans [ErreurMeteo]).
     */
    fun testerMeteo(latitude: Double, longitude: Double, ensuite: (Result<MesureMeteo>) -> Unit) {
        val cle = donnees.meteo.cleOpenWeather
        viewModelScope.launch {
            ensuite(withContext(Dispatchers.IO) { runCatching { ClientOpenWeather(cle).mesurer(latitude, longitude) } })
        }
    }

    fun supprimerBagueur(b: Bagueur) {
        viewModelScope.launch {
            donnees.bagueurs.supprimer(b.id)
            if (prefs.bagueurParDefautId == b.id) prefs.bagueurParDefautId = null
            recharger()
        }
    }
}
