package fr.acrpal.core.ui

import android.content.Context
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.acrpal.core.model.Bagueur
import fr.acrpal.core.model.RoleBagueur
import fr.acrpal.core.model.Geo
import fr.acrpal.core.model.Site
import fr.acrpal.core.ui.databinding.AcrpalDialogueBagueurBinding
import fr.acrpal.core.ui.databinding.AcrpalDialogueSiteBinding
import java.util.Locale

/**
 * Boîtes de dialogue partagées par l'écran d'accueil et l'écran des paramètres.
 * Elles ne font que collecter et valider la saisie : l'enregistrement est laissé à
 * l'appelant (le module UI ne dépend pas de la couche données).
 */
object Dialogues {

    /**
     * Saisie d'un site.
     * @param site            site à modifier, ou null pour un nouveau site.
     * @param positionActuelle fournit la position GPS courante (lat, lon) si connue.
     * @param surValidation   reçoit le site saisi (id conservé en modification).
     */
    fun site(
        context: Context,
        site: Site? = null,
        positionActuelle: () -> Pair<Double, Double>?,
        surValidation: (Site) -> Unit,
    ) {
        val b = AcrpalDialogueSiteBinding.inflate(LayoutInflater.from(context))
        site?.let {
            b.etNom.setText(it.nom)
            it.latitude?.let { v -> b.etLat.setText(coord(v)) }
            it.longitude?.let { v -> b.etLon.setText(coord(v)) }
        }
        b.btnMaPosition.setOnClickListener {
            val p = positionActuelle()
            if (p == null) {
                b.tilLat.error = "Position GPS pas encore disponible"
            } else {
                b.tilLat.error = null
                b.etLat.setText(coord(p.first))
                b.etLon.setText(coord(p.second))
            }
        }
        val dialogue = MaterialAlertDialogBuilder(context)
            .setTitle(if (site == null) "Nouveau site" else "Modifier le site")
            .setView(b.root)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer", null) // écouteur posé après show() (cf. plus bas)
            .show()
        // On remplace l'écouteur pour NE PAS fermer la boîte en cas d'erreur de saisie.
        dialogue.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val nom = b.etNom.text?.toString()?.trim().orEmpty()
            val latTxt = b.etLat.text?.toString()?.trim().orEmpty()
            val lonTxt = b.etLon.text?.toString()?.trim().orEmpty()
            val lat = latTxt.replace(',', '.').toDoubleOrNull()
            val lon = lonTxt.replace(',', '.').toDoubleOrNull()
            b.tilNom.error = if (nom.isEmpty()) "Nom obligatoire" else null
            b.tilLat.error = when {
                latTxt.isEmpty() && lonTxt.isEmpty() -> null
                lat == null || !Geo.latitudeValide(lat) -> "Latitude entre -90 et 90"
                else -> null
            }
            b.tilLon.error = when {
                latTxt.isEmpty() && lonTxt.isEmpty() -> null
                lon == null || !Geo.longitudeValide(lon) -> "Longitude entre -180 et 180"
                else -> null
            }
            if (b.tilNom.error == null && b.tilLat.error == null && b.tilLon.error == null) {
                surValidation(
                    Site(id = site?.id ?: 0, nom = nom, latitude = lat, longitude = lon)
                )
                dialogue.dismiss()
            }
        }
    }

    /**
     * Saisie d'un bagueur : sélection d'un bagueur connu ou saisie nom + prénom, et
     * choix du rôle (BG par défaut, ou le rôle mémorisé du bagueur connu choisi).
     * Les initiales (1re lettre du nom + 1re lettre du prénom) sont affichées en direct.
     */
    fun bagueur(
        context: Context,
        connus: List<Bagueur>,
        surValidation: (nom: String, prenom: String, role: RoleBagueur) -> Unit,
    ) {
        val b = AcrpalDialogueBagueurBinding.inflate(LayoutInflater.from(context))
        if (connus.isEmpty()) {
            b.tilConnus.visibility = android.view.View.GONE
        } else {
            b.acConnus.setAdapter(AdaptateurListe(context, connus))
            b.acConnus.setOnItemClickListener { _, _, position, _ ->
                val choisi = connus[position]
                b.etNom.setText(choisi.nom)
                b.etPrenom.setText(choisi.prenom)
                b.groupeRole.check(if (choisi.role == RoleBagueur.SG) R.id.btn_role_sg else R.id.btn_role_bg)
            }
        }
        fun majInitiales() {
            val apercu = Bagueur(nom = b.etNom.text.toString(), prenom = b.etPrenom.text.toString())
            b.tvInitiales.text = if (apercu.initiales.isEmpty()) "" else "Initiales : ${apercu.initiales}"
        }
        b.etNom.surChangement { majInitiales() }
        b.etPrenom.surChangement { majInitiales() }

        val dialogue = MaterialAlertDialogBuilder(context)
            .setTitle("Ajouter un bagueur")
            .setView(b.root)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Ajouter", null)
            .show()
        dialogue.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val nom = b.etNom.text?.toString()?.trim().orEmpty()
            val prenom = b.etPrenom.text?.toString()?.trim().orEmpty()
            b.tilNom.error = if (nom.isEmpty()) "Nom obligatoire" else null
            b.tilPrenom.error = if (prenom.isEmpty()) "Prénom obligatoire" else null
            if (nom.isNotEmpty() && prenom.isNotEmpty()) {
                val role = if (b.groupeRole.checkedButtonId == R.id.btn_role_sg) RoleBagueur.SG else RoleBagueur.BG
                surValidation(nom, prenom, role)
                dialogue.dismiss()
            }
        }
    }

    /** Demande de confirmation simple (suppression…). */
    fun confirmer(context: Context, titre: String, message: String, action: String, surOui: () -> Unit) {
        MaterialAlertDialogBuilder(context)
            .setTitle(titre)
            .setMessage(message)
            .setNegativeButton("Annuler", null)
            .setPositiveButton(action) { _, _ -> surOui() }
            .show()
    }

    /** Message simple avec un bouton « OK » (erreur, résultat d'un envoi…). */
    fun information(context: Context, titre: String, message: String) {
        MaterialAlertDialogBuilder(context)
            .setTitle(titre)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    /** Coordonnée à 6 décimales (≈ 10 cm), séparateur « . ». */
    private fun coord(v: Double) = String.format(Locale.ROOT, "%.6f", v)
}
