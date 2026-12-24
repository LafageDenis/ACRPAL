package fr.acrpal.feature.saisie

import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import fr.acrpal.core.model.CodeLibelle
import fr.acrpal.core.model.ControleBiometrie
import fr.acrpal.core.model.Mesure
import fr.acrpal.core.model.NumerotationBague
import fr.acrpal.core.model.Oiseau
import fr.acrpal.core.model.Referentiels
import fr.acrpal.core.model.parCode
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
 *  - CENTRE (centre de baguage émetteur, code EURING à 3 lettres) : FRP par défaut,
 *    suggestions de Referentiels.CENTRES, code hors liste accepté ;
 *  - BAGUE (texte, lettres permises) pré-remplie (dernière bague posée du relevé « + 1 »)
 *    si ACTION = B, vide si ACTION = C ; en baguage, si la bague proposée est effacée,
 *    suites des autres séries posées dans le relevé (cf. NumerotationBague) ;
 *  - ESPECE : suggestions dès la 1re lettre ; code valide → texte en gras + nom
 *    scientifique (lb_nom) affiché sous le champ ;
 *  - LP / LT / MA : 1 décimale maximum ; popup « Valeur extrême » si la valeur sort de la
 *    fourchette Min – Max de l'espèce (assets/biometrie.csv ; espèce absente = pas de contrôle) ;
 *  - COND REPR / CIRC REPR visibles uniquement si ACTION = C ou R ;
 *  - ACTION = R (reprise d'un oiseau mort, guide CRBPO § 2.27.2) : bague virtuelle
 *    « O » + bague qui aurait été posée, COND REPR = 8, CIRC REPR = 08, ES = MORT ;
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

    /** Action affichée avant le dernier changement (pour défaire les valeurs d'une reprise R). */
    private var actionPrecedente: String? = null

    /**
     * État lu par le filtre des suggestions de bagues, sur un fil d'arrière-plan : copié
     * ici (sur le fil principal) plutôt que lu dans les vues.
     */
    @Volatile private var controle = false

    /** Baguage : numéros suivants des AUTRES séries de bagues posées dans le relevé. */
    @Volatile private var autresSeries: List<NumerotationBague.SuiteSerie> = emptyList()

    /**
     * Valeurs extrêmes déjà signalées (mesure → « espèce|valeur ») : la même valeur pour la
     * même espèce ne déclenche pas une 2e alerte (sortie du champ puis validation).
     */
    private val signalees = mutableMapOf<Mesure, String>()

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
        mesures().forEach { (mesure, champ) ->
            champ.filters = arrayOf(FiltreDecimal(1))
            champ.surChangement { verifierValeursExtremes() }
            // Popup « Valeur extrême » à la sortie du champ.
            champ.setOnFocusChangeListener { _, focus ->
                if (!focus && isResumed) valeursExtremesNonSignalees().filter { it.first == mesure }
                    .takeIf { it.isNotEmpty() }?.let { alerterValeursExtremes(it, avantEnregistrement = false) }
            }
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

        configurerCentre()
        configurerBague()
        b.btnValider.setOnClickListener { valider() }
    }

    /**
     * BAGUE, en baguage : plusieurs séries (tailles de bague selon les espèces) coexistent
     * dans un relevé. Si l'utilisateur efface la bague proposée, il change de série : un
     * menu déroulant propose, pendant la frappe, le numéro suivant de chacune des autres
     * séries déjà posées dans le relevé. Un début de saisie absent de ces séries (nouvelle
     * série) → aucune suggestion. En contrôle, aucune suggestion.
     */
    private fun configurerBague() {
        val adaptateur = SuggestionsAdapter { saisie ->
            if (controle) emptyList()
            else NumerotationBague.filtrerSuites(autresSeries, saisie).map {
                LigneSuggestion(it.suivante, "après ${it.derniere}" + (it.espece?.let { e -> " • $e" } ?: ""))
            }
        }
        b.etBague.setAdapter(adaptateur)
        val proposerSiVide = {
            if (b.etBague.text.isNullOrEmpty()) adaptateur.filter.filter("", b.etBague)
        }
        b.etBague.setOnClickListener { proposerSiVide() }
        b.etBague.setOnFocusChangeListener { _, focus -> if (focus) proposerSiVide() }
    }

    /**
     * CENTRE : code EURING du centre émetteur de la bague (FRP par défaut). Saisie libre en
     * majuscules avec suggestions (code + pays et ville, filtrées sur le code ou le nom).
     * Un appui sur le champ affiche toute la liste. Le libellé n'est pas répété sous le
     * champ (trop étroit) : seul un code hors liste est signalé.
     */
    private fun configurerCentre() {
        val adaptateur = SuggestionsAdapter { saisie ->
            Referentiels.filtrerCentres(saisie).map { LigneSuggestion(it.code, it.libelle) }
        }
        // Majuscules forcées (certains claviers ignorent textCapCharacters) ; 3 lettres au plus.
        b.etCentre.filters = arrayOf(InputFilter.AllCaps(), InputFilter.LengthFilter(3))
        b.etCentre.setAdapter(adaptateur)
        val proposerTout = { adaptateur.filter.filter("", b.etCentre) }
        b.etCentre.setOnClickListener { proposerTout() }
        b.etCentre.setOnFocusChangeListener { _, focus -> if (focus) proposerTout() }
        b.etCentre.surChangement { majCentre() }
    }

    /** Signale un code à 3 lettres hors liste ; efface l'erreur dès que le code change. */
    private fun majCentre() {
        val code = b.etCentre.text?.toString()?.trim()?.uppercase().orEmpty()
        b.tilCentre.error = null
        b.tilCentre.helperText =
            if (Referentiels.codeCentreValide(code) && Referentiels.CENTRES.parCode(code) == null) "Hors liste" else null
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

        bagueProposee = NumerotationBague.proposer(Referentiels.ACTION_BAGUAGE, ctx.precedents)
        autresSeries = NumerotationBague.suitesDesSeries(ctx.precedents, sauf = bagueProposee)

        // Le formulaire n'est rempli qu'une fois (pas d'écrasement d'une saisie en cours).
        if (!vm.aRemplir) return
        vm.aRemplir = false

        val o = ctx.existant
        if (o == null) {
            // Nouvel oiseau : valeurs par défaut.
            b.acAction.choisir(Referentiels.ACTION_BAGUAGE)
            appliquerAction(Referentiels.ACTION_BAGUAGE, depuisUtilisateur = false)
            b.etCentre.setText(Referentiels.CENTRE_DEFAUT, false)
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
            b.etCentre.setText(o.centre ?: Referentiels.CENTRE_DEFAUT, false)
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
     * Effets d'un changement d'ACTION. Les valeurs ne sont remplacées que si l'utilisateur
     * change lui-même l'action (un oiseau déjà enregistré garde les siennes) ; une bague
     * tapée à la main n'est jamais effacée.
     *  - B : masque COND/CIRC REPR (et les vide), propose la bague suivante ;
     *  - C : affiche COND/CIRC REPR (8 et 20 par défaut s'ils sont vides), vide la bague
     *    proposée ;
     *  - R (oiseau mort) : bague virtuelle « O » + bague qui aurait été posée (cas d'un oiseau
     *    sans bague ; pour un oiseau déjà bagué, taper sa bague), COND REPR = 8 (toujours
     *    8 d'après le guide), CIRC REPR = 08 par défaut, ES = MORT.
     * Quitter R remet ES à 0 si elle valait MORT.
     */
    private fun appliquerAction(action: String, depuisUtilisateur: Boolean) {
        val reprise = Referentiels.avecReprise(action)
        // Pas de suggestions de bagues hors baguage.
        this.controle = action != Referentiels.ACTION_BAGUAGE
        b.groupeReprise.visibility = if (reprise) View.VISIBLE else View.GONE
        val bagueActuelle = b.etBague.text?.toString().orEmpty()
        val virtuelle = NumerotationBague.virtuelle(bagueProposee)
        val bagueAuto = bagueActuelle.isEmpty() || bagueActuelle == bagueProposee || bagueActuelle == virtuelle
        val precedente = actionPrecedente
        actionPrecedente = action

        when (action) {
            Referentiels.ACTION_CONTROLE -> {
                if (depuisUtilisateur) {
                    if (b.acCondRepr.codeChoisi == null) b.acCondRepr.choisir(Referentiels.COND_REPR_DEFAUT)
                    val circ = b.acCircRepr.codeChoisi
                    if (circ == null || (precedente == Referentiels.ACTION_REPRISE && circ == Referentiels.CIRC_REPR_DEFAUT_MORT)) {
                        b.acCircRepr.choisir(Referentiels.CIRC_REPR_DEFAUT)
                    }
                }
                if (bagueAuto) b.etBague.setText("", false)
            }
            Referentiels.ACTION_REPRISE -> {
                if (depuisUtilisateur) {
                    b.acCondRepr.choisir(Referentiels.COND_REPR_DEFAUT)
                    val circ = b.acCircRepr.codeChoisi
                    if (circ == null || circ == Referentiels.CIRC_REPR_DEFAUT) b.acCircRepr.choisir(Referentiels.CIRC_REPR_DEFAUT_MORT)
                    b.acEs.choisir(Referentiels.ES_MORT)
                }
                if (bagueAuto && (depuisUtilisateur || bagueActuelle.isEmpty())) b.etBague.setText(virtuelle.orEmpty(), false)
            }
            else -> {
                if (depuisUtilisateur) {
                    b.acCondRepr.choisir(null)
                    b.acCircRepr.choisir(null)
                }
                if (bagueAuto) b.etBague.setText(bagueProposee.orEmpty(), false)
            }
        }
        if (depuisUtilisateur && precedente == Referentiels.ACTION_REPRISE && action != Referentiels.ACTION_REPRISE &&
            b.acEs.codeChoisi == Referentiels.ES_MORT
        ) b.acEs.choisir(Referentiels.ES_DEFAUT)
    }

    /** Code valide → gras + lb_nom sous le champ ; sinon texte normal. */
    private fun majEspece() {
        val espece = vm.especes.parCode(b.acEspece.text?.toString())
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

    // ------------------------------------------------------------------ Valeurs extrêmes

    private fun mesures(): List<Pair<Mesure, TextInputEditText>> =
        listOf(Mesure.LP to b.etLp, Mesure.LT to b.etLt, Mesure.MA to b.etMa)

    private fun til(mesure: Mesure): TextInputLayout = when (mesure) {
        Mesure.LP -> b.tilLp
        Mesure.LT -> b.tilLt
        Mesure.MA -> b.tilMa
    }

    /**
     * Repère sous le champ (« Valeur extrême ») tant que LP, LT ou MA sort de la fourchette
     * de l'espèce. Non bloquant ; aucune fourchette connue pour l'espèce = aucun contrôle.
     */
    private fun verifierValeursExtremes() {
        val limites = vm.especes.parCode(b.acEspece.text?.toString())?.limites
        mesures().forEach { (mesure, champ) ->
            til(mesure).helperText = if (ControleBiometrie.estExtreme(mesure, champ.valeurDecimale(), limites)) {
                ControleBiometrie.MESSAGE_VALEUR_EXTREME
            } else null
        }
    }

    /** Valeurs extrêmes pas encore signalées : (mesure, clé « espèce|valeur », explication). */
    private fun valeursExtremesNonSignalees(): List<Triple<Mesure, String, String>> {
        val espece = vm.especes.parCode(b.acEspece.text?.toString()) ?: return emptyList()
        val limites = espece.limites ?: return emptyList()
        return mesures().mapNotNull { (mesure, champ) ->
            val v = champ.valeurDecimale() ?: return@mapNotNull null
            val cle = "${espece.code}|$v"
            if (!ControleBiometrie.estExtreme(mesure, v, limites) || signalees[mesure] == cle) null
            else Triple(mesure, cle, ControleBiometrie.explication(mesure, v, limites))
        }
    }

    /**
     * Popup « Valeur extrême ». Avant l'enregistrement, l'utilisateur peut corriger ou
     * enregistrer quand même (la valeur peut être juste : oiseau hors norme).
     */
    private fun alerterValeursExtremes(
        extremes: List<Triple<Mesure, String, String>>,
        avantEnregistrement: Boolean,
    ) {
        extremes.forEach { (mesure, cle, _) -> signalees[mesure] = cle }
        val nomEspece = vm.especes.parCode(b.acEspece.text?.toString())?.let { it.nomVern.ifEmpty { it.lbNom } }
        val message = extremes.joinToString("\n") { it.third } +
            (nomEspece?.let { "\n\nEspèce : $it" } ?: "") +
            "\n\nVérifiez la mesure."
        val corriger = {
            val champ = mesures().first { it.first == extremes.first().first }.second
            champ.requestFocus()
            champ.selectAll()
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(ControleBiometrie.MESSAGE_VALEUR_EXTREME)
            .setMessage(message)
            .setNegativeButton("Corriger") { _, _ -> corriger() }
            .apply {
                if (avantEnregistrement) setPositiveButton("Enregistrer") { _, _ -> valider() }
                else setPositiveButton("OK", null)
            }
            .show()
    }

    // ------------------------------------------------------------------ Validation

    private fun valider() {
        val ctx = vm.contexte.value ?: return
        val action = b.acAction.codeChoisi
        val age = b.acAge.codeChoisi
        val especeTexte = b.acEspece.text?.toString()?.trim()?.uppercase().orEmpty()
        // Bague : texte libre, en majuscules, espaces retirés.
        val bague = b.etBague.text?.toString()?.trim()?.uppercase()?.replace(" ", "").orEmpty()
        val centre = b.etCentre.text?.toString()?.trim()?.uppercase().orEmpty()

        // Contrôles bloquants.
        b.tilAction.error = if (action == null) "Obligatoire" else null
        b.tilAge.error = if (age == null) "Obligatoire" else null
        b.tilEspece.error = if (especeTexte.isNotEmpty() && vm.especes.parCode(especeTexte) == null) {
            "Code espèce inconnu"
        } else null
        b.tilCentre.error = if (centre.isNotEmpty() && !Referentiels.codeCentreValide(centre)) "3 lettres" else null
        val erreur = listOf(b.tilAction, b.tilCentre, b.tilAge, b.tilEspece).firstOrNull { it.error != null }
        if (erreur != null || action == null || age == null) {
            erreur?.let { b.scroll.smoothScrollTo(0, it.top) }
            return
        }

        // Contrôle non bloquant : valeurs extrêmes pas encore signalées (ex. espèce changée
        // après la saisie des mesures, ou appui sur Valider sans quitter le champ).
        valeursExtremesNonSignalees().takeIf { it.isNotEmpty() }?.let {
            alerterValeursExtremes(it, avantEnregistrement = true)
            return
        }

        val reprise = Referentiels.avecReprise(action)
        val oiseau = Oiseau(
            id = ctx.existant?.id ?: 0,
            releveId = releveId,
            heure = ctx.heure,
            latitude = ctx.latitude,
            longitude = ctx.longitude,
            action = action,
            // Le centre n'a de sens qu'avec une bague.
            centre = if (bague.isEmpty()) null else centre.ifEmpty { null },
            bague = bague.ifEmpty { null },
            espece = especeTexte.ifEmpty { null },
            sexe = b.acSexe.codeChoisi,
            age = age,
            lp = b.etLp.valeurDecimale(),
            lt = b.etLt.valeurDecimale(),
            ma = b.etMa.valeurDecimale(),
            ad = b.acAd.codeChoisi,
            bg = b.acBg.codeChoisi,
            condRepr = if (reprise) b.acCondRepr.codeChoisi else null,
            circRepr = if (reprise) b.acCircRepr.codeChoisi else null,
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
