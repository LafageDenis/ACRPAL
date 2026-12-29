package fr.acrpal.feature.saisie

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.model.Brouillon
import fr.acrpal.core.model.ChampSaisie
import fr.acrpal.core.model.Horloge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Oiseaux en cours de saisie d'un relevé (un formulaire par oiseau). */
class SaisieOiseauxViewModel(application: Application) : AndroidViewModel(application) {

    private val releves = Donnees.de(application).releves

    /** Oiseaux en cours, dans l'ordre d'ouverture ; null tant qu'ils ne sont pas chargés. */
    private val _brouillons = MutableStateFlow<List<Brouillon>?>(null)
    val brouillons: StateFlow<List<Brouillon>?> = _brouillons.asStateFlow()

    /** Libellés des onglets (ACTION · BAGUE · ESPECE), par brouillon. */
    val etiquettes = mutableMapOf<Long, String>()

    /** Oiseau à afficher après un chargement ou une ouverture (consommé par l'écran). */
    var aAfficher: Long? = null

    private var releveId = 0L

    /**
     * Charge les oiseaux en cours du relevé puis, si demandé, ouvre un nouvel oiseau
     * ([nouveau]) ou la modification de l'oiseau [oiseauId] (sans doublon : un oiseau déjà en
     * cours de modification est simplement affiché).
     */
    fun charger(releveId: Long, oiseauId: Long?, nouveau: Boolean) {
        if (_brouillons.value != null) return
        this.releveId = releveId
        // HEURE et position relevées tout de suite : l'écran s'ouvre à l'appui sur « + ».
        val instant = System.currentTimeMillis()
        val position = Localisation.position.value
        viewModelScope.launch {
            val existants = releves.brouillons(releveId)
            val oiseaux = releves.oiseaux(releveId).associateBy { it.id }
            existants.forEach { b ->
                etiquettes[b.id] = etiquetteInitiale(b) { id -> oiseaux[id]?.let { o -> listOfNotNull(o.action, o.bague, o.espece) } }
            }
            var liste = existants
            val dejaOuvert = oiseauId?.let { id -> existants.firstOrNull { it.oiseauId == id } }
            when {
                dejaOuvert != null -> aAfficher = dejaOuvert.id
                oiseauId != null || nouveau -> {
                    val b = releves.ouvrirBrouillon(
                        releveId, oiseauId, Horloge.heure(instant), position?.latitude, position?.longitude
                    )
                    val o = oiseauId?.let { oiseaux[it] }
                    etiquettes[b.id] = o?.let { listOfNotNull(it.action, it.bague, it.espece).joinToString(" · ") }
                        ?: listOfNotNull("B", b.bagueProposee).joinToString(" · ")
                    liste = existants + b
                    aAfficher = b.id
                }
            }
            _brouillons.value = liste
        }
    }

    /**
     * « + » : ouvre un oiseau de plus (HEURE et position de cet instant), après avoir
     * enregistré les valeurs des formulaires ouverts ([enCours] : brouillon → valeurs) pour
     * que la bague suivante tienne compte des bagues qui y sont tapées.
     */
    fun ajouter(enCours: List<Pair<Long, Map<ChampSaisie, String>>>) {
        val instant = System.currentTimeMillis()
        val position = Localisation.position.value
        viewModelScope.launch {
            enCours.forEach { (id, champs) -> releves.majBrouillon(id, champs) }
            val b = releves.ouvrirBrouillon(
                releveId, null, Horloge.heure(instant), position?.latitude, position?.longitude
            )
            etiquettes[b.id] = listOfNotNull("B", b.bagueProposee).joinToString(" · ")
            aAfficher = b.id
            _brouillons.value = _brouillons.value.orEmpty() + b
        }
    }

    /** Oiseau validé ou abandonné : sa page se ferme. */
    fun retirer(brouillonId: Long) {
        etiquettes.remove(brouillonId)
        _brouillons.value = _brouillons.value.orEmpty().filter { it.id != brouillonId }
    }

    /** « Abandonner tout » au retour : tous les oiseaux en cours sont supprimés. */
    fun abandonnerTout(ensuite: () -> Unit) {
        val ids = _brouillons.value.orEmpty().map { it.id }
        viewModelScope.launch {
            ids.forEach { releves.supprimerBrouillon(it) }
            ensuite()
        }
    }

    private fun etiquetteInitiale(b: Brouillon, oiseau: (Long) -> List<String>?): String {
        val parties = if (b.champs.isNotEmpty()) {
            listOfNotNull(b.valeur(ChampSaisie.ACTION), b.valeur(ChampSaisie.BAGUE), b.valeur(ChampSaisie.ESPECE))
        } else b.oiseauId?.let(oiseau) ?: listOfNotNull("B", b.bagueProposee)
        return parties.joinToString(" · ")
    }
}
