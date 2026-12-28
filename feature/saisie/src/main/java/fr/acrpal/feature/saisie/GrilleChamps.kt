package fr.acrpal.feature.saisie

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Grille des champs du formulaire de saisie.
 *
 * Mise en page : les enfants visibles sont posés ligne par ligne, de gauche à droite, dans
 * l'ordre des enfants. Chaque enfant demande une fraction de la largeur ([LayoutParams.largeur]) ;
 * un enfant qui ne tient plus sur la ligne passe à la suivante, et les enfants d'une ligne se
 * partagent toute la largeur au prorata de leur fraction (pas de trou en bout de ligne, même
 * quand des champs sont masqués ou déplacés).
 *
 * Personnalisation ([enEdition]) : les champs ne réagissent plus au toucher ; un appui long
 * sur un champ le soulève, puis il suit le doigt et prend la place du champ survolé. Le
 * défilement automatique s'enclenche près des bords de l'écran. Un glissé rapide (sans appui
 * long) fait toujours défiler le formulaire.
 */
class GrilleChamps @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    class LayoutParams(largeur: Int, hauteur: Int) : ViewGroup.LayoutParams(largeur, hauteur) {
        /** Fraction de la largeur de la ligne (1 = ligne entière). */
        var fraction: Float = 1f
    }

    private val densite = resources.displayMetrics.density
    private val ecartH = (8 * densite).roundToInt()
    private val ecartV = (8 * densite).roundToInt()

    /** Appelé à chaque déplacement d'un champ pendant la personnalisation. */
    var surDeplacement: (() -> Unit)? = null

    /** Mode personnalisation : les champs se déplacent par appui long + glisser. */
    var enEdition: Boolean = false
        set(v) {
            if (field == v) return
            field = v
            if (!v) terminerGlisser()
            invalidate()
        }

    // ------------------------------------------------------------------ Mise en page

    /** Position calculée de chaque enfant visible (même ordre que les enfants). */
    private val cadres = HashMap<View, Rect>()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val largeurTotale = MeasureSpec.getSize(widthMeasureSpec)
        val utile = largeurTotale - paddingLeft - paddingRight
        cadres.clear()
        var y = paddingTop
        lignes().forEach { ligne ->
            y += ecartV
            val somme = ligne.sumOf { (it.layoutParams as LayoutParams).fraction.toDouble() }.toFloat()
            val disponible = utile - ecartH * (ligne.size - 1)
            var x = paddingLeft
            var hauteurLigne = 0
            ligne.forEachIndexed { i, enfant ->
                val lp = enfant.layoutParams as LayoutParams
                // Le dernier champ prend le reste (pas de pixel perdu à cause des arrondis).
                val l = if (i == ligne.lastIndex) paddingLeft + utile - x
                else (disponible * lp.fraction / somme).roundToInt()
                enfant.measure(
                    MeasureSpec.makeMeasureSpec(l, MeasureSpec.EXACTLY),
                    getChildMeasureSpec(heightMeasureSpec, 0, lp.height),
                )
                cadres[enfant] = Rect(x, y, x + l, y + enfant.measuredHeight)
                hauteurLigne = max(hauteurLigne, enfant.measuredHeight)
                x += l + ecartH
            }
            y += hauteurLigne
        }
        y += paddingBottom
        setMeasuredDimension(largeurTotale, resolveSize(y, heightMeasureSpec))
    }

    /** Enfants visibles regroupés par ligne. */
    private fun lignes(): List<List<View>> {
        val lignes = mutableListOf<MutableList<View>>()
        var occupe = 0f
        for (i in 0 until childCount) {
            val enfant = getChildAt(i)
            if (enfant.visibility == GONE) continue
            val f = (enfant.layoutParams as LayoutParams).fraction
            if (lignes.isEmpty() || occupe + f > 1f + TOLERANCE) {
                lignes.add(mutableListOf())
                occupe = 0f
            }
            lignes.last().add(enfant)
            occupe += f
        }
        return lignes
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) {
            val enfant = getChildAt(i)
            val c = cadres[enfant] ?: continue
            enfant.layout(c.left, c.top, c.right, c.bottom)
        }
        // Le champ déplacé a pu changer de place : il reste sous le doigt.
        glisse?.let { suivreDoigt(it) }
    }

    override fun checkLayoutParams(p: ViewGroup.LayoutParams?) = p is LayoutParams
    override fun generateDefaultLayoutParams() = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    override fun generateLayoutParams(attrs: AttributeSet?) =
        LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    override fun generateLayoutParams(p: ViewGroup.LayoutParams?) =
        LayoutParams(p?.width ?: ViewGroup.LayoutParams.MATCH_PARENT, p?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT)

    /** Fraction de ligne occupée par un enfant. */
    fun definirFraction(enfant: View, fraction: Float) {
        (enfant.layoutParams as LayoutParams).fraction = fraction
        requestLayout()
    }

    /** Enfants dans l'ordre d'affichage. */
    fun ordre(): List<View> = (0 until childCount).map { getChildAt(it) }

    /** Réordonne les enfants (les vues absentes de [vues] restent à la fin). */
    fun ordonner(vues: List<View>) {
        vues.filter { it.parent === this }.forEachIndexed { i, v -> deplacer(v, i) }
        requestLayout()
        invalidate()
    }

    private fun deplacer(v: View, index: Int) {
        val actuel = indexOfChild(v)
        if (actuel == index || actuel < 0) return
        // Détacher / rattacher : pas de perte d'état ni d'animation (contrairement à removeView).
        detachViewFromParent(actuel)
        attachViewToParent(v, index, v.layoutParams)
    }

    // ------------------------------------------------------------------ Personnalisation

    private val delaiAppuiLong = ViewConfiguration.getLongPressTimeout().toLong()
    private val seuil = ViewConfiguration.get(context).scaledTouchSlop

    private var xAppui = 0f
    private var yAppui = 0f
    /** Dernière position du doigt, en coordonnées écran. */
    private var xEcran = 0f
    private var yEcran = 0f
    /** Champ en cours de déplacement, et position du doigt dans ce champ. */
    private var glisse: View? = null
    private var decalageX = 0f
    private var decalageY = 0f
    /** Champ que le champ déplacé vient d'enjamber (évite un va-et-vient sous le doigt). */
    private var dernierEnjambe: View? = null

    private val appuiLong = Runnable { commencerGlisser() }
    private val defilement = object : Runnable {
        override fun run() {
            val vue = glisse ?: return
            val scroll = parent as? ScrollView ?: parent?.parent as? ScrollView ?: return
            val pos = IntArray(2).also { scroll.getLocationOnScreen(it) }
            val marge = 56 * densite
            val vitesse = (12 * densite).roundToInt()
            val dy = when {
                yEcran < pos[1] + marge -> -vitesse
                yEcran > pos[1] + scroll.height - marge -> vitesse
                else -> 0
            }
            if (dy != 0 && scroll.canScrollVertically(dy)) {
                scroll.scrollBy(0, dy)
                suivreDoigt(vue)
                chercherPlace(vue)
            }
            postOnAnimation(this)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = enEdition

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!enEdition) return super.onTouchEvent(ev)
        xEcran = ev.rawX
        yEcran = ev.rawY
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                xAppui = ev.x
                yAppui = ev.y
                postDelayed(appuiLong, delaiAppuiLong)
            }
            MotionEvent.ACTION_MOVE -> {
                val vue = glisse
                if (vue == null) {
                    if (abs(ev.x - xAppui) > seuil || abs(ev.y - yAppui) > seuil) removeCallbacks(appuiLong)
                } else {
                    suivreDoigt(vue)
                    chercherPlace(vue)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> terminerGlisser()
        }
        return true
    }

    /** Position du doigt dans la grille (la grille a pu défiler depuis le dernier événement). */
    private fun doigtLocal(): Pair<Float, Float> {
        val pos = IntArray(2).also { getLocationOnScreen(it) }
        return (xEcran - pos[0]) to (yEcran - pos[1])
    }

    private fun commencerGlisser() {
        val vue = enfantSous(xAppui, yAppui) ?: return
        glisse = vue
        dernierEnjambe = null
        decalageX = xAppui - vue.left
        decalageY = yAppui - vue.top
        parent?.requestDisallowInterceptTouchEvent(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        vue.animate().scaleX(1.04f).scaleY(1.04f).alpha(0.85f).translationZ(8 * densite).setDuration(120).start()
        postOnAnimation(defilement)
        invalidate()
    }

    private fun suivreDoigt(vue: View) {
        val (x, y) = doigtLocal()
        vue.translationX = x - decalageX - vue.left
        vue.translationY = y - decalageY - vue.top
        invalidate()
    }

    /** Le champ déplacé prend la place du champ sous le doigt (ou la dernière place, sous la grille). */
    private fun chercherPlace(vue: View) {
        val (x, y) = doigtLocal()
        val cible = enfantSous(x, y, sauf = vue)
        if (cible == null) {
            dernierEnjambe = null
            val dernier = ordre().lastOrNull { it.visibility != GONE }
            if (dernier != null && dernier !== vue && y > dernier.bottom) {
                deplacer(vue, indexOfChild(dernier))
                requestLayout()
                surDeplacement?.invoke()
            }
            return
        }
        if (cible === dernierEnjambe) return
        dernierEnjambe = cible
        deplacer(vue, indexOfChild(cible))
        requestLayout()
        surDeplacement?.invoke()
    }

    private fun enfantSous(x: Float, y: Float, sauf: View? = null): View? =
        ordre().firstOrNull { v ->
            v !== sauf && v.visibility != GONE &&
                x >= v.left && x < v.right && y >= v.top - ecartV / 2f && y < v.bottom + ecartV / 2f
        }

    private fun terminerGlisser() {
        removeCallbacks(appuiLong)
        removeCallbacks(defilement)
        val vue = glisse ?: return
        glisse = null
        vue.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).alpha(1f).translationZ(0f)
            .setDuration(150).start()
        parent?.requestDisallowInterceptTouchEvent(false)
        invalidate()
    }

    // ------------------------------------------------------------------ Repères visuels

    private val cadre = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * densite
        pathEffect = DashPathEffect(floatArrayOf(6 * densite, 4 * densite), 0f)
        color = ContextCompat.getColor(context, fr.acrpal.core.ui.R.color.acrpal_jaune)
    }

    init {
        setWillNotDraw(false)
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!enEdition) return
        // Cadre pointillé autour de chaque champ déplaçable.
        val r = 6 * densite
        val m = 2 * densite
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            if (v.visibility == GONE || v === glisse) continue
            canvas.drawRoundRect(v.left - m, v.top - m, v.right + m, v.bottom + m, r, r, cadre)
        }
    }

    private companion object {
        const val TOLERANCE = 0.01f
    }
}
