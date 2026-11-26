package fr.acrpal.core.ui

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.TextView

/**
 * Infobulle éphémère affichée sous une vue (par défaut pendant 1 seconde), utilisée pour
 * expliquer le code choisi dans un menu déroulant.
 *
 * Un Toast n'a pas été retenu : sa durée n'est pas réglable (≈ 2 s minimum) et il
 * s'affiche loin du champ concerné.
 */
object Infobulle {

    /** Durée d'affichage demandée par le cahier des charges. */
    const val DUREE_MS = 1_000L

    private var courante: PopupWindow? = null

    fun afficher(ancre: View, texte: String, dureeMs: Long = DUREE_MS) {
        if (texte.isBlank() || !ancre.isAttachedToWindow) return
        courante?.dismiss() // une seule infobulle à la fois
        val vue = LayoutInflater.from(ancre.context)
            .inflate(R.layout.acrpal_infobulle, null) as TextView
        vue.text = texte
        val popup = PopupWindow(
            vue, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false
        ).apply {
            isTouchable = false
            elevation = 8f
        }
        popup.showAsDropDown(ancre, 0, 0, Gravity.START)
        courante = popup
        ancre.postDelayed({
            if (popup.isShowing) runCatching { popup.dismiss() }
            if (courante === popup) courante = null
        }, dureeMs)
    }
}
