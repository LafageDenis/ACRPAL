package fr.acrpal.feature.saisie

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import fr.acrpal.core.model.Horloge
import fr.acrpal.core.ui.Dialogues
import fr.acrpal.core.ui.definirTitre
import fr.acrpal.core.ui.navigateur
import fr.acrpal.feature.saisie.databinding.FragmentListeOiseauxBinding
import kotlinx.coroutines.launch

/**
 * Table 1 : oiseaux capturés pendant un relevé.
 * « + Oiseau » ouvre le formulaire ; « Terminer » clôture et enregistre le relevé.
 * Appui court sur une ligne : modifier l'oiseau. Appui long : le supprimer.
 * Oiseaux en cours de saisie, non validés (gardés en quittant la saisie) : bandeau
 * « Reprendre ».
 */
class ListeOiseauxFragment : Fragment() {

    private var _b: FragmentListeOiseauxBinding? = null
    private val b get() = _b!!
    private val vm: ListeOiseauxViewModel by viewModels()
    private val releveId get() = requireArguments().getLong(ARG_RELEVE)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentListeOiseauxBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        definirTitre("Oiseaux capturés")
        val adapter = OiseauxAdapter(
            surClic = { navigateur.versSaisieOiseau(releveId, it.id) },
            surAppuiLong = { o ->
                Dialogues.confirmer(
                    requireContext(), "Supprimer cet oiseau ?",
                    "${o.action} — bague ${o.bague ?: "?"} — ${o.espece ?: "espèce ?"}",
                    "Supprimer"
                ) { vm.supprimer(o) }
            },
        )
        b.rvOiseaux.layoutManager = LinearLayoutManager(requireContext())
        b.rvOiseaux.adapter = adapter

        b.btnAjouter.setOnClickListener { navigateur.versSaisieOiseau(releveId) }
        b.btnReprendre.setOnClickListener { navigateur.reprendreSaisie(releveId) }
        b.btnTerminer.setOnClickListener {
            val enCours = vm.enCours.value
            Dialogues.confirmer(
                requireContext(), "Terminer le relevé ?",
                "L'heure de fin (${Horloge.heure()}) sera enregistrée et le relevé sera " +
                    "disponible dans « Mes relevés » pour l'export." +
                    (if (enCours > 0) "\n\nAttention : ${libelleEnCours(enCours)} ne sera pas " +
                        "exporté tant qu'il n'est pas validé (« Reprendre »)." else ""),
                "Terminer"
            ) { vm.terminer(releveId) { navigateur.versMesReleves() } }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.releve.collect { r ->
                        b.tvReleve.text = r?.let {
                            "${Horloge.isoVersAffichage(it.date)} — ${it.siteNom} — ${it.protocole.libelle}\n" +
                                "Début : ${it.heureDebut ?: "?"}" +
                                (it.heureFin?.let { fin -> " — Fin : $fin" } ?: "") +
                                " — Bagueurs : " +
                                it.bagueurs.joinToString(", ") { bg -> bg.initialesEtRole } +
                                (it.meteo?.let { m -> "\nMétéo : ${m.resume()}" } ?: "")
                        }.orEmpty()
                    }
                }
                launch {
                    vm.enCours.collect { n ->
                        b.btnReprendre.visibility = if (n > 0) View.VISIBLE else View.GONE
                        b.btnReprendre.text = "Reprendre : ${libelleEnCours(n)}"
                    }
                }
                launch {
                    vm.oiseaux.collect { liste ->
                        // Le plus récent en haut : c'est celui qu'on vient de saisir.
                        adapter.submitList(liste.reversed())
                        val vide = liste.isEmpty()
                        b.tvVide.visibility = if (vide) View.VISIBLE else View.GONE
                        b.rvOiseaux.visibility = if (vide) View.GONE else View.VISIBLE
                        b.tvTotal.text = "${liste.size} oiseau${if (liste.size > 1) "x" else ""}"
                    }
                }
            }
        }
    }

    private fun libelleEnCours(n: Int) =
        if (n > 1) "$n oiseaux en cours de saisie" else "1 oiseau en cours de saisie"

    override fun onResume() {
        super.onResume()
        vm.charger(releveId)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    companion object {
        private const val ARG_RELEVE = "releve_id"

        fun nouveau(releveId: Long) = ListeOiseauxFragment().apply {
            arguments = bundleOf(ARG_RELEVE to releveId)
        }
    }
}
