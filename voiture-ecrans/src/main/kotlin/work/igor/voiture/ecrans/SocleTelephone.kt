package work.igor.voiture.ecrans

/**
 * Le téléphone vu de l'autoradio, en mots (croquis 144) : sur le socle (charge sans fil), connecté en Bluetooth seulement
 * (le socle ne compte plus : connecté suffit, demande du 20 déc.), ou absent. Un téléphone ou un site plus ancien ne dit rien du socle : connecté compte « sur le socle ».
 */
object SocleTelephone {
    enum class Ton { Vert, Ambre }
    data class Etat(val titre: String, val texte: String, val ton: Ton)

    fun etat(t: TelephoneVu?): Etat = when {
        t?.present != true -> Etat("● non connecté", "À connecter en Bluetooth", Ton.Ambre)
        t.socle == false -> Etat("● connecté", "Connecté en Bluetooth", Ton.Vert)
        else -> Etat("● sur le socle", "Téléphone connecté", Ton.Vert)
    }
}
