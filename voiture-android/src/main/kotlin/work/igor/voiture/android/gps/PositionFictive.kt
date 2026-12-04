package work.igor.voiture.android.gps

import android.annotation.SuppressLint
import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.gps.DetailGps
import work.igor.voiture.gps.FournisseurFictif
import work.igor.voiture.gps.PosteGps
import work.igor.voiture.gps.RefusFictif

/**
 * La position donnée à Android comme son GPS (un fournisseur d'essai) : toutes les applications de l'autoradio (la
 * navigation…) la voient comme le GPS de l'appareil. Android ne le permet qu'à l'application choisie dans les options
 * pour les développeurs comme « application de position fictive ».
 *
 * C'est le SEUL endroit de l'application qui écrit le fournisseur d'essai, et il ne le fait que pour le [PosteGps]
 * (un par processus, [poste]) : le GPS USB et le relais du téléphone donnent leurs positions au poste, l'arbitre
 * choisit. Le fournisseur du réseau (Wi-Fi, antennes) n'est jamais touché : pendant que le récepteur cherche, les
 * applications gardent une position approchée.
 *
 * La position fusionnée de Google (question Q5 de la conception) n'est pas faite ici : elle demande la bibliothèque
 * `play-services-location` dans l'application.
 */
object PositionFictive {
    @Volatile private var lePoste: PosteGps? = null

    /** Le poste GPS de l'application : l'arbitre et l'écrivain, les mêmes pour le GPS USB et pour le relais. */
    fun poste(c: Context): PosteGps = lePoste ?: synchronized(this) {
        lePoste ?: PosteGps(Fournisseur(c.applicationContext)).also { lePoste = it }
    }

    /**
     * Une position donnée au poste, selon sa source (`Usb` ou `Telephone` ; les autres ne s'écrivent pas). Vrai si c'est
     * elle qu'Android a maintenant : faux si une source prioritaire a la main, ou si Android refuse.
     */
    fun donne(c: Context, p: PositionVoiture, detail: DetailGps = DetailGps.AUCUN): Boolean {
        val poste = poste(c)
        val maintenant = System.currentTimeMillis()
        val refus = when (p.source) {
            SourceGps.Usb -> poste.usb(p, detail, maintenant)
            SourceGps.Telephone -> poste.relais(p, detail, maintenant)
            else -> return false
        }
        return refus == null && poste.source == p.source
    }

    /** Tout est oublié et le GPS rendu à Android (son vrai récepteur). */
    fun rend(c: Context) {
        val poste = poste(c)
        val maintenant = System.currentTimeMillis()
        poste.oublieUsb(maintenant)
        poste.oublieRelais(maintenant)
    }

    /** Android marque-t-il cette position comme donnée par une application (fournisseur d'essai) ? */
    fun fictive(l: Location): Boolean {
        // Un autoradio qui ment sur sa version n'a pas le nouvel appel : l'ancien répond toujours.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { return l.isMock }
        @Suppress("DEPRECATION")
        return runCatching { l.isFromMockProvider }.getOrDefault(false)
    }

    private class Fournisseur(private val app: Context) : FournisseurFictif {
        private val lm: LocationManager? get() = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        private val gps = LocationManager.GPS_PROVIDER

        // Avant Android 12 les valeurs sont celles de Criteria (les mêmes nombres) : lint les lit comme les nouvelles.
        @SuppressLint("WrongConstant")
        override fun pose(): RefusFictif? {
            val lm = lm ?: return RefusFictif.Refusee("Cet appareil n'a pas de service de position.")
            return try {
                runCatching { lm.removeTestProvider(gps) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    lm.addTestProvider(gps, false, false, false, false, true, true, true,
                        ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE)
                } else {
                    @Suppress("DEPRECATION")
                    lm.addTestProvider(gps, false, false, false, false, true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE)
                }
                lm.setTestProviderEnabled(gps, true)
                null
            } catch (e: SecurityException) {
                RefusFictif.PasChoisie
            } catch (e: Exception) {
                RefusFictif.Refusee("Position fictive refusée par Android : ${e.message ?: "sans raison"}")
            }
        }

        override fun ecrit(p: PositionVoiture, detail: DetailGps, ageMs: Long): RefusFictif? {
            val lm = lm ?: return RefusFictif.Disparu
            val l = Location(gps).apply {
                latitude = p.lat
                longitude = p.lon
                accuracy = (detail.precision ?: PRECISION_INCONNUE).toFloat()
                // L'heure où elle a été prise, sur les horloges de cet appareil.
                time = System.currentTimeMillis() - ageMs
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - ageMs * 1_000_000
                detail.altitude?.let { altitude = it }
                detail.vitesse?.let { speed = it.toFloat() }
                detail.cap?.let { bearing = it.toFloat() }
                // Le récepteur USB seul dit ce qu'il vaut : ces précisions (API 26) aident la navigation à s'y fier.
                if (p.source == SourceGps.Usb) {
                    detail.vitesse?.let { speedAccuracyMetersPerSecond = 0.5f }
                    detail.cap?.let { bearingAccuracyDegrees = 5f }
                    detail.precision?.let { verticalAccuracyMeters = it.toFloat() * 1.5f }
                }
            }
            return try {
                lm.setTestProviderLocation(gps, l)
                null
            } catch (e: SecurityException) {
                RefusFictif.PasChoisie
            } catch (e: Exception) {
                // Le fournisseur a disparu entre-temps : remis à la position suivante.
                RefusFictif.Disparu
            }
        }

        override fun retire() {
            runCatching { lm?.removeTestProvider(gps) }
        }

        @SuppressLint("MissingPermission")
        override fun aNous(): Boolean = runCatching {
            val lm = lm ?: return@runCatching true
            lm.isProviderEnabled(gps) && lm.getLastKnownLocation(gps).let { it == null || fictive(it) }
        }.getOrDefault(true)
    }

    /** Sans précision connue : celle d'un GPS ordinaire en ville. */
    private const val PRECISION_INCONNUE = 10.0
}
