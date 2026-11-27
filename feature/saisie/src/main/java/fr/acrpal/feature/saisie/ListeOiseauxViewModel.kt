package fr.acrpal.feature.saisie

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Releve
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Données de la table 1 : le relevé et ses oiseaux. */
class ListeOiseauxViewModel(application: Application) : AndroidViewModel(application) {

    private val releves = Donnees.de(application).releves

    private val _releve = MutableStateFlow<Releve?>(null)
    val releve: StateFlow<Releve?> = _releve.asStateFlow()

    private val _oiseaux = MutableStateFlow<List<Oiseau>>(emptyList())
    val oiseaux: StateFlow<List<Oiseau>> = _oiseaux.asStateFlow()

    /** (Re)charge le relevé : appelé à chaque affichage pour voir le dernier oiseau validé. */
    fun charger(releveId: Long) {
        viewModelScope.launch {
            _releve.value = releves.parId(releveId)
            _oiseaux.value = releves.oiseaux(releveId)
        }
    }

    fun supprimer(oiseau: Oiseau) {
        viewModelScope.launch {
            releves.supprimerOiseau(oiseau.id)
            _oiseaux.value = releves.oiseaux(oiseau.releveId)
        }
    }

    /** Clôture le relevé en notant l'heure de fin (heure actuelle), puis exécute [ensuite]. */
    fun terminer(releveId: Long, ensuite: () -> Unit) {
        viewModelScope.launch {
            releves.terminer(releveId, heureFin = Horloge.heure())
            ensuite()
        }
    }
}
