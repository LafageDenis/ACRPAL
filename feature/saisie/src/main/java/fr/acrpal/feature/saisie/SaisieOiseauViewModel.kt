package fr.acrpal.feature.saisie

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.model.Brouillon
import fr.acrpal.core.model.ChampSaisie
import fr.acrpal.core.model.ClassementAges
import fr.acrpal.core.model.FiltreEspeces
import fr.acrpal.core.model.NumerotationBague
import fr.acrpal.core.model.CodeLibelle
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Releve
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Tout ce dont le formulaire a besoin pour s'initialiser. */
data class ContexteSaisie(
    val releve: Releve,
    /** Oiseau en cours de saisie (brouillon) affiché par ce formulaire. */
    val brouillon: Brouillon,
    /** Oiseaux déjà saisis (hors oiseau modifié), dans l'ordre de saisie. */
    val precedents: List<Oiseau>,
    /**
     * Oiseaux pour la numérotation des bagues : [precedents] + bagues réservées par les AUTRES
     * oiseaux en cours (cf. NumerotationBague.avecReservations).
     */
    val pourNumerotation: List<Oiseau>,
    /** Oiseau modifié, ou null pour un nouvel oiseau. */
    val existant: Oiseau?,
    /** Données automatiques (figées à l'ouverture de l'oiseau, c.-à-d. à l'appui sur « + »). */
    val heure: String?,
    val latitude: Double?,
    val longitude: Double?,
)

class SaisieOiseauViewModel(application: Application) : AndroidViewModel(application) {

    private val donnees = Donnees.de(application)
    val especes = donnees.especes

    private val _contexte = MutableStateFlow<ContexteSaisie?>(null)
    val contexte: StateFlow<ContexteSaisie?> = _contexte.asStateFlow()

    /** Nombre de captures par espèce (classement des suggestions), chargé avec le contexte. */
    @Volatile var captures: Map<String, Int> = emptyMap()
        private set

    /** Espèces proposées (réglage France / Monde et sous-espèces des Paramètres). */
    val filtreEspeces: FiltreEspeces = donnees.preferences.filtreEspeces

    /** Codes AGE dans l'ordre du menu (6 plus fréquents d'abord), chargés avec le contexte. */
    var ages: List<CodeLibelle> = ClassementAges.classer(emptyMap())
        private set

    /** Champs facultatifs masqués (Paramètres > Choix des champs). */
    val champsMasques: Set<ChampSaisie> = donnees.preferences.champsMasques

    /** Ordre des champs enregistré (bouton « Personnaliser »). */
    val ordreChamps: List<ChampSaisie> get() = donnees.preferences.ordreChamps

    /**
     * Personnalisation en cours : ordre des champs pas encore enregistré (conservé si
     * l'écran est recréé, ex. rotation) ; null hors personnalisation.
     */
    var ordreEnCours: List<ChampSaisie>? = null

    fun enregistrerOrdre(ordre: List<ChampSaisie>) {
        donnees.preferences.ordreChamps = ordre
    }

    /** Vrai tant que le formulaire n'a pas encore été rempli avec le contexte. */
    var aRemplir = true

    /**
     * Charge le contexte une seule fois. HEURE, LAT et LON viennent du brouillon : elles ont
     * été relevées à l'ouverture de l'oiseau (appui sur « + »).
     */
    fun charger(brouillonId: Long) {
        if (_contexte.value != null) return
        viewModelScope.launch {
            especes.charger()
            captures = donnees.releves.capturesParEspece()
            ages = ClassementAges.classer(donnees.releves.capturesParAge())
            val brouillon = donnees.releves.brouillon(brouillonId) ?: return@launch
            val releve = donnees.releves.parId(brouillon.releveId) ?: return@launch
            val tous = donnees.releves.oiseaux(releve.id)
            val existant = brouillon.oiseauId?.let { id -> tous.firstOrNull { it.id == id } }
            val precedents = if (existant == null) tous else tous.filter { it.id < existant.id }
            val autres = donnees.releves.brouillons(releve.id).filter { it.id != brouillon.id }
            _contexte.value = ContexteSaisie(
                releve = releve,
                brouillon = brouillon,
                precedents = precedents,
                pourNumerotation = NumerotationBague.avecReservations(precedents, autres),
                existant = existant,
                heure = brouillon.heure,
                latitude = brouillon.latitude,
                longitude = brouillon.longitude,
            )
        }
    }

    /** Vrai une fois l'oiseau validé ou abandonné : le brouillon n'existe plus. */
    @Volatile var termine = false
        private set

    /** Enregistre les valeurs du formulaire dans le brouillon (rien après validation ou abandon). */
    fun sauverBrouillon(champs: Map<ChampSaisie, String>) {
        val id = _contexte.value?.brouillon?.id ?: return
        if (termine) return
        // Hors viewModelScope : l'écriture doit aboutir même si l'écran se ferme.
        Ecritures.lancer { if (!termine) donnees.releves.majBrouillon(id, champs) }
    }

    /** Enregistre l'oiseau et supprime son brouillon, puis exécute [ensuite]. */
    fun valider(oiseau: Oiseau, ensuite: () -> Unit) {
        val id = _contexte.value?.brouillon?.id ?: return
        termine = true
        viewModelScope.launch {
            donnees.releves.validerBrouillon(id, oiseau)
            ensuite()
        }
    }

    /** Abandonne l'oiseau (rien n'est enregistré), puis exécute [ensuite]. */
    fun abandonner(ensuite: () -> Unit) {
        val id = _contexte.value?.brouillon?.id ?: return
        termine = true
        viewModelScope.launch {
            donnees.releves.supprimerBrouillon(id)
            ensuite()
        }
    }
}
