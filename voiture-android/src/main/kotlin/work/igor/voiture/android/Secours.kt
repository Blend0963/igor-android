package work.igor.voiture.android

/** Le Bluetooth de l'autoradio, quand l'adaptateur ne se laisse plus joindre. */
interface Secours {
    fun eteint(): Boolean
    suspend fun allume(): Boolean
    /** L'éteint et le rallume ; faux si Android refuse ou si un appel est en cours. */
    suspend fun relance(): Boolean
}

/**
 * Quand relancer le Bluetooth : l'adaptateur est toujours dans la voiture, donc s'il reste injoignable [APRES_ECHECS]
 * fois de suite pendant [APRES_MS], c'est le Bluetooth de l'autoradio qui est bloqué. Au plus une fois par [ECART_MS] et
 * [MAX] fois de suite : la relance coupe aussi un instant le téléphone. Un succès ou un réveil remet le compte à zéro.
 */
class RegleSecours {
    private var echecs = 0
    private var depuis = 0L
    private var derniere: Long? = null
    private var faites = 0

    @Synchronized fun rejoint() { echecs = 0; faites = 0 }
    @Synchronized fun reveil() { echecs = 0; faites = 0 }

    /** Une tentative ratée avant d'avoir parlé à l'adaptateur ; vrai s'il faut relancer le Bluetooth maintenant. */
    @Synchronized fun echoue(a: Long): Boolean {
        if (echecs++ == 0) depuis = a
        if (echecs < APRES_ECHECS || a - depuis < APRES_MS || faites >= MAX) return false
        derniere?.let { if (a - it < ECART_MS) return false }
        derniere = a
        faites++
        return true
    }

    companion object {
        const val APRES_ECHECS = 3
        const val APRES_MS = 45_000L
        const val ECART_MS = 5 * 60_000L
        const val MAX = 3
    }
}
