package fr.acrpal.feature.saisie

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Écritures des brouillons, indépendantes du cycle de vie des écrans : un brouillon
 * enregistré au moment où l'écran se ferme (passage en arrière-plan, retour) doit aller
 * jusqu'au bout. Exécutées une par une, dans l'ordre (la dernière valeur l'emporte).
 */
internal object Ecritures {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun lancer(ecriture: suspend () -> Unit) {
        portee.launch { runCatching { ecriture() } }
    }
}
