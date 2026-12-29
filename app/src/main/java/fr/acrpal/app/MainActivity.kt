package fr.acrpal.app

import android.Manifest
import android.os.Bundle
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import fr.acrpal.app.databinding.ActivityMainBinding
import fr.acrpal.core.location.Localisation
import fr.acrpal.core.ui.Navigateur
import fr.acrpal.core.ui.masquerClavier
import fr.acrpal.feature.accueil.AccueilFragment
import fr.acrpal.feature.parametres.ParametresFragment
import fr.acrpal.feature.releves.MesRelevesFragment
import fr.acrpal.feature.saisie.ListeOiseauxFragment
import fr.acrpal.feature.saisie.SaisieOiseauxFragment

/**
 * Activité unique de l'application.
 *
 * Rôles :
 *  - porte la barre du haut et le menu burger (tiroir), présents sur tous les écrans ;
 *  - implémente [Navigateur] : c'est le seul endroit qui connaît tous les écrans ;
 *  - demande la permission de localisation au démarrage, puis suit la position tant que
 *    l'application est au premier plan.
 *
 * Navigation : l'accueil est toujours à la base de la pile ; les autres écrans sont
 * empilés au-dessus (le bouton « retour » du téléphone revient à l'écran précédent).
 */
class MainActivity : AppCompatActivity(), Navigateur {

    private lateinit var b: ActivityMainBinding

    /** Demande des permissions de localisation (précise + approximative). */
    private val demandeLocalisation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { Localisation.demarrer(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Barres système transparentes à icônes claires (le fond de l'application est sombre).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        setSupportActionBar(b.barre)

        appliquerMarges()

        // Menu burger.
        b.barre.setNavigationOnClickListener {
            masquerClavier()
            b.tiroir.openDrawer(GravityCompat.START)
        }
        b.navigation.setNavigationItemSelectedListener { item ->
            b.tiroir.closeDrawer(GravityCompat.START)
            when (item.itemId) {
                R.id.menu_nouveau -> versAccueil()
                R.id.menu_releves -> versMesReleves()
                R.id.menu_parametres -> versParametres()
            }
            true
        }

        if (savedInstanceState == null) {
            supportFragmentManager.commit { replace(R.id.conteneur, AccueilFragment()) }
        }

        // Localisation demandée dès le démarrage (pour proposer le site le plus proche).
        if (!Localisation.permissionAccordee(this)) {
            demandeLocalisation.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    override fun onStart() {
        super.onStart()
        Localisation.demarrer(this) // sans effet si la permission n'est pas (encore) accordée
    }

    override fun onStop() {
        super.onStop()
        Localisation.arreter() // économie de batterie en arrière-plan
    }

    /**
     * Affichage « bord à bord » (obligatoire à partir d'Android 15) : on décale le contenu
     * pour qu'il ne passe ni sous la barre d'état, ni sous la barre de navigation, ni sous
     * le clavier.
     */
    private fun appliquerMarges() {
        ViewCompat.setOnApplyWindowInsetsListener(b.contenu) { vue, insets ->
            val barres = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val clavier = insets.getInsets(WindowInsetsCompat.Type.ime())
            vue.updatePadding(
                left = barres.left,
                top = barres.top,
                right = barres.right,
                bottom = maxOf(barres.bottom, clavier.bottom),
            )
            WindowInsetsCompat.CONSUMED
        }
    }

    // ------------------------------------------------------------------ Navigateur

    override fun versAccueil() {
        revenirALaBase()
        b.navigation.setCheckedItem(R.id.menu_nouveau)
    }

    override fun versListeOiseaux(releveId: Long) = empiler(ListeOiseauxFragment.nouveau(releveId))

    override fun versSaisieOiseau(releveId: Long, oiseauId: Long) =
        empiler(SaisieOiseauxFragment.nouveau(releveId, oiseauId, nouveau = oiseauId == 0L))

    override fun reprendreSaisie(releveId: Long) = empiler(SaisieOiseauxFragment.nouveau(releveId))

    override fun versMesReleves() {
        revenirALaBase()
        empiler(MesRelevesFragment())
        b.navigation.setCheckedItem(R.id.menu_releves)
    }

    override fun versParametres() {
        revenirALaBase()
        empiler(ParametresFragment())
        b.navigation.setCheckedItem(R.id.menu_parametres)
    }

    override fun retour() {
        masquerClavier()
        supportFragmentManager.popBackStack()
    }

    /** Ajoute un écran au-dessus de l'écran courant. */
    private fun empiler(fragment: Fragment) {
        masquerClavier()
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            setCustomAnimations(
                android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out
            )
            replace(R.id.conteneur, fragment)
            addToBackStack(null)
        }
    }

    /** Vide la pile pour revenir à l'écran d'accueil. */
    private fun revenirALaBase() {
        masquerClavier()
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
    }
}
