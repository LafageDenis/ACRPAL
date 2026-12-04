package fr.acrpal.feature.releves

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.acrpal.core.data.Donnees
import fr.acrpal.core.export.ConstructeurSynthese
import fr.acrpal.core.export.ConstructeurTableau
import fr.acrpal.core.export.Exporteur
import fr.acrpal.core.export.FormatExport
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.Releve
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/** Ligne de la table 2 : un relevé et son nombre d'oiseaux. */
data class LigneReleve(val releve: Releve, val nbOiseaux: Int)

/** Ce que l'utilisateur veut exporter. */
sealed interface DemandeExport {
    val nomFichier: String
    val typeMime: String

    /** Un relevé, en CSV ou EXCEL (une ligne par oiseau). */
    data class UnReleve(val releve: Releve, val format: FormatExport) : DemandeExport {
        override val nomFichier get() = ConstructeurTableau.nomFichier(releve, format)
        override val typeMime get() = format.typeMime
    }

    /** Synthèse PDF des sites et dates choisis. */
    data class Synthese(val sites: Set<String>, val dates: Set<String>) : DemandeExport {
        override val nomFichier get() = ConstructeurSynthese.nomFichier(Horloge.aujourdhui())
        override val typeMime get() = ConstructeurSynthese.TYPE_MIME
    }
}

class MesRelevesViewModel(application: Application) : AndroidViewModel(application) {

    private val donnees = Donnees.de(application)
    private val releves = donnees.releves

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

    /** Sites et dates (ISO, plus récente d'abord) proposés pour la synthèse. */
    fun choixSynthese(): Pair<List<String>, List<String>> {
        val tous = _lignes.value.orEmpty().map { it.releve }
        val sites = tous.map { it.siteNom }.distinct().sortedBy { it.lowercase() }
        val dates = tous.map { it.date }.distinct().sortedDescending()
        return sites to dates
    }

    /**
     * Écrit l'export dans le cache de l'application (dossier « exports ») pour le partager.
     * Les anciens exports sont supprimés au passage (pas d'accumulation de fichiers).
     */
    fun exporterVersCache(demande: DemandeExport, ensuite: (Result<File>) -> Unit) {
        viewModelScope.launch {
            val resultat = runCatching {
                val ecrire = preparer(demande)
                withContext(Dispatchers.IO) {
                    val dossier = File(getApplication<Application>().cacheDir, "exports")
                    dossier.mkdirs()
                    dossier.listFiles()?.forEach { it.delete() }
                    val fichier = File(dossier, demande.nomFichier)
                    fichier.outputStream().use(ecrire)
                    fichier
                }
            }
            ensuite(resultat)
        }
    }

    /** Écrit l'export à l'emplacement choisi par l'utilisateur (sélecteur de fichiers système). */
    fun exporterVersUri(demande: DemandeExport, uri: Uri, ensuite: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val resultat = runCatching {
                val ecrire = preparer(demande)
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    // "wt" : écrase un éventuel fichier existant.
                    resolver.openOutputStream(uri, "wt")?.use(ecrire) ?: error("Impossible d'ouvrir le fichier")
                }
            }
            ensuite(resultat)
        }
    }

    /** Charge les données nécessaires puis renvoie la fonction d'écriture du fichier. */
    private suspend fun preparer(demande: DemandeExport): (OutputStream) -> Unit {
        when (demande) {
            is DemandeExport.UnReleve -> {
                val oiseaux = releves.oiseaux(demande.releve.id)
                return { sortie -> Exporteur.exporter(demande.releve, oiseaux, demande.format, sortie) }
            }
            is DemandeExport.Synthese -> {
                donnees.especes.charger()
                val choisis = releves.tous().filter { it.siteNom in demande.sites && it.date in demande.dates }
                val blocs = ConstructeurSynthese.construire(
                    choisis.map { it to releves.oiseaux(it.id) }, demande.sites, demande.dates,
                    // Nom vernaculaire ; nom latin si l'espèce n'a pas de nom français.
                    nomVern = { code -> donnees.especes.parCode(code)?.let { it.nomVern.ifBlank { it.lbNom } } },
                )
                val logo = BitmapFactory.decodeResource(
                    getApplication<Application>().resources, fr.acrpal.core.ui.R.drawable.acrpal_logo)
                return { sortie -> EcrivainPdfSynthese.ecrire(blocs, sortie, logo) }
            }
        }
    }
}
