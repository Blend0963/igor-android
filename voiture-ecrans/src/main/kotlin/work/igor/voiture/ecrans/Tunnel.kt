package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.voiture.tunnel.EtatTunnel

/** Le tunnel tel qu'on le montre ; [raison] : pourquoi il ne tient pas, en quelques mots. */
data class TunnelVu(val etat: EtatTunnel = EtatTunnel.Absent, val raison: String? = null)

/** Les gestes du tunnel. */
sealed interface GesteTunnel : GesteAutoradio {
    /** Choisir le fichier `.conf` sur l'autoradio ou une clé USB. */
    data object Importer : GesteTunnel
    /** La question d'Android (« autoriser la connexion VPN »). */
    data object Autoriser : GesteTunnel
    data object Quitter : GesteTunnel
    /** Revenir au tunnel, ou le relancer tout de suite. */
    data object Reprendre : GesteTunnel
    data object Oublier : GesteTunnel
    /** Quitter le tunnel, puis faire ce geste (ouvrir Waze, Deezer…). */
    data class EnDirect(val geste: GesteAutoradio) : GesteTunnel
}

/** Ce que le tunnel change aux gestes : dedans, rien n'est joignable sauf Igor. Pur (ReglesTunnelTest). */
object ReglesTunnel {
    private const val DETAIL = "a besoin d'Internet. Le tunnel se coupe entièrement : Igor sera hors ligne (voix, musique, trajet) jusqu'à « Revenir », en haut de l'écran."

    /** Le tunnel est voulu : ouvrir une application d'Internet demande d'en sortir. */
    fun ferme(t: TunnelVu): Boolean = t.etat != EtatTunnel.Absent && t.etat != EtatTunnel.Direct

    fun question(g: GesteAutoradio, r: ReglagesAutoradio): Confirmation? = when {
        g == GesteTunnel.Oublier -> Confirmation(g, "Oublier ce tunnel ?", "Le fichier et sa clé s'effacent de l'autoradio, qui se relie alors comme avant. Il faudra importer le fichier de nouveau.", "Oublier")
        !ferme(r.tunnel) -> null
        g == GesteTunnel.Quitter -> Confirmation(g, "Quitter le tunnel ?", "Les autres applications retrouvent Internet. Igor sera hors ligne jusqu'à « Revenir », en haut de l'écran.", "Quitter")
        g is GesteAutoradio.Waze -> Confirmation(GesteTunnel.EnDirect(g), "Ouvrir Waze ?", "Waze $DETAIL", "Quitter le tunnel")
        g is GesteAutoradio.OuvrirApplication -> r.applications.firstOrNull { it.id == g.id && it.internet }?.let {
            Confirmation(GesteTunnel.EnDirect(g), "Ouvrir ${it.nom} ?", "${it.nom} $DETAIL", "Quitter le tunnel", Confirmation.AutreChoix("Ouvrir sans Internet", g))
        }
        else -> null
    }

    fun mot(e: EtatTunnel): String = when (e) {
        EtatTunnel.Absent -> "aucun"
        EtatTunnel.Autorisation -> "à autoriser"
        EtatTunnel.Connexion -> "connexion…"
        EtatTunnel.Connecte -> "relié à la maison"
        EtatTunnel.SansReseau -> "pas de réseau"
        EtatTunnel.HeureFausse -> "heure de l'autoradio à régler"
        EtatTunnel.Direct -> "quitté"
    }
}

/** Réglages › Tunnel vers la maison. */
@Composable
internal fun PageTunnel(v: Vue) {
    val t = v.reglages.tunnel
    Entete("Tunnel vers la maison", "Igor lance lui-même la liaison WireGuard, au démarrage et à chaque retour du réseau. Une fois établie, tout passe par elle, ou rien.")
    if (t.etat == EtatTunnel.Absent) {
        Groupe { Ligne("Fichier WireGuard", "à importer ›", detail = "le fichier « .conf » de l'autoradio, copié sur l'appareil ou une clé USB", onClick = { v.geste(GesteTunnel.Importer) }) }
        t.raison?.let { Texte(it, 17, Couleurs.ambre, modifier = Modifier.padding(top = 12.dp, start = 6.dp)) }
        return
    }
    val k = when (t.etat) { EtatTunnel.Connecte -> Couleurs.vert; EtatTunnel.Connexion -> Couleurs.pale; else -> Couleurs.ambre }
    Groupe {
        if (t.etat == EtatTunnel.Autorisation) Ligne("Accord d'Android", "à donner ›", detail = "une seule fois ; l'application WireGuard est à retirer ou à couper", couleurValeur = Couleurs.ambre, onClick = { v.geste(GesteTunnel.Autoriser) })
        else Ligne("État", ReglesTunnel.mot(t.etat), detail = t.raison.orEmpty(), couleurValeur = k)
        Filet()
        Ligne("Clé", "gardée sur l'autoradio, chiffrée")
    }
    Boutons {
        if (t.etat == EtatTunnel.Direct) Bouton("Revenir au tunnel", Icone.Verrou, Couleurs.vert) { v.geste(GesteTunnel.Reprendre) }
        else {
            Bouton("Relancer", Icone.Relire) { v.geste(GesteTunnel.Reprendre) }
            Bouton("Quitter le tunnel", Icone.HorsLigne, Couleurs.ambre) { v.geste(GesteTunnel.Quitter) }
        }
    }
    Boutons {
        Bouton("Changer de fichier", Icone.Usb) { v.geste(GesteTunnel.Importer) }
        Bouton("Oublier ce tunnel", Icone.Oublier, Couleurs.rouge) { v.geste(GesteTunnel.Oublier) }
    }
}
