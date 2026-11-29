package fr.acrpal.feature.parametres

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.data.SiteExistantException
import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.RoleBagueur
import fr.acrpal.core.model.Protocole
import fr.acrpal.core.model.Site
import fr.acrpal.core.model.ZoneEspece
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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

    fun supprimerBagueur(b: Bagueur) {
        viewModelScope.launch {
            donnees.bagueurs.supprimer(b.id)
            if (prefs.bagueurParDefautId == b.id) prefs.bagueurParDefautId = null
            recharger()
        }
    }
}
