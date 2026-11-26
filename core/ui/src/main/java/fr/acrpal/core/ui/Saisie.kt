package fr.acrpal.core.ui

import android.app.Activity
import android.content.Context
import android.text.Editable
import android.text.InputFilter
import android.text.Spanned
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText

/** Masque le clavier virtuel. */
fun View.masquerClavier() {
    (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
        .hideSoftInputFromWindow(windowToken, 0)
}

/** Masque le clavier depuis une activité. */
fun Activity.masquerClavier() {
    currentFocus?.masquerClavier()
}

/** Écouteur de texte simplifié (seul afterTextChanged est utile ici). */
fun EditText.surChangement(action: (String) -> Unit) {
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) = action(s?.toString().orEmpty())
    })
}

/**
 * Filtre de saisie limitant un nombre décimal à [decimales] chiffres après la virgule.
 * Accepte « , » ou « . » comme séparateur (claviers français).
 */
class FiltreDecimal(private val decimales: Int = 1) : InputFilter {
    private val motif = Regex("^\\d*([.,]\\d{0,$decimales})?$")

    override fun filter(
        source: CharSequence, start: Int, end: Int,
        dest: Spanned, dstart: Int, dend: Int,
    ): CharSequence? {
        val resultat = dest.substring(0, dstart) + source.subSequence(start, end) + dest.substring(dend)
        return if (motif.matches(resultat)) null else ""
    }
}

/** Convertit le texte d'un champ en nombre décimal (null si vide ou invalide). */
fun EditText.valeurDecimale(): Double? =
    text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull()

/** Formate un décimal pour l'affichage à 1 chiffre après la virgule (« 72,5 »). */
fun Double.enTexte1Decimale(): String =
    String.format(java.util.Locale.FRANCE, "%.1f", this)
