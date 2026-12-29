package fr.acrpal.feature.saisie

import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayoutMediator
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.masquerClavier
import fr.acrpal.core.ui.navigateur
import fr.acrpal.feature.saisie.databinding.FragmentSaisieOiseauxBinding
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Ce que les formulaires d'oiseaux demandent à l'écran qui les contient. */
interface HoteSaisie {
    /** Oiseau validé ([message] affiché) ou abandonné : sa page se ferme. */
    fun oiseauTermine(brouillonId: Long, message: String?)

    /** Personnalisation de l'ordre des champs commencée ou terminée dans un formulaire. */
    fun personnalisation(brouillonId: Long, active: Boolean)

    /** L'ordre des champs a été enregistré : tous les formulaires l'appliquent. */
    fun ordreChampsModifie()

    /** Libellé de l'onglet d'un oiseau (ACTION · BAGUE · ESPECE). */
    fun etiquette(brouillonId: Long, texte: String)
}

/**
 * Oiseaux en cours de saisie : plusieurs bagueurs baguent en même temps et une seule
 * personne saisit. Chaque oiseau ouvert a son onglet et son formulaire
 * ([SaisieOiseauFragment]) ; « + Oiseau » en ouvre un de plus (heure et position de cet
 * instant, bague suivante réservée).
 *
 *  - Téléphone : un formulaire à la fois ; on change d'oiseau en glissant latéralement ou
 *    en touchant son onglet.
 *  - Tablette (ou téléphone en paysage) : 2 ou 3 formulaires côte à côte selon la largeur
 *    de l'écran (au moins [LARGEUR_MIN_DP] dp par formulaire) ; on glisse pour voir les
 *    suivants s'il y a plus d'oiseaux que de colonnes.
 *
 * Les oiseaux en cours sont conservés en base (brouillons) : en quittant l'écran, on peut
 * les garder pour plus tard (« Reprendre » dans la liste des oiseaux) ou tout abandonner.
 * L'écran se ferme quand le dernier oiseau est validé ou abandonné.
 */
class SaisieOiseauxFragment : Fragment(), HoteSaisie {

    private var _b: FragmentSaisieOiseauxBinding? = null
    private val b get() = _b!!
    private val vm: SaisieOiseauxViewModel by viewModels()

    private val releveId get() = requireArguments().getLong(ARG_RELEVE)

    private lateinit var adaptateur: Adaptateur
    private var mediateur: TabLayoutMediator? = null

    /** Formulaires en cours de personnalisation (pas de glissement pendant ce temps). */
    private val enPersonnalisation = mutableSetOf<Long>()

    /** Nombre de formulaires affichés côte à côte. */
    private var colonnes = 1

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentSaisieOiseauxBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adaptateur = Adaptateur()
        b.pages.adapter = adaptateur
        // Les formulaires voisins restent prêts (et visibles côte à côte sur tablette).
        b.pages.offscreenPageLimit = 3
        (b.pages.getChildAt(0) as RecyclerView).addItemDecoration(Separateur())
        b.pages.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                // Colonnes : pas de colonne vide à droite (le dernier oiseau reste à droite).
                val max = (adaptateur.itemCount - colonnes).coerceAtLeast(0)
                if (position > max) b.pages.post { _b?.pages?.setCurrentItem(max, true) }
            }
        })
        b.pages.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ ->
            if (r - l != or - ol) majColonnes()
        }
        mediateur = TabLayoutMediator(b.onglets, b.pages) { onglet, position ->
            val id = adaptateur.ids.getOrNull(position)
            onglet.text = id?.let { vm.etiquettes[it] }?.ifEmpty { null } ?: "Oiseau ${position + 1}"
        }.also { it.attach() }

        b.btnAjouter.setOnClickListener {
            // Les formulaires ouverts sont d'abord enregistrés : leurs bagues sont réservées.
            vm.ajouter(childFragmentManager.fragments.filterIsInstance<SaisieOiseauFragment>().mapNotNull { it.champsEnCours() })
        }
        configurerRetour()

        // Ouverture demandée (nouvel oiseau ou modification) une seule fois : pas de nouvel
        // oiseau en double après une rotation ou si Android a fermé puis rouvert l'application.
        if (savedInstanceState == null) {
            val oiseauId = requireArguments().getLong(ARG_OISEAU).takeIf { it != 0L }
            vm.charger(releveId, oiseauId, requireArguments().getBoolean(ARG_NOUVEAU))
        } else {
            vm.charger(releveId, null, false)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.brouillons.filterNotNull().collect { liste ->
                    if (liste.isEmpty()) {
                        // Dernier oiseau validé ou abandonné.
                        navigateur.retour()
                        return@collect
                    }
                    adaptateur.maj(liste.map { it.id })
                    majColonnes()
                    definirTitre(
                        if (liste.size > 1) "${liste.size} oiseaux en cours"
                        else if (liste.single().estNouveau) "Nouvel oiseau" else "Modifier l'oiseau"
                    )
                    vm.aAfficher?.let { id ->
                        vm.aAfficher = null
                        afficher(adaptateur.ids.indexOf(id))
                    }
                }
            }
        }
    }

    /** Fait apparaître l'oiseau [position] (sans bouger s'il est déjà visible en colonne). */
    private fun afficher(position: Int) {
        if (position < 0) return
        val premier = b.pages.currentItem
        if (position in premier until premier + colonnes) return
        val max = (adaptateur.itemCount - colonnes).coerceAtLeast(0)
        b.pages.post { _b?.pages?.setCurrentItem(position.coerceAtMost(max), true) }
    }

    /**
     * Colonnes : autant de formulaires côte à côte que la largeur le permet (3 au plus, pas
     * plus que d'oiseaux en cours). Chaque page occupe alors 1/n de la largeur : la marge
     * droite de la liste interne de ViewPager2 laisse voir les pages suivantes.
     */
    private fun majColonnes() {
        val pages = _b?.pages ?: return
        val largeur = pages.width
        if (largeur == 0) {
            pages.post { majColonnes() }
            return
        }
        val max = (resources.configuration.screenWidthDp / LARGEUR_MIN_DP).coerceIn(1, 3)
        colonnes = max.coerceAtMost(adaptateur.itemCount.coerceAtLeast(1))
        val rv = pages.getChildAt(0) as RecyclerView
        val droite = largeur * (colonnes - 1) / colonnes
        if (rv.paddingRight != droite) {
            rv.clipToPadding = false
            rv.setPadding(0, 0, droite, 0)
            rv.invalidateItemDecorations()
        }
        val premierMax = (adaptateur.itemCount - colonnes).coerceAtLeast(0)
        if (pages.currentItem > premierMax) pages.post { _b?.pages?.setCurrentItem(premierMax, false) }
    }

    /**
     * Retour : les oiseaux en cours peuvent être gardés pour plus tard (ils restent en base,
     * « Reprendre » dans la liste) ou tous abandonnés. Pendant une personnalisation, c'est
     * le formulaire qui gère le retour (il l'annule).
     */
    private fun configurerRetour() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val n = adaptateur.itemCount
                b.root.masquerClavier()
                b.root.findFocus()?.clearFocus() // enregistre le brouillon du champ quitté
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Quitter la saisie ?")
                    .setMessage(
                        if (n > 1) "$n oiseaux sont en cours, non validés. Les garder pour les reprendre plus tard ?"
                        else "Cet oiseau n'est pas validé. Le garder pour le reprendre plus tard ?"
                    )
                    .setPositiveButton("Garder") { _, _ -> navigateur.retour() }
                    .setNegativeButton(if (n > 1) "Tout abandonner" else "Abandonner") { _, _ ->
                        vm.abandonnerTout { if (_b != null) navigateur.retour() }
                    }
                    .setNeutralButton("Continuer", null)
                    .show()
            }
        })
    }

    // ------------------------------------------------------------------ HoteSaisie

    override fun oiseauTermine(brouillonId: Long, message: String?) {
        enPersonnalisation.remove(brouillonId)
        _b?.pages?.isUserInputEnabled = enPersonnalisation.isEmpty()
        message?.let { Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show() }
        vm.retirer(brouillonId)
    }

    override fun personnalisation(brouillonId: Long, active: Boolean) {
        if (active) enPersonnalisation += brouillonId else enPersonnalisation -= brouillonId
        _b?.pages?.isUserInputEnabled = enPersonnalisation.isEmpty()
        _b?.btnAjouter?.isEnabled = enPersonnalisation.isEmpty()
    }

    override fun ordreChampsModifie() {
        childFragmentManager.fragments.filterIsInstance<SaisieOiseauFragment>().forEach { it.reappliquerOrdre() }
    }

    override fun etiquette(brouillonId: Long, texte: String) {
        if (vm.etiquettes[brouillonId] == texte) return
        vm.etiquettes[brouillonId] = texte
        val position = adaptateur.ids.indexOf(brouillonId)
        _b?.onglets?.getTabAt(position)?.text = texte.ifEmpty { "Oiseau ${position + 1}" }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mediateur?.detach()
        mediateur = null
        _b = null
    }

    // ------------------------------------------------------------------ Pages

    /** Une page par oiseau en cours, identifiée par l'id de son brouillon. */
    private inner class Adaptateur : FragmentStateAdapter(this) {
        var ids: List<Long> = emptyList()
            private set

        fun maj(nouveaux: List<Long>) {
            if (nouveaux == ids) return
            ids = nouveaux
            @Suppress("NotifyDataSetChanged") // peu de pages ; identifiants stables
            notifyDataSetChanged()
        }

        override fun getItemCount() = ids.size
        override fun getItemId(position: Int) = ids[position]
        override fun containsItem(itemId: Long) = itemId in ids
        override fun createFragment(position: Int): Fragment = SaisieOiseauFragment.nouveau(ids[position])
    }

    /** Trait vertical entre deux formulaires côte à côte. */
    private inner class Separateur : RecyclerView.ItemDecoration() {
        private val trait = Paint().apply {
            color = ContextCompat.getColor(requireContext(), fr.acrpal.core.ui.R.color.acrpal_blanc_12)
            strokeWidth = resources.displayMetrics.density
        }

        override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            if (colonnes < 2) return
            for (i in 0 until parent.childCount) {
                val v = parent.getChildAt(i)
                if (parent.getChildAdapterPosition(v) <= 0) continue
                val x = v.left + v.translationX
                c.drawLine(x, v.top.toFloat(), x, v.bottom.toFloat(), trait)
            }
        }
    }

    companion object {
        private const val ARG_RELEVE = "releve_id"
        private const val ARG_OISEAU = "oiseau_id"
        private const val ARG_NOUVEAU = "nouveau"

        /** Largeur minimale d'un formulaire en colonne (dp). */
        private const val LARGEUR_MIN_DP = 380

        /**
         * @param oiseauId oiseau enregistré à modifier (0 : aucun).
         * @param nouveau  ouvre un nouvel oiseau en plus de ceux déjà en cours.
         * Sans l'un ni l'autre : reprend simplement les oiseaux en cours.
         */
        fun nouveau(releveId: Long, oiseauId: Long = 0, nouveau: Boolean = false) = SaisieOiseauxFragment().apply {
            arguments = bundleOf(ARG_RELEVE to releveId, ARG_OISEAU to oiseauId, ARG_NOUVEAU to nouveau)
        }
    }
}
