package fr.acrpal.feature.saisie

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.model.ChampSaisie
import fr.acrpal.core.model.ClassementAges
import fr.acrpal.core.model.FiltreEspeces
import fr.acrpal.core.model.CodeLibelle
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Releve
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Tout ce dont le formulaire a besoin pour s'initialiser. */
data class ContexteSaisie(
    val releve: Releve,
    /** Oiseaux déjà saisis (hors oiseau modifié), dans l'ordre de saisie. */
    val precedents: List<Oiseau>,
    /** Oiseau modifié, ou null pour un nouvel oiseau. */
    val existant: Oiseau?,
    /** Données automatiques (figées à l'ouverture du formulaire, c.-à-d. à l'appui sur « + »). */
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
     * Charge le contexte une seule fois. Pour un nouvel oiseau, HEURE, LAT et LON sont
     * relevées immédiatement : l'ouverture du formulaire suit l'appui sur « + ».
     */
    fun charger(releveId: Long, oiseauId: Long) {
        if (_contexte.value != null) return
        // Capture immédiate (avant toute attente) de l'heure et de la position.
        val instant = System.currentTimeMillis()
        val position = Localisation.position.value
        viewModelScope.launch {
            especes.charger()
            captures = donnees.releves.capturesParEspece()
            ages = ClassementAges.classer(donnees.releves.capturesParAge())
            val releve = donnees.releves.parId(releveId) ?: return@launch
            val tous = donnees.releves.oiseaux(releveId)
            val existant = tous.firstOrNull { it.id == oiseauId }
            _contexte.value = ContexteSaisie(
                releve = releve,
                precedents = if (existant == null) tous else tous.filter { it.id < existant.id },
                existant = existant,
                heure = if (existant != null) existant.heure else Horloge.heure(instant),
                latitude = if (existant != null) existant.latitude else position?.latitude,
                longitude = if (existant != null) existant.longitude else position?.longitude,
            )
        }
    }

    fun enregistrer(oiseau: Oiseau, ensuite: () -> Unit) {
        viewModelScope.launch {
            donnees.releves.enregistrerOiseau(oiseau)
            ensuite()
        }
    }
}
