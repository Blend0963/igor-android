package work.igor.voiture.gps

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import work.igor.voiture.Journal
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import kotlin.math.abs

/** Pourquoi Android ne prend pas la position fictive. */
sealed interface RefusFictif {
    /** Igor n'est pas l'« application de position fictive » des options pour les développeurs. */
    data object PasChoisie : RefusFictif
    data class Refusee(val raison: String) : RefusFictif
    /** Le fournisseur a disparu entre-temps : on le remet à la position suivante, sans alarme. */
    data object Disparu : RefusFictif
}

/** Le fournisseur GPS d'essai d'Android, vu d'ici (le vrai est dans `voiture-android`, un faux dans les essais). */
interface FournisseurFictif {
    /** Met le fournisseur d'essai à la place du GPS d'Android ; null si c'est fait. */
    fun pose(): RefusFictif?
    /** Donne une position, vieille de [ageMs] ; null si c'est fait. */
    fun ecrit(p: PositionVoiture, detail: DetailGps, ageMs: Long): RefusFictif?
    /** Rend le GPS à Android (son vrai récepteur). */
    fun retire()
    /** Le fournisseur GPS est encore le nôtre (ni coupé, ni repris par une autre application). */
    fun aNous(): Boolean
}

/**
 * Le poste GPS de l'autoradio : l'[ArbitreGps] et le SEUL écrivain de la position fictive. Le GPS USB et le relais du
 * téléphone lui donnent leurs positions ; lui seul pose le fournisseur d'essai, y écrit, le surveille et le rend.
 *
 * - à chaque position reçue et à chaque [veille] : la position choisie par l'arbitre est écrite (une seule fois chacune) ;
 *   sans position fraîche, le GPS est rendu à Android ;
 * - toutes les 10 s : le fournisseur est-il encore le nôtre ? Sinon il est remis ;
 * - le fournisseur du réseau n'est jamais touché.
 *
 * Tous les fils peuvent appeler (le GPS USB lit sur un fil d'entrées-sorties, le relais sur le fil principal).
 */
class PosteGps(
    private val fournisseur: FournisseurFictif,
    private val arbitre: ArbitreGps = ArbitreGps(),
    private val veilleMs: Long = 10_000,
) {
    /** Où noter les changements de source (jamais de lieu). */
    @Volatile var journal: Journal? = null

    private val _position = MutableStateFlow<PositionVoiture?>(null)
    /** La position choisie en ce moment (GPS USB ou téléphone), même si Android la refuse ; null : l'autoradio a son propre GPS. */
    val position: StateFlow<PositionVoiture?> = _position

    private val _refus = MutableStateFlow<RefusFictif?>(null)
    /** Pourquoi la dernière position n'a pas pu être donnée ; null quand tout va bien ou qu'il n'y a rien à donner. */
    val refus: StateFlow<RefusFictif?> = _refus

    private var pose = false
    private var ecrit: ChoixGps? = null
    private var regardeA = 0L
    private var noteSource = SourceGps.Aucune

    /** Qui donne la position à Android : `Usb`, `Telephone`, ou `Aucune` (son propre GPS). */
    val source: SourceGps @Synchronized get() = _position.value?.source?.takeIf { pose } ?: SourceGps.Aucune

    /** Le fournisseur d'essai est en place : ce qu'Android donne comme position GPS est à nous. */
    val tient: Boolean @Synchronized get() = pose

    /** Une position du GPS USB, arrivée à [maintenant]. Rend le refus d'Android, ou null. */
    @Synchronized fun usb(p: PositionVoiture, detail: DetailGps, maintenant: Long): RefusFictif? {
        arbitre.usb(p, detail)
        return applique(maintenant)
    }

    /** Une position relayée du téléphone, arrivée à [maintenant]. Rend le refus d'Android, ou null. */
    @Synchronized fun relais(p: PositionVoiture, detail: DetailGps, maintenant: Long): RefusFictif? {
        arbitre.relais(p, detail)
        return applique(maintenant)
    }

    @Synchronized fun oublieUsb(maintenant: Long) { arbitre.oublieUsb(); applique(maintenant) }

    @Synchronized fun oublieRelais(maintenant: Long) { arbitre.oublieRelais(); applique(maintenant) }

    /** À appeler régulièrement (chaque source le fait) : rend la main quand plus rien n'est frais, remet le fournisseur perdu. */
    @Synchronized fun veille(maintenant: Long) {
        applique(maintenant)
        if (!pose || abs(maintenant - regardeA) < veilleMs) return
        regardeA = maintenant
        if (fournisseur.aNous()) return
        // Une autre application, une remise à zéro du fournisseur : on le remet.
        journal?.note("GPS : le GPS d'Android n'était plus celui d'Igor, remis")
        pose = false
        ecrit = null
        applique(maintenant)
    }

    private fun applique(maintenant: Long): RefusFictif? {
        val choix = arbitre.choix(maintenant)
        if (choix == null) {
            if (pose) fournisseur.retire()
            pose = false
            ecrit = null
            _refus.value = null
            montre(null)
            return null
        }
        if (!pose) {
            fournisseur.pose()?.let { return refuse(it, choix.position) }
            pose = true
            ecrit = null
            regardeA = maintenant
        }
        if (choix !== ecrit) {
            val age = (choix.detail.ageMs + (maintenant - choix.position.a)).coerceAtLeast(0)
            fournisseur.ecrit(choix.position, choix.detail, age)?.let { return refuse(it, choix.position) }
            ecrit = choix
        }
        _refus.value = null
        montre(choix.position)
        return null
    }

    private fun refuse(refus: RefusFictif, p: PositionVoiture): RefusFictif? {
        // Disparu : il n'y a plus rien à retirer, la pose suivante repart de zéro.
        if (pose && refus != RefusFictif.Disparu) fournisseur.retire()
        pose = false
        ecrit = null
        // Igor, lui, s'en sert quand même (météo, portails, limitation).
        montre(p, note = false)
        if (refus == RefusFictif.Disparu) return null
        _refus.value = refus
        return refus
    }

    private fun montre(p: PositionVoiture?, note: Boolean = true) {
        _position.value = p
        val source = p?.source ?: SourceGps.Aucune
        if (!note || source == noteSource) return
        noteSource = source
        journal?.note(
            when (source) {
                SourceGps.Usb -> "GPS : la position vient du GPS USB"
                SourceGps.Telephone -> "GPS : la position vient du téléphone"
                else -> "GPS : l'autoradio reprend son propre GPS"
            },
        )
    }
}
