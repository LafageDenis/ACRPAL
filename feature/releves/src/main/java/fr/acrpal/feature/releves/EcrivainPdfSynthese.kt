package fr.acrpal.feature.releves

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import fr.acrpal.core.export.BlocSynthese
import fr.acrpal.core.model.Horloge
import java.io.OutputStream

/**
 * Écrit la synthèse en PDF avec [PdfDocument], fourni par Android : aucune bibliothèque
 * tierce. Format A4 portrait (595 × 842 points PostScript).
 *
 * Mise en page : le logo et le titre, puis pour chaque bloc (site, date) un intertitre et un tableau
 * « Code | Nom vernaculaire | Baguages | Contrôles » terminé par une ligne de total. Si un
 * tableau ne tient pas sur la page, il continue sur la suivante avec son en-tête répété.
 */
object EcrivainPdfSynthese {

    // --- Géométrie (points) -------------------------------------------------------
    private const val LARGEUR = 595
    private const val HAUTEUR = 842
    private const val MARGE = 40f
    private const val LIGNE = 18f
    private const val BAS = HAUTEUR - MARGE
    private const val TAILLE_LOGO = 64f

    /** Bords gauches des colonnes ; les deux colonnes de nombres sont alignées à droite. */
    private const val X_CODE = MARGE + 4
    private const val X_NOM = MARGE + 90
    private const val X_BAGUAGES = LARGEUR - MARGE - 90   // bord droit de la colonne
    private const val X_CONTROLES = LARGEUR - MARGE - 4   // bord droit de la colonne
    private const val LARGEUR_NOM = X_BAGUAGES - 70 - X_NOM

    /** Pied de page, à gauche de chaque page (le numéro de page est à droite). */
    private const val CREDIT = "Réalisé avec ACRPAL, application développée par D. Lafage et R. Batard"

    private val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.BLACK }
    private val gras = Paint(texte).apply { typeface = Typeface.DEFAULT_BOLD }
    private val titre = Paint(gras).apply { textSize = 16f }
    private val intertitre = Paint(gras).apply { textSize = 12f }
    private val discret = Paint(texte).apply { textSize = 8f; color = Color.DKGRAY }
    private val trait = Paint().apply { color = Color.GRAY; strokeWidth = 0.5f }
    private val fondEntete = Paint().apply { color = Color.rgb(230, 236, 230) }
    private val lisse = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** [logo] : affiché en tête de la première page, à gauche du titre (facultatif). */
    fun ecrire(blocs: List<BlocSynthese>, sortie: OutputStream, logo: Bitmap? = null) {
        val doc = PdfDocument()
        val p = Pagineur(doc)
        val xTexte = if (logo != null) {
            p.canvas.drawBitmap(logo, null, RectF(MARGE, p.y, MARGE + TAILLE_LOGO, p.y + TAILLE_LOGO), lisse)
            MARGE + TAILLE_LOGO + 12f
        } else MARGE
        val haut = p.y + if (logo != null) (TAILLE_LOGO - 40f) / 2 else 0f
        p.canvas.drawText("Synthèse des captures", xTexte, haut + 16f, titre)
        p.canvas.drawText("Éditée le ${Horloge.isoVersAffichage(Horloge.aujourdhui())} — " +
            "${blocs.size} relevé(s) site/date", xTexte, haut + 36f, discret)
        p.y += if (logo != null) TAILLE_LOGO + 16f else 50f

        blocs.forEach { bloc ->
            // Intertitre + en-tête + au moins une ligne doivent tenir ensemble.
            p.assurer(LIGNE * 4)
            val intitule = "${bloc.site} — ${Horloge.isoVersAffichage(bloc.date)}"
            val protocoles = bloc.protocoles.joinToString(", ")
            p.canvas.drawText(intitule, MARGE, p.y + 12f, intertitre)
            p.canvas.drawText(protocoles, LARGEUR - MARGE - discret.measureText(protocoles), p.y + 12f, discret)
            p.y += LIGNE + 4f
            entete(p)
            // Tableau coupé par un saut de page : on rappelle son intitulé et son en-tête.
            val suite = {
                p.canvas.drawText("$intitule (suite)", MARGE, p.y + 12f, intertitre)
                p.y += LIGNE + 4f
                entete(p)
            }
            bloc.lignes.forEach { l ->
                if (p.assurer(LIGNE)) suite()
                ligne(p, l.code ?: "—", l.nomVern ?: if (l.code == null) "(espèce non renseignée)" else "",
                    l.baguages, l.controles, texte)
            }
            if (p.assurer(LIGNE)) suite()
            p.canvas.drawLine(MARGE, p.y, LARGEUR - MARGE, p.y, trait)
            ligne(p, "TOTAL", "", bloc.totalBaguages, bloc.totalControles, gras)
            p.y += LIGNE
        }
        if (blocs.isEmpty()) p.canvas.drawText("Aucun relevé pour la sélection.", MARGE, p.y + 12f, texte)

        p.terminer()
        doc.writeTo(sortie)
        doc.close()
    }

    private fun entete(p: Pagineur) {
        p.canvas.drawRect(MARGE, p.y, LARGEUR - MARGE, p.y + LIGNE, fondEntete)
        val base = p.y + 12.5f
        p.canvas.drawText("Code", X_CODE, base, gras)
        p.canvas.drawText("Nom vernaculaire", X_NOM, base, gras)
        droite(p, "Baguages", X_BAGUAGES, base, gras)
        droite(p, "Contrôles", X_CONTROLES, base, gras)
        p.y += LIGNE
    }

    private fun ligne(p: Pagineur, code: String, nom: String, b: Int, c: Int, style: Paint) {
        val base = p.y + 12.5f
        p.canvas.drawText(code, X_CODE, base, style)
        p.canvas.drawText(couper(nom, texte, LARGEUR_NOM), X_NOM, base, texte)
        droite(p, b.toString(), X_BAGUAGES, base, style)
        droite(p, c.toString(), X_CONTROLES, base, style)
        p.y += LIGNE
        p.canvas.drawLine(MARGE, p.y, LARGEUR - MARGE, p.y, trait)
    }

    private fun droite(p: Pagineur, s: String, xDroite: Float, base: Float, style: Paint) =
        p.canvas.drawText(s, xDroite - style.measureText(s), base, style)

    /** Tronque [s] avec « … » pour qu'il tienne dans [largeur]. */
    private fun couper(s: String, style: Paint, largeur: Float): String {
        if (style.measureText(s) <= largeur) return s
        val n = style.breakText(s, true, largeur - style.measureText("…"), null)
        return s.take(n).trimEnd() + "…"
    }

    /** Gère les pages : position verticale courante et saut de page. */
    private class Pagineur(private val doc: PdfDocument) {
        private var numero = 0
        private lateinit var page: PdfDocument.Page
        val canvas get() = page.canvas
        var y = MARGE

        init { nouvelle() }

        private fun nouvelle() {
            numero++
            page = doc.startPage(PdfDocument.PageInfo.Builder(LARGEUR, HAUTEUR, numero).create())
            y = MARGE
        }

        private fun fermer() {
            canvas.drawText(CREDIT, MARGE, HAUTEUR - 20f, discret)
            val n = "Page $numero"
            canvas.drawText(n, LARGEUR - MARGE - discret.measureText(n), HAUTEUR - 20f, discret)
            doc.finishPage(page)
        }

        /** Change de page s'il reste moins de [hauteur] ; renvoie vrai si la page a changé. */
        fun assurer(hauteur: Float): Boolean {
            if (y + hauteur <= BAS) return false
            fermer(); nouvelle()
            return true
        }

        fun terminer() = fermer()
    }
}
