package fr.acrpal.feature.releves

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.export.ConstructeurTableau
import fr.acrpal.core.export.Exporteur
import fr.acrpal.core.export.FormatExport
import fr.acrpal.core.model.Releve
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Ligne de la table 2 : un relevé et son nombre d'oiseaux. */
data class LigneReleve(val releve: Releve, val nbOiseaux: Int)

class MesRelevesViewModel(application: Application) : AndroidViewModel(application) {

    private val releves = Donnees.de(application).releves

    private val _lignes = MutableStateFlow<List<LigneReleve>?>(null)
    val lignes: StateFlow<List<LigneReleve>?> = _lignes.asStateFlow()

    fun charger() {
        viewModelScope.launch {
            _lignes.value = releves.tous().map { LigneReleve(it, releves.oiseaux(it.id).size) }
        }
    }

    fun supprimer(releve: Releve) {
        viewModelScope.launch {
            releves.supprimer(releve.id)
            charger()
        }
    }

    /**
     * Écrit l'export dans le cache de l'application (dossier « exports ») pour le partager.
     * Les anciens exports sont supprimés au passage (pas d'accumulation de fichiers).
     */
    fun exporterVersCache(releve: Releve, format: FormatExport, ensuite: (Result<File>) -> Unit) {
        viewModelScope.launch {
            val resultat = runCatching {
                val oiseaux = releves.oiseaux(releve.id)
                withContext(Dispatchers.IO) {
                    val dossier = File(getApplication<Application>().cacheDir, "exports")
                    dossier.mkdirs()
                    dossier.listFiles()?.forEach { it.delete() }
                    val fichier = File(dossier, ConstructeurTableau.nomFichier(releve, format))
                    fichier.outputStream().use { Exporteur.exporter(releve, oiseaux, format, it) }
                    fichier
                }
            }
            ensuite(resultat)
        }
    }

    /** Écrit l'export à l'emplacement choisi par l'utilisateur (sélecteur de fichiers système). */
    fun exporterVersUri(releve: Releve, format: FormatExport, uri: Uri, ensuite: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val resultat = runCatching {
                val oiseaux = releves.oiseaux(releve.id)
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    // "wt" : écrase un éventuel fichier existant.
                    resolver.openOutputStream(uri, "wt")?.use {
                        Exporteur.exporter(releve, oiseaux, format, it)
                    } ?: error("Impossible d'ouvrir le fichier")
                }
            }
            ensuite(resultat)
        }
    }
}
