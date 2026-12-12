package fr.acrpal.feature.saisie

import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import fr.acrpal.core.model.CodeLibelle
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.model.ControleBiometrie
import fr.acrpal.core.model.Mesure
import fr.acrpal.core.model.NumerotationBague
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Referentiels
import fr.acrpal.core.model.SuggestionBagues
import fr.acrpal.core.ui.Dialogues
import fr.acrpal.core.ui.FiltreDecimal
import fr.acrpal.core.ui.choisir
import fr.acrpal.core.ui.codeChoisi
import fr.acrpal.core.ui.configurerCodes
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.enTexte1Decimale
import fr.acrpal.core.ui.masquerClavier
import fr.acrpal.core.ui.navigateur
import fr.acrpal.core.ui.surChangement
import fr.acrpal.core.ui.valeurDecimale
import fr.acrpal.feature.saisie.databinding.FragmentSaisieOiseauBinding
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Formulaire de saisie (ou de modification) d'un oiseau capturé.
 *
 * Règles principales (cf. cahier des charges) :
 *  - ACTION (B/C) et AGE obligatoires ;
 *  - BAGUE (texte, lettres permises) pré-remplie (dernière bague posée « + 1 », dans le
 *    relevé ou, pour le 1er oiseau, lors des relevés précédents) si ACTION = B, vide si ACTION = C ; en contrôle, suggestions des bagues posées sur le
 *    site (sur la même espèce si elle est saisie), cf. SuggestionBagues ; en baguage, si
 *    la bague proposée est effacée, suites des autres séries posées dans le relevé ;
 *  - ESPECE : suggestions dès la 1re lettre ; code valide → texte en gras + nom
 *    scientifique (lb_nom) affiché sous le champ ;
 *  - LP / LT / MA : 1 décimale maximum ; contrôle des valeurs extrêmes préparé (v2) ;
 *  - COND REPR / CIRC REPR visibles uniquement si ACTION = C ;
 *  - PC / PI : coché = 1, sinon 0 ;
 *  - HEURE / LAT / LON : relevées automatiquement à l'appui sur « + ».
 */
class SaisieOiseauFragment : Fragment() {

    private var _b: FragmentSaisieOiseauBinding? = null
    private val b get() = _b!!
    private val vm: SaisieOiseauViewModel by viewModels()

    private val releveId get() = requireArguments().getLong(ARG_RELEVE)
    private val oiseauId get() = requireArguments().getLong(ARG_OISEAU)

    /** Code de bague proposé automatiquement (pour savoir s'il faut l'effacer en passant à C). */
    private var bagueProposee: String? = null

    /**
     * État lu par le filtre des suggestions de bagues, sur un fil d'arrière-plan : copié
     * ici (sur le fil principal) plutôt que lu dans les vues.
     */
    @Volatile private var controle = false
    @Volatile private var especeValide: String? = null

    /** Baguage : numéros suivants des AUTRES séries de bagues posées dans le relevé. */
    @Volatile private var autresSeries: List<NumerotationBague.SuiteSerie> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentSaisieOiseauBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        definirTitre(if (oiseauId == 0L) "Nouvel oiseau" else "Modifier l'oiseau")
        configurerChamps()
        confirmerAbandon()

        vm.charger(releveId, oiseauId)
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = vm.contexte.filterNotNull().first()
            remplir(ctx)
        }
    }

    // ------------------------------------------------------------------ Configuration

    private fun configurerChamps() {
        // ACTION : obligatoire, pas d'entrée vide.
        b.acAction.configurerCodes(Referentiels.ACTIONS, facultatif = false) { action ->
            appliquerAction(action, depuisUtilisateur = true)
        }
        b.acSexe.configurerCodes(Referentiels.SEXES)
        configurerAges(vm.ages)
        b.acAd.configurerCodes(Referentiels.ADIPOSITE)
        b.acCondRepr.configurerCodes(Referentiels.COND_REPR)
        b.acCircRepr.configurerCodes(Referentiels.CIRC_REPR)
        b.acEs.configurerCodes(Referentiels.ETAT_SANTE)
        b.acMu.configurerCodes(Referentiels.MUE)
        b.acNf.configurerCodes(Referentiels.NF)

        // Mesures : 1 chiffre après la virgule au maximum.
        listOf(b.etLp, b.etLt, b.etMa).forEach { champ ->
            champ.filters = arrayOf(FiltreDecimal(1))
            champ.surChangement { verifierValeursExtremes() }
        }

        // ESPECE : suggestions + mise en gras et nom scientifique si le code est valide.
        val adaptateurEspeces = EspecesAdapter(vm.especes, vm.filtreEspeces) { vm.captures }
        b.acEspece.setAdapter(adaptateurEspeces)
        b.acEspece.surChangement { majEspece() }
        // Champ vide : un appui affiche directement les 10 espèces les plus capturées.
        // (ChampSuggestions accepte un champ vide : le composant affiche alors lui-même la liste.)
        val proposerFavorites = {
            if (b.acEspece.text.isNullOrEmpty()) adaptateurEspeces.filter.filter("", b.acEspece)
        }
        b.acEspece.setOnClickListener { proposerFavorites() }
        b.acEspece.setOnFocusChangeListener { _, focus -> if (focus) proposerFavorites() }

        configurerBague()
        b.btnValider.setOnClickListener { valider() }
    }

    /**
     * BAGUE : menu déroulant pendant la frappe (champ vide : un appui l'affiche aussi).
     *  - Contrôle : bagues posées sur le site (sur l'espèce saisie, le cas échéant).
     *    Choisir une bague dont l'espèce est connue remplit ESPECE si elle est vide.
     *  - Baguage : plusieurs séries (tailles) coexistent dans un relevé. Si l'utilisateur
     *    efface la bague proposée, il change de série : on propose le numéro suivant de
     *    chacune des autres séries déjà posées dans le relevé. Un début de saisie absent
     *    de ces séries (nouvelle série) → aucune suggestion.
     */
    private fun configurerBague() {
        val adaptateur = BaguesAdapter { saisie ->
            if (controle) {
                SuggestionBagues.suggerer(vm.baguesPosees, saisie, especeValide).map {
                    LigneBague(it.bague, "${it.espece ?: "espèce ?"} • ${Horloge.isoVersAffichage(it.date)}", it.espece)
                }
            } else {
                NumerotationBague.filtrerSuites(autresSeries, saisie).map {
                    LigneBague(it.suivante, "après ${it.derniere}" + (it.espece?.let { e -> " • $e" } ?: ""))
                }
            }
        }
        b.etBague.setAdapter(adaptateur)
        val proposerSiVide = {
            if (b.etBague.text.isNullOrEmpty()) adaptateur.filter.filter("", b.etBague)
        }
        b.etBague.setOnClickListener { proposerSiVide() }
        b.etBague.setOnFocusChangeListener { _, focus -> if (focus) proposerSiVide() }
        b.etBague.setOnItemClickListener { _, _, position, _ ->
            val espece = adaptateur.getItem(position).espece
            if (b.acEspece.text.isNullOrBlank() && espece != null) {
                b.acEspece.setText(espece, false)
                majEspece()
            }
        }
    }

    /** AGE (obligatoire) : les 6 âges les plus saisis en tête, cf. ClassementAges. */
    private fun configurerAges(ages: List<CodeLibelle>) {
        b.acAge.configurerCodes(ages, facultatif = false) { b.tilAge.error = null }
    }

    /** Demande confirmation avant de quitter le formulaire sans valider. */
    private fun confirmerAbandon() {
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    Dialogues.confirmer(
                        requireContext(), "Abandonner la saisie ?",
                        "Les informations de cet oiseau ne seront pas enregistrées.", "Abandonner"
                    ) {
                        isEnabled = false
                        navigateur.retour()
                    }
                }
            })
    }

    // ------------------------------------------------------------------ Remplissage

    private fun remplir(ctx: ContexteSaisie) {
        // Données automatiques.
        val pos = if (ctx.latitude != null && ctx.longitude != null) {
            String.format(Locale.ROOT, "%.6f, %.6f", ctx.latitude, ctx.longitude)
        } else {
            "position indisponible"
        }
        b.tvAuto.text = "Heure ${ctx.heure ?: "?"}  •  $pos"

        // AGE : menu réordonné maintenant que les fréquences de saisie sont connues.
        configurerAges(vm.ages)

        // BG : initiales des bagueurs du relevé.
        val initiales = ctx.releve.bagueurs.map { it.initiales }.distinct()
        b.acBg.configurerCodes(initiales.map { CodeLibelle(it) })

        bagueProposee = NumerotationBague.proposer(
            Referentiels.ACTION_BAGUAGE, ctx.precedents, ctx.derniereBagueAilleurs
        )
        autresSeries = NumerotationBague.suitesDesSeries(ctx.precedents, sauf = bagueProposee)

        // Le formulaire n'est rempli qu'une fois (pas d'écrasement d'une saisie en cours).
        if (!vm.aRemplir) return
        vm.aRemplir = false

        val o = ctx.existant
        if (o == null) {
            // Nouvel oiseau : valeurs par défaut.
            b.acAction.choisir(Referentiels.ACTION_BAGUAGE)
            appliquerAction(Referentiels.ACTION_BAGUAGE, depuisUtilisateur = false)
            // BG par défaut : celui de l'oiseau précédent, sinon le premier bagueur.
            val bgPrecedent = ctx.precedents.lastOrNull()?.bg?.takeIf { it in initiales }
            b.acBg.choisir(bgPrecedent ?: initiales.firstOrNull())
            // Valeurs par défaut demandées : SEXE = ? (inconnu), AGE = VOL (volant),
            // AD = 1 (pas de graisse), ES = 0 (bonne santé), MU = 0 (pas de mue active).
            b.acSexe.choisir(Referentiels.SEXE_DEFAUT)
            b.acAge.choisir(Referentiels.AGE_DEFAUT)
            b.acAd.choisir(Referentiels.AD_DEFAUT)
            b.acEs.choisir(Referentiels.ES_DEFAUT)
            b.acMu.choisir(Referentiels.MU_DEFAUT)
        } else {
            b.acAction.choisir(o.action)
            appliquerAction(o.action, depuisUtilisateur = false)
            b.etBague.setText(o.bague.orEmpty(), false)
            b.acEspece.setText(o.espece.orEmpty(), false)
            b.acSexe.choisir(o.sexe)
            b.acAge.choisir(o.age)
            b.etLp.setText(o.lp?.enTexte1Decimale().orEmpty())
            b.etLt.setText(o.lt?.enTexte1Decimale().orEmpty())
            b.etMa.setText(o.ma?.enTexte1Decimale().orEmpty())
            b.acAd.choisir(o.ad)
            b.acBg.choisir(o.bg)
            b.acCondRepr.choisir(o.condRepr)
            b.acCircRepr.choisir(o.circRepr)
            b.rbPc.isChecked = o.pc
            b.rbPi.isChecked = o.pi
            b.acEs.choisir(o.es)
            b.acMu.choisir(o.mu)
            b.acNf.choisir(o.nf?.toString())
            b.etMemo.setText(o.memo.orEmpty())
        }
        majEspece()
    }

    /**
     * Effets d'un changement d'ACTION :
     *  - C : affiche COND/CIRC REPR et vide la bague si elle avait été proposée automatiquement ;
     *  - B : masque COND/CIRC REPR (et les vide) et propose la bague suivante si le champ est vide.
     */
    private fun appliquerAction(action: String, depuisUtilisateur: Boolean) {
        val controle = action == Referentiels.ACTION_CONTROLE
        this.controle = controle
        b.groupeReprise.visibility = if (controle) View.VISIBLE else View.GONE
        val bagueActuelle = b.etBague.text?.toString().orEmpty()
        if (controle) {
            if (bagueActuelle.isEmpty() || bagueActuelle == bagueProposee) {
                b.etBague.setText("", false)
            }
        } else {
            if (depuisUtilisateur) {
                b.acCondRepr.choisir(null)
                b.acCircRepr.choisir(null)
            }
            if (bagueActuelle.isEmpty()) b.etBague.setText(bagueProposee.orEmpty(), false)
        }
    }

    /** Code valide → gras + lb_nom sous le champ ; sinon texte normal. */
    private fun majEspece() {
        val espece = vm.especes.parCode(b.acEspece.text?.toString())
        especeValide = espece?.code
        b.tilEspece.error = null
        if (espece != null) {
            b.acEspece.setTypeface(null, Typeface.BOLD)
            b.tilEspece.helperText = SpannableString(espece.lbNom).apply {
                setSpan(StyleSpan(Typeface.ITALIC), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        } else {
            b.acEspece.setTypeface(null, Typeface.NORMAL)
            b.tilEspece.helperText = null
        }
        verifierValeursExtremes()
    }

    /**
     * Version 2 : avertit (sans bloquer) si LP, LT ou MA sortent des bornes de l'espèce.
     * Inactif tant que Fonctionnalites.CONTROLE_VALEURS_EXTREMES = false.
     */
    private fun verifierValeursExtremes() {
        val limites = vm.especes.parCode(b.acEspece.text?.toString())?.limites
        fun controler(til: TextInputLayout, champ: TextInputEditText, mesure: Mesure) {
            til.helperText = if (ControleBiometrie.estExtreme(mesure, champ.valeurDecimale(), limites)) {
                ControleBiometrie.MESSAGE_VALEUR_EXTREME
            } else null
        }
        controler(b.tilLp, b.etLp, Mesure.LP)
        controler(b.tilLt, b.etLt, Mesure.LT)
        controler(b.tilMa, b.etMa, Mesure.MA)
    }

    // ------------------------------------------------------------------ Validation

    private fun valider() {
        val ctx = vm.contexte.value ?: return
        val action = b.acAction.codeChoisi
        val age = b.acAge.codeChoisi
        val especeTexte = b.acEspece.text?.toString()?.trim()?.uppercase().orEmpty()
        // Bague : texte libre, en majuscules, espaces retirés.
        val bague = b.etBague.text?.toString()?.trim()?.uppercase()?.replace(" ", "").orEmpty()

        // Contrôles bloquants.
        b.tilAction.error = if (action == null) "Obligatoire" else null
        b.tilAge.error = if (age == null) "Obligatoire" else null
        b.tilEspece.error = if (especeTexte.isNotEmpty() && vm.especes.parCode(especeTexte) == null) {
            "Code espèce inconnu"
        } else null
        val erreur = listOf(b.tilAction, b.tilAge, b.tilEspece).firstOrNull { it.error != null }
        if (erreur != null || action == null || age == null) {
            erreur?.let { b.scroll.smoothScrollTo(0, it.top) }
            return
        }

        val controle = action == Referentiels.ACTION_CONTROLE
        val oiseau = Oiseau(
            id = ctx.existant?.id ?: 0,
            releveId = releveId,
            heure = ctx.heure,
            latitude = ctx.latitude,
            longitude = ctx.longitude,
            action = action,
            bague = bague.ifEmpty { null },
            espece = especeTexte.ifEmpty { null },
            sexe = b.acSexe.codeChoisi,
            age = age,
            lp = b.etLp.valeurDecimale(),
            lt = b.etLt.valeurDecimale(),
            ma = b.etMa.valeurDecimale(),
            ad = b.acAd.codeChoisi,
            bg = b.acBg.codeChoisi,
            condRepr = if (controle) b.acCondRepr.codeChoisi else null,
            circRepr = if (controle) b.acCircRepr.codeChoisi else null,
            pc = b.rbPc.isChecked,
            pi = b.rbPi.isChecked,
            es = b.acEs.codeChoisi,
            mu = b.acMu.codeChoisi,
            nf = b.acNf.codeChoisi?.toIntOrNull(),
            memo = b.etMemo.text?.toString()?.trim()?.ifEmpty { null },
        )
        b.root.masquerClavier()
        b.btnValider.isEnabled = false // évite un double enregistrement
        vm.enregistrer(oiseau) { navigateur.retour() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    companion object {
        private const val ARG_RELEVE = "releve_id"
        private const val ARG_OISEAU = "oiseau_id"

        /** @param oiseauId 0 pour un nouvel oiseau. */
        fun nouveau(releveId: Long, oiseauId: Long = 0) = SaisieOiseauFragment().apply {
            arguments = bundleOf(ARG_RELEVE to releveId, ARG_OISEAU to oiseauId)
        }
    }
}
