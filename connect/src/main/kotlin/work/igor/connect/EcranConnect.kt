// Igor Connect (AGPL-3.0, voir LICENSE) : ce que dit le seul écran, « Essai » (croquis 185).
package work.igor.connect

import work.igor.compagnon.Bloc
import work.igor.compagnon.Chiffre
import work.igor.compagnon.Genre
import work.igor.compagnon.Ligne
import work.igor.compagnon.Picto

/** Les gestes de l'écran. */
internal const val APPAIRER = "appairer"
internal const val SYNCHRONISER = "synchroniser"
internal const val POULS = "pouls"
internal const val EXEMPTER = "exempter"

internal data class Moment(val heure: String, val jour: String)

/**
 * Ce que l'écran a à dire. [igor] : null absente, false sans la permission de signature, true prête. [bluetooth] : null
 * absent. [echanges] : l'événement et son heure, du plus récent au plus ancien. [directOuvert] : la montre a accepté.
 */
internal data class EtatConnect(
    val igor: Boolean?, val bluetoothPermis: Boolean, val bluetooth: Boolean?, val appairee: Boolean, val connectee: Boolean,
    val nom: String? = null, val batterie: Int? = null, val synchro: Moment? = null, val exemptee: Boolean = true,
    val direct: Boolean = false, val directOuvert: Boolean = false, val bpm: Int? = null,
    val echanges: List<Pair<String, String>> = emptyList(), val message: String? = null,
)

internal fun ecranConnect(e: EtatConnect): List<Bloc> = buildList {
    if (e.appairee) add(Bloc.Tete(e.nom ?: "Ma montre", if (e.connectee) "Connectée" else "Appairée, pas à portée", e.connectee, Picto.Montre))
    else {
        add(Bloc.Tete("Igor Connect", "Aucune montre appairée", false, Picto.Montre))
        add(Bloc.Texte("Elle tient la montre pour Igor : synchronisation, pouls en direct, notifications. Elle n'a pas Internet ; les données vont à Igor, puis sont effacées d'ici."))
    }
    val message = e.message?.let { Bloc.Texte(it, alerte = true) }
    if (!e.appairee) {
        add(Bloc.Bouton("Appairer la montre", APPAIRER, Genre.Principal, Picto.Montre))
        message?.let(::add)
    } else if (e.direct) {
        add(Bloc.Pouls(e.bpm, if (e.connectee) "En attente de la montre…" else "La montre n'est pas à portée",
            if (e.connectee && !e.directOuvert && e.bpm == null) "Le pouls en direct demande le protocole « V2 » de la montre." else "Affiché le temps de l'essai, jamais gardé"))
        add(Bloc.Bouton("Arrêter le pouls", POULS, picto = Picto.Coeur))
        message?.let(::add)
    } else {
        val chiffres = listOfNotNull(
            e.batterie?.let { Chiffre("Batterie", "$it", "%", jauge = it, bien = it > 15) },
            e.synchro?.let { Chiffre("Synchronisée", it.heure, note = it.jour) },
        )
        if (chiffres.isNotEmpty()) add(Bloc.Chiffres(chiffres))
        add(Bloc.Bouton("Synchroniser", SYNCHRONISER, Genre.Principal, Picto.Synchro))
        add(Bloc.Bouton("Pouls en direct", POULS, picto = Picto.Coeur))
        message?.let(::add)
    }
    add(Bloc.Etats(buildList {
        add(Ligne("Igor", when (e.igor) { true -> "Autorisée"; false -> "Autre publication"; null -> "Absente" }, e.igor == true, Picto.Igor))
        add(Ligne("Bluetooth", when { !e.bluetoothPermis -> "Non accordé"; e.bluetooth == true -> "Allumé"; e.bluetooth == false -> "Éteint"; else -> "Absent" },
            e.bluetoothPermis && e.bluetooth == true, Picto.Bluetooth))
        if (e.appairee) add(Ligne("Économie de batterie", if (e.exemptee) "Exemptée" else "Active", e.exemptee, Picto.Eclair))
        else add(Ligne("Montre", "Pas appairée", false, Picto.Montre))
    }))
    if (!e.exemptee) add(Bloc.Bouton("Exempter de l'économie de batterie", EXEMPTER))
    if (e.echanges.isNotEmpty()) {
        add(Bloc.Intertitre("Derniers échanges"))
        add(Bloc.Etats(e.echanges.map { (quoi, heure) -> Ligne(quoi.replaceFirstChar(Char::uppercase), heure) }))
    }
    if (e.appairee) add(Bloc.Bouton("Appairer une autre montre", APPAIRER, Genre.Discret))
}
