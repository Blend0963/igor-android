package work.igor.voiture.ecrans

/**
 * Le téléphone vu de l'autoradio, en mots (croquis 144) : sur le socle (charge sans fil), relié en Bluetooth seulement
 * (le socle ne compte plus : relié suffit, demande du 20 déc.), ou absent. Un téléphone ou un site plus ancien ne dit rien du socle : relié compte « sur le socle ».
 */
object SocleTelephone {
    enum class Ton { Vert, Ambre }
    data class Etat(val titre: String, val texte: String, val ton: Ton)

    fun etat(t: TelephoneVu?): Etat = when {
        t?.present != true -> Etat("● absent", "Reliez le téléphone en Bluetooth", Ton.Ambre)
        t.socle == false -> Etat("● relié", "Relié en Bluetooth", Ton.Vert)
        else -> Etat("● sur le socle", "Téléphone relié", Ton.Vert)
    }
}
