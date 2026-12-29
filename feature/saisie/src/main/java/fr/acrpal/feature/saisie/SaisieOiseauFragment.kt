package fr.acrpal.feature.saisie

import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.os.bundleOf
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import fr.acrpal.core.model.ChampSaisie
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
import fr.acrpal.core.ui.enTexte1Decimale
import fr.acrpal.core.ui.masquerClavier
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
 *  - COND REPR / CIRC REPR visibles uniquement si ACTION = C ou R (et non masqués) ;
 *  - ACTION = R (reprise d'un oiseau mort, guide CRBPO § 2.27.2) : bague virtuelle
 *    « O » + bague qui aurait été posée, COND REPR = 8, CIRC REPR = 08, ES = MORT ;
 *  - PC / PI : coché = 1, sinon 0 ;
 *  - HEURE / LAT / LON : relevées automatiquement à l'appui sur « + ».
 *
 * Saisie de plusieurs oiseaux en parallèle : ce formulaire est une page de
 * [SaisieOiseauxFragment] (un formulaire par oiseau en cours). Il affiche un oiseau en cours
 * (brouillon, cf. Brouillon) : ses valeurs sont enregistrées en base à chaque changement de
 * champ et quand l'écran passe en arrière-plan ; la bague proposée est celle réservée à
 * l'ouverture de l'oiseau. « Valider » enregistre l'oiseau, « ✕ Abandonner » le supprime ;
 * dans les deux cas, la page se ferme.
 *
 * Disposition personnalisable :
 *  - certains champs peuvent être masqués (Paramètres > Choix des champs ; ACTION, CENTRE,
 *    BAGUE, ESPECE, SEXE et AGE restent toujours affichés). Pour un nouvel oiseau, un champ
 *    masqué reste vide (pas de valeur par défaut : AD, ES, MU) ; les valeurs automatiques
 *    (MANIPULATEUR, COND / CIRC REPR, ES = MORT d'une reprise R) sont conservées. Un oiseau
 *    modifié garde toutes ses valeurs ;
 *  - bouton « Personnaliser » (en haut à droite) : appui long + glisser pour déplacer un
 *    champ, puis menu « Enregistrer » (ordre conservé pour les sessions suivantes),
 *    « Annuler » ou « Défaut » (ordre d'origine).
 */
class SaisieOiseauFragment : Fragment() {

    private var _b: FragmentSaisieOiseauBinding? = null
    private val b get() = _b!!
    private val vm: SaisieOiseauViewModel by viewModels()

    private val brouillonId get() = requireArguments().getLong(ARG_BROUILLON)

    /** Écran qui contient les formulaires des oiseaux en cours. */
    private val hote get() = parentFragment as? HoteSaisie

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

    /** Champs facultatifs masqués dans les Paramètres. */
    private var masques: Set<ChampSaisie> = emptySet()

    private val enPersonnalisation get() = vm.ordreEnCours != null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentSaisieOiseauBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        configurerChamps()
        configurerGrille()
        configurerRetour()
        b.btnAbandonner.setOnClickListener { abandonner() }

        vm.charger(brouillonId)
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = vm.contexte.filterNotNull().first()
            remplir(ctx)
            majEtiquette()
        }

        // Brouillon enregistré dès qu'on quitte un champ de ce formulaire (sur tablette, on
        // passe d'un oiseau à l'autre sans que la page change d'état).
        val surFocus = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { ancien, _ ->
            if (ancien != null && _b != null && estDansFormulaire(ancien)) sauverBrouillon()
        }
        view.viewTreeObserver.addOnGlobalFocusChangeListener(surFocus)
        // … et peu après chaque frappe (batterie vide, application tuée en pleine saisie).
        champsTexte(b.grille).forEach { it.surChangement { planifierSauvegarde() } }
        viewLifecycleOwner.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnGlobalFocusChangeListener(surFocus)
            }
        })
    }

    private val sauvegardeDifferee = Runnable { sauverBrouillon() }

    /** Enregistre le brouillon 1 s après la dernière frappe. */
    private fun planifierSauvegarde() {
        val racine = _b?.root ?: return
        racine.removeCallbacks(sauvegardeDifferee)
        racine.postDelayed(sauvegardeDifferee, 1000)
    }

    private fun champsTexte(v: View): List<android.widget.EditText> = when (v) {
        is android.widget.EditText -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { champsTexte(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun estDansFormulaire(v: View): Boolean {
        var p: android.view.ViewParent? = v.parent
        while (p != null) {
            if (p === b.root) return true
            p = p.parent
        }
        return false
    }

    /** Page qui n'est plus au premier plan, application en arrière-plan : brouillon enregistré. */
    override fun onPause() {
        super.onPause()
        sauverBrouillon()
    }

    override fun onStop() {
        super.onStop()
        sauverBrouillon()
    }

    // ------------------------------------------------------------------ Configuration

    private fun configurerChamps() {
        // ACTION : obligatoire, pas d'entrée vide.
        b.acAction.configurerCodes(Referentiels.ACTIONS, facultatif = false) { action ->
            appliquerAction(action, depuisUtilisateur = true)
            majEtiquette()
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
        b.acEspece.surChangement { majEspece(); majEtiquette() }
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
        b.etBague.surChangement { majEtiquette() }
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

    /**
     * Retour pendant la personnalisation : l'annule. Sinon, c'est l'écran des oiseaux en
     * cours qui gère le retour (cf. SaisieOiseauxFragment).
     */
    private val retourPersonnalisation = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = annulerPersonnalisation()
    }

    private fun configurerRetour() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, retourPersonnalisation)
    }

    /** « ✕ Abandonner » : cet oiseau n'est pas enregistré (les autres oiseaux en cours restent). */
    private fun abandonner() {
        val modification = vm.contexte.value?.existant != null
        Dialogues.confirmer(
            requireContext(),
            if (modification) "Abandonner les modifications ?" else "Abandonner cet oiseau ?",
            if (modification) "L'oiseau garde les valeurs enregistrées auparavant."
            else "Les informations de cet oiseau ne seront pas enregistrées.",
            "Abandonner"
        ) {
            b.root.masquerClavier()
            vm.abandonner { hote?.oiseauTermine(brouillonId, null) }
        }
    }

    // ------------------------------------------------------------------ Disposition des champs

    private fun vue(champ: ChampSaisie): View = when (champ) {
        ChampSaisie.ACTION -> b.tilAction
        ChampSaisie.CENTRE -> b.tilCentre
        ChampSaisie.BAGUE -> b.tilBague
        ChampSaisie.ESPECE -> b.tilEspece
        ChampSaisie.SEXE -> b.tilSexe
        ChampSaisie.AGE -> b.tilAge
        ChampSaisie.LP -> b.tilLp
        ChampSaisie.LT -> b.tilLt
        ChampSaisie.MA -> b.tilMa
        ChampSaisie.AD -> b.tilAd
        ChampSaisie.BG -> b.tilBg
        ChampSaisie.COND_REPR -> b.tilCondRepr
        ChampSaisie.CIRC_REPR -> b.tilCircRepr
        ChampSaisie.PC -> b.rbPc
        ChampSaisie.PI -> b.rbPi
        ChampSaisie.ES -> b.tilEs
        ChampSaisie.MU -> b.tilMu
        ChampSaisie.NF -> b.tilNf
        ChampSaisie.MEMO -> b.tilMemo
    }

    private fun visible(champ: ChampSaisie) = champ !in masques

    /** Largeurs, ordre (enregistré ou en cours de personnalisation) et bouton « Personnaliser ». */
    private fun configurerGrille() {
        masques = vm.champsMasques
        ChampSaisie.entries.forEach { b.grille.definirFraction(vue(it), it.largeur) }
        b.grille.ordonner((vm.ordreEnCours ?: vm.ordreChamps).map(::vue))
        b.grille.surDeplacement = { vm.ordreEnCours = ordreAffiche() }
        requireActivity().addMenuProvider(menuPersonnaliser, viewLifecycleOwner, Lifecycle.State.RESUMED)
        afficherPersonnalisation()
    }

    private fun ordreAffiche(): List<ChampSaisie> {
        val parVue = ChampSaisie.entries.associateBy(::vue)
        return b.grille.ordre().mapNotNull { parVue[it] }
    }

    /**
     * Visibilité des champs : masqués dans les Paramètres → cachés ; COND / CIRC REPR seulement
     * pour une reprise (C ou R), mais toujours montrés pendant la personnalisation pour
     * pouvoir les placer.
     */
    private fun majVisibilites() {
        val action = actionPrecedente
        val reprise = action != null && Referentiels.avecReprise(action)
        ChampSaisie.entries.forEach { c ->
            vue(c).isVisible = visible(c) && (!c.reprise || reprise || enPersonnalisation)
        }
    }

    /**
     * Bouton en haut à droite : « Personnaliser » ; pendant la personnalisation, il devient
     * un menu déroulant « Enregistrer / Annuler / Défaut ».
     */
    private val menuPersonnaliser = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            if (!enPersonnalisation) {
                menu.add(Menu.NONE, ID_PERSONNALISER, Menu.NONE, "Personnaliser")
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            } else {
                val sous = menu.addSubMenu(Menu.NONE, ID_MENU_PERSONNALISATION, Menu.NONE, "Personnaliser ▾")
                sous.item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                sous.add(Menu.NONE, ID_ENREGISTRER, 1, "Enregistrer")
                sous.add(Menu.NONE, ID_ANNULER, 2, "Annuler")
                sous.add(Menu.NONE, ID_DEFAUT, 3, "Défaut")
            }
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            when (menuItem.itemId) {
                ID_PERSONNALISER -> commencerPersonnalisation()
                ID_ENREGISTRER -> enregistrerPersonnalisation()
                ID_ANNULER -> annulerPersonnalisation()
                ID_DEFAUT -> retablirOrdreDefaut()
                else -> return false // ex. ouverture du sous-menu
            }
            return true
        }
    }

    private fun commencerPersonnalisation() {
        vm.ordreEnCours = ordreAffiche()
        afficherPersonnalisation()
    }

    /** Enregistre l'ordre affiché : il sera repris à chaque ouverture du formulaire. */
    private fun enregistrerPersonnalisation() {
        vm.enregistrerOrdre(ordreAffiche())
        terminerPersonnalisation("Ordre des champs enregistré")
        hote?.ordreChampsModifie()
    }

    /** Revient à l'ordre enregistré avant la personnalisation. */
    private fun annulerPersonnalisation() {
        b.grille.ordonner(vm.ordreChamps.map(::vue))
        terminerPersonnalisation(null)
    }

    /** Revient (et enregistre) l'ordre d'origine des champs. */
    private fun retablirOrdreDefaut() {
        b.grille.ordonner(ChampSaisie.ORDRE_DEFAUT.map(::vue))
        vm.enregistrerOrdre(ChampSaisie.ORDRE_DEFAUT)
        terminerPersonnalisation("Ordre par défaut rétabli")
        hote?.ordreChampsModifie()
    }

    private fun terminerPersonnalisation(message: String?) {
        vm.ordreEnCours = null
        afficherPersonnalisation()
        message?.let { Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show() }
    }

    /** L'ordre des champs a été changé depuis un autre formulaire : il est appliqué ici aussi. */
    fun reappliquerOrdre() {
        if (_b == null || enPersonnalisation) return
        b.grille.ordonner(vm.ordreChamps.map(::vue))
    }

    /** Met l'écran dans l'état « personnalisation » ou « saisie », selon [enPersonnalisation]. */
    private fun afficherPersonnalisation() {
        val actif = enPersonnalisation
        if (actif) {
            b.root.masquerClavier()
            b.root.findFocus()?.clearFocus()
        }
        b.grille.enEdition = actif
        b.tvPersonnalisation.isVisible = actif
        b.btnValider.isEnabled = !actif
        retourPersonnalisation.isEnabled = actif
        // Pas de changement de page (glissement) pendant le déplacement des champs.
        hote?.personnalisation(brouillonId, actif)
        majVisibilites()
        requireActivity().invalidateOptionsMenu()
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

        // Nouvel oiseau : bague réservée à l'ouverture (les oiseaux ouverts en même temps ont
        // chacun la leur). Modification : bague suivant les oiseaux saisis avant celui-ci.
        bagueProposee = if (ctx.brouillon.estNouveau) ctx.brouillon.bagueProposee
        else NumerotationBague.proposer(Referentiels.ACTION_BAGUAGE, ctx.precedents)
        autresSeries = NumerotationBague.suitesDesSeries(ctx.pourNumerotation, sauf = bagueProposee)

        // Le formulaire n'est rempli qu'une fois (pas d'écrasement d'une saisie en cours).
        if (!vm.aRemplir) return
        vm.aRemplir = false

        val o = ctx.existant
        if (ctx.brouillon.champs.isNotEmpty()) {
            // Oiseau en cours repris (retour sur l'écran, application rouverte…).
            remplirDepuisBrouillon(ctx.brouillon.champs)
        } else if (o == null) {
            // Nouvel oiseau : valeurs par défaut.
            b.acAction.choisir(Referentiels.ACTION_BAGUAGE)
            appliquerAction(Referentiels.ACTION_BAGUAGE, depuisUtilisateur = false)
            b.etCentre.setText(Referentiels.CENTRE_DEFAUT, false)
            // BG par défaut : celui de l'oiseau précédent, sinon le premier bagueur.
            val bgPrecedent = ctx.precedents.lastOrNull()?.bg?.takeIf { it in initiales }
            b.acBg.choisir(bgPrecedent ?: initiales.firstOrNull())
            // Valeurs par défaut demandées : SEXE = ? (inconnu), AGE = VOL (volant),
            // AD = 1 (pas de graisse), ES = 0 (bonne santé), MU = 0 (pas de mue active).
            // Un champ masqué reste vide : on n'enregistre pas une observation non faite.
            if (visible(ChampSaisie.SEXE)) b.acSexe.choisir(Referentiels.SEXE_DEFAUT)
            b.acAge.choisir(Referentiels.AGE_DEFAUT)
            if (visible(ChampSaisie.AD)) b.acAd.choisir(Referentiels.AD_DEFAUT)
            if (visible(ChampSaisie.ES)) b.acEs.choisir(Referentiels.ES_DEFAUT)
            if (visible(ChampSaisie.MU)) b.acMu.choisir(Referentiels.MU_DEFAUT)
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

    /** Remet dans le formulaire les valeurs d'un oiseau en cours (telles que saisies). */
    private fun remplirDepuisBrouillon(champs: Map<ChampSaisie, String>) {
        fun v(c: ChampSaisie) = champs[c].orEmpty()
        val action = champs[ChampSaisie.ACTION]?.takeIf { it.isNotBlank() } ?: Referentiels.ACTION_BAGUAGE
        b.acAction.choisir(action)
        appliquerAction(action, depuisUtilisateur = false)
        b.etCentre.setText(v(ChampSaisie.CENTRE), false)
        b.etBague.setText(v(ChampSaisie.BAGUE), false)
        b.acEspece.setText(v(ChampSaisie.ESPECE), false)
        b.acSexe.choisir(v(ChampSaisie.SEXE))
        b.acAge.choisir(v(ChampSaisie.AGE))
        b.etLp.setText(v(ChampSaisie.LP))
        b.etLt.setText(v(ChampSaisie.LT))
        b.etMa.setText(v(ChampSaisie.MA))
        b.acAd.choisir(v(ChampSaisie.AD))
        b.acBg.choisir(v(ChampSaisie.BG))
        b.acCondRepr.choisir(v(ChampSaisie.COND_REPR))
        b.acCircRepr.choisir(v(ChampSaisie.CIRC_REPR))
        b.rbPc.isChecked = v(ChampSaisie.PC) == "1"
        b.rbPi.isChecked = v(ChampSaisie.PI) == "1"
        b.acEs.choisir(v(ChampSaisie.ES))
        b.acMu.choisir(v(ChampSaisie.MU))
        b.acNf.choisir(v(ChampSaisie.NF))
        b.etMemo.setText(v(ChampSaisie.MEMO))
    }

    /** Valeurs du formulaire telles que saisies (pour le brouillon). */
    private fun lireChamps(): Map<ChampSaisie, String> = mapOf(
        ChampSaisie.ACTION to b.acAction.text.toString(),
        ChampSaisie.CENTRE to b.etCentre.text.toString(),
        ChampSaisie.BAGUE to b.etBague.text.toString(),
        ChampSaisie.ESPECE to b.acEspece.text.toString(),
        ChampSaisie.SEXE to b.acSexe.text.toString(),
        ChampSaisie.AGE to b.acAge.text.toString(),
        ChampSaisie.LP to b.etLp.text.toString(),
        ChampSaisie.LT to b.etLt.text.toString(),
        ChampSaisie.MA to b.etMa.text.toString(),
        ChampSaisie.AD to b.acAd.text.toString(),
        ChampSaisie.BG to b.acBg.text.toString(),
        ChampSaisie.COND_REPR to b.acCondRepr.text.toString(),
        ChampSaisie.CIRC_REPR to b.acCircRepr.text.toString(),
        ChampSaisie.PC to if (b.rbPc.isChecked) "1" else "0",
        ChampSaisie.PI to if (b.rbPi.isChecked) "1" else "0",
        ChampSaisie.ES to b.acEs.text.toString(),
        ChampSaisie.MU to b.acMu.text.toString(),
        ChampSaisie.NF to b.acNf.text.toString(),
        ChampSaisie.MEMO to b.etMemo.text.toString(),
    )

    /** Enregistre le formulaire dans le brouillon (une fois rempli, tant que l'oiseau est en cours). */
    private fun sauverBrouillon() {
        if (_b == null || vm.aRemplir || vm.termine) return
        vm.sauverBrouillon(lireChamps())
    }

    /**
     * Valeurs actuelles du formulaire (null s'il n'est pas encore rempli, ou si l'oiseau est
     * déjà validé ou abandonné) : enregistrées avant d'ouvrir un autre oiseau, pour que la
     * bague tapée ici soit réservée.
     */
    fun champsEnCours(): Pair<Long, Map<ChampSaisie, String>>? =
        if (_b == null || vm.aRemplir || vm.termine) null else brouillonId to lireChamps()

    /** Libellé de l'onglet de cet oiseau : ACTION, bague et espèce. */
    private fun majEtiquette() {
        if (_b == null || vm.aRemplir) return
        val texte = listOfNotNull(
            b.acAction.codeChoisi,
            b.etBague.text?.toString()?.trim()?.takeIf { it.isNotEmpty() },
            b.acEspece.text?.toString()?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        hote?.etiquette(brouillonId, texte)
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
        val bagueActuelle = b.etBague.text?.toString().orEmpty()
        val virtuelle = NumerotationBague.virtuelle(bagueProposee)
        val bagueAuto = bagueActuelle.isEmpty() || bagueActuelle == bagueProposee || bagueActuelle == virtuelle
        val precedente = actionPrecedente
        actionPrecedente = action
        majVisibilites()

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
        ) b.acEs.choisir(if (visible(ChampSaisie.ES)) Referentiels.ES_DEFAUT else null)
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
            erreur?.let { b.scroll.smoothScrollTo(0, b.grille.top + it.top) }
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
            releveId = ctx.releve.id,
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
        vm.valider(oiseau) { hote?.oiseauTermine(brouillonId, "Oiseau enregistré") }
    }

    override fun onDestroyView() {
        _b?.root?.removeCallbacks(sauvegardeDifferee)
        super.onDestroyView()
        _b = null
    }

    companion object {
        private const val ARG_BROUILLON = "brouillon_id"

        private const val ID_PERSONNALISER = 1
        private const val ID_MENU_PERSONNALISATION = 2
        private const val ID_ENREGISTRER = 3
        private const val ID_ANNULER = 4
        private const val ID_DEFAUT = 5

        /** Formulaire de l'oiseau en cours [brouillonId]. */
        fun nouveau(brouillonId: Long) = SaisieOiseauFragment().apply {
            arguments = bundleOf(ARG_BROUILLON to brouillonId)
        }
    }
}
