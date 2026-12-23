package work.igor.liaison

import work.igor.commun.liaison.ResultatLiaison
import work.igor.compagnon.Bloc
import work.igor.compagnon.Genre
import work.igor.compagnon.Ligne
import work.igor.compagnon.Picto

/** Les gestes de l'écran. */
internal const val ESSAI = "essai"
internal const val AUTORISATIONS = "autorisations"

internal data class DernierOrdre(val ordre: String, val resultat: ResultatLiaison, val heure: String)

/**
 * Ce que l'écran a à dire. [igor] : null absente, false présente sans la permission de signature, true prête.
 * [bluetooth] : null absent ou illisible. [proximite] : « Appareils à proximité », null avant Android 12.
 */
internal data class EtatLiaison(val igor: Boolean?, val bluetooth: Boolean?, val proximite: Boolean?, val dernier: DernierOrdre? = null, val essai: String? = null)

/** L'écran de Liaison, de haut en bas (croquis 185). */
internal fun ecranLiaison(e: EtatLiaison): List<Bloc> = buildList {
    val manque = when {
        e.igor == null -> "Igor est absente de ce téléphone"
        !e.igor -> "Igor n'est pas autorisée"
        e.proximite == false -> "Il manque une autorisation"
        else -> null
    }
    add(Bloc.Tete("Igor Liaison", manque ?: "Prête", manque == null, Picto.Voiture))
    add(Bloc.Texte("Quand le téléphone est sur le socle et que la voiture démarre, Igor lui demande d'allumer le Bluetooth et de s'y connecter."))
    add(Bloc.Etats(buildList {
        add(Ligne("Igor", when (e.igor) { true -> "Autorisée"; false -> "Pas autorisée"; null -> "Absente" }, e.igor == true, Picto.Igor))
        add(Ligne("Bluetooth", when (e.bluetooth) { true -> "Allumé"; false -> "Éteint"; null -> "Absent ou illisible" }, e.bluetooth == true, Picto.Bluetooth))
        e.proximite?.let { add(Ligne("Appareils à proximité", if (it) "Accordé" else "Non accordé", it, Picto.Proximite)) }
    }))
    if (e.igor == false) add(Bloc.Texte("Les deux applications doivent venir de la même publication (même signature), dans l'ordre que vous voulez. " +
        "Réinstallez celle qui vient d'ailleurs, ou toutes les deux depuis la même publication d'Igor.", alerte = true))
    if (e.proximite == false) add(Bloc.Bouton("Ouvrir les autorisations", AUTORISATIONS, Genre.Principal))
    e.dernier?.let {
        val bien = it.resultat == ResultatLiaison.Ok
        add(Bloc.Intertitre("Dernier ordre"))
        add(Bloc.Etats(listOf(Ligne(it.ordre, it.heure), Ligne("Résultat", it.resultat.phrase.replaceFirstChar(Char::uppercase), bien, fait = bien))))
    }
    add(Bloc.Bouton("Essai : allumer le Bluetooth", ESSAI, picto = Picto.Bluetooth))
    e.essai?.let { add(Bloc.Texte(it, alerte = true)) }
}
