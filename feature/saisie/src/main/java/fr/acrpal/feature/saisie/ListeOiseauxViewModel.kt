package fr.acrpal.feature.saisie

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Releve
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Données de la table 1 : le relevé et ses oiseaux. */
class ListeOiseauxViewModel(application: Application) : AndroidViewModel(application) {

    private val donnees = Donnees.de(application)
    private val releves = donnees.releves

    private val _releve = MutableStateFlow<Releve?>(null)
    val releve: StateFlow<Releve?> = _releve.asStateFlow()

    private val _oiseaux = MutableStateFlow<List<Oiseau>>(emptyList())
    val oiseaux: StateFlow<List<Oiseau>> = _oiseaux.asStateFlow()

    /** Nombre d'oiseaux en cours de saisie (non validés, cf. Brouillon). */
    private val _enCours = MutableStateFlow(0)
    val enCours: StateFlow<Int> = _enCours.asStateFlow()

    /**
     * (Re)charge le relevé : appelé à chaque affichage pour voir le dernier oiseau validé.
     * C'est aussi l'occasion d'une mesure météo (au démarrage de la session, puis au plus
     * toutes les 30 min pendant la saisie, cf. CollecteMeteo).
     */
    fun charger(releveId: Long) {
        viewModelScope.launch {
            val releve = releves.parId(releveId)
            _releve.value = releve
            _oiseaux.value = releves.oiseaux(releveId)
            _enCours.value = releves.brouillons(releveId).size
            if (releve != null) mesurerMeteo(releve, fin = false)
        }
    }

    /** Lance une mesure météo et, une fois prise, affiche la météo mise à jour. */
    private fun mesurerMeteo(releve: Releve, fin: Boolean) {
        val p = Localisation.position.value?.let { it.latitude to it.longitude }
        donnees.collecteMeteo.mesurerSiUtile(releve, fin, p)?.invokeOnCompletion {
            viewModelScope.launch { _releve.value = releves.parId(releve.id) }
        }
    }

    fun supprimer(oiseau: Oiseau) {
        viewModelScope.launch {
            releves.supprimerOiseau(oiseau.id)
            _oiseaux.value = releves.oiseaux(oiseau.releveId)
            // Un oiseau en cours de modification est supprimé avec lui.
            _enCours.value = releves.brouillons(oiseau.releveId).size
        }
    }

    /** Clôture le relevé en notant l'heure de fin (heure actuelle), puis exécute [ensuite]. */
    fun terminer(releveId: Long, ensuite: () -> Unit) {
        viewModelScope.launch {
            releves.terminer(releveId, heureFin = Horloge.heure())
            // Dernière mesure météo de la session (elle se poursuit après le changement d'écran).
            releves.parId(releveId)?.let { mesurerMeteo(it, fin = true) }
            ensuite()
        }
    }
}
