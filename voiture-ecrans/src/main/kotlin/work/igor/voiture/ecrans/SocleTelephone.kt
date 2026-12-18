package work.igor.voiture.ecrans

/**
 * Le téléphone vu de l'autoradio, en mots (croquis 144) : sur le socle (charge sans fil), relié en Bluetooth seulement
 * (« hors du socle »), ou absent. Un téléphone ou un site plus ancien ne dit rien du socle : relié compte « sur le socle ».
 */
object SocleTelephone {
    enum class Ton { Vert, Ambre }
    data class Etat(val titre: String, val texte: String, val ton: Ton)

    fun etat(t: TelephoneVu?): Etat = when {
        t?.present != true -> Etat("● absent", "Posez le téléphone sur le socle", Ton.Ambre)
        t.socle == false -> Etat("● hors du socle", "Relié en Bluetooth, hors du socle", Ton.Ambre)
        else -> Etat("● sur le socle", "Téléphone relié", Ton.Vert)
    }
}
