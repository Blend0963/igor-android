package work.igor.voiture.releve

import java.io.File
import java.io.RandomAccessFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import work.igor.commun.voiture.CodeVu
import work.igor.commun.voiture.ReleveVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet
import work.igor.voiture.envoi.Charges

/**
 * Le relevé du trajet en cours, écrit sur le disque au fil de l'eau (croquis 245) : une ligne par seconde, les dernières
 * valeurs lues si elles sont fraîches. L'autoradio s'éteint avec le contact, sans prévenir : le fichier est vidé toutes les
 * [VIDE_MS] et peut finir au milieu d'une ligne (elle est alors ôtée).
 *
 * Un fichier par trajet : `<id>.cours`, puis `<id>.fini` quand [work.igor.voiture.trajet.SuiviTrajet] l'a rendu. Un trajet
 * trop court, qu'il ne rend pas, s'efface. Le même trajet repris après une coupure continue son fichier ; les secondes
 * manquantes sont des trous. Une panne du disque ne lève jamais d'erreur : des lignes manquent, la lecture continue.
 */
class EnregistreurReleve(private val dossier: File, private val horloge: Horloge, private val rapides: () -> Set<Int>) {
    private class Cours(val id: Long, val debut: Long, val fichier: File, var dernier: Int, var sur: Long, a: Long) {
        /** Quand la dernière ligne a été écrite, et quand le fichier a été vidé (temps écoulé). */
        var ligneA = a
        var videA = a
        /** Une ligne a été écrite depuis le démarrage. */
        var ecrit = false
        val tampon = StringBuilder()
        val codes = LinkedHashMap<String, CodeVu>()
    }

    private var cours: Cours? = null
    private var balaye = false
    /** Des codes apparus juste avant que le trajet parte (les défauts sont lus dès la connexion). */
    private val avant = LinkedHashMap<String, Pair<CodeVu, Long>>()

    /** Les mesures s'enregistrent en ce moment. */
    val enregistre: Boolean @Synchronized get() = cours?.let { it.ecrit && horloge.ecoule() - it.ligneA < RAPIDE_MS } == true

    /**
     * À appeler deux fois par seconde : [enCours], le trajet en cours ; [rendu], l'identifiant du dernier trajet rendu.
     * Vrai : un relevé vient de se finir, il peut partir.
     */
    @Synchronized fun seconde(enCours: Trajet?, rendu: Long?, mesures: Map<Int, Mesure>): Boolean {
        val id = enCours?.takeIf { it.active && it.id > 0 }?.id
        var fini = false
        if (!balaye || cours?.id != id) { cours?.let(::vide); cours = null; fini = range(id, rendu); balaye = true }
        if (id == null) return fini
        val mur = horloge.maintenant(); val ecoule = horloge.ecoule()
        val lignes = rapides()
        val valeurs = PIDS.mapNotNull { pid ->
            val m = mesures[pid]?.takeIf { it.valeur.isFinite() && Math.abs(it.valeur) < 1e6 } ?: return@mapNotNull null
            if (mur - m.a !in -RAPIDE_MS..(if (pid in lignes) RAPIDE_MS else LENTE_MS)) null
            else "${Charges.pidHex(pid)}=${Charges.nombre(Math.round(m.valeur * 10) / 10.0)}"
        }
        // Rien de lu : pas de ligne, le trou se fera de lui-même à la suivante.
        val c = cours ?: (if (valeurs.isEmpty()) return fini else ouvre(id, mur, ecoule) ?: return fini).also { cours = it }
        val i = if (valeurs.isEmpty()) null else rang(c, mur, ecoule)
        if (i != null && i < ReleveVoiture.LIGNES_MAX) {
            c.dernier = i; c.ligneA = ecoule; c.ecrit = true
            c.tampon.append(i).append(';').append(valeurs.joinToString(";")).append('\n')
        }
        if (ecoule - c.videA >= VIDE_MS) vide(c)
        return fini
    }

    /**
     * La ligne de cet instant, null : pas encore une nouvelle seconde. D'après l'heure, tant qu'elle avance sans saut ; une
     * horloge qui recule, se fige ou saute de plus de [TROU_MAX] s ne compte plus, le temps écoulé la remplace.
     */
    private fun rang(c: Cours, mur: Long, ecoule: Long): Int? {
        val parHeure = Math.floorDiv(mur - c.debut, ReleveVoiture.PAS_MS) - c.dernier
        val passe = (ecoule - c.ligneA) / ReleveVoiture.PAS_MS
        return when {
            parHeure in 1..TROU_MAX -> c.dernier + parHeure.toInt()
            passe >= 1 -> c.dernier + passe.coerceAtMost(TROU_MAX).toInt()
            else -> null
        }
    }

    /** Un code apparu (redonné avec sa trame figée, il remplace le premier). Sans trajet, il attend [AVANT_MS] qu'il en parte un. */
    @Synchronized fun code(c: CodeVu) {
        val k = cours
        if (k == null) { avant[c.code] = c to horloge.ecoule(); while (avant.size > ReleveVoiture.CODES_MAX) avant.remove(avant.keys.first()) } else { note(k, c); vide(k) }
    }

    /** Ce code est déjà dans le relevé en cours. */
    @Synchronized fun connu(code: String): Boolean = cours?.codes?.containsKey(code) == true || avant.containsKey(code)

    private fun note(k: Cours, c: CodeVu) {
        if (c.code !in k.codes && k.codes.size >= ReleveVoiture.CODES_MAX) return
        // L'heure du code reste sur celle des lignes, même si l'horloge a sauté.
        val ici = k.debut + k.dernier.coerceAtLeast(0) * ReleveVoiture.PAS_MS
        val a = k.codes[c.code]?.a ?: if (c.a in k.debut..ici + TROU_MAX * 1_000) c.a else ici
        val e = runCatching { ligne(c.copy(a = a)) }.getOrNull() ?: return
        k.codes[c.code] = c.copy(a = a)
        k.tampon.append("C;").append(e).append('\n')
    }

    /** Un code dans la forme du site ; null : il n'y serait pas lisible. */
    private fun ligne(c: CodeVu): String? {
        val e = ((Json.parseToJsonElement(ReleveVoiture(1, 1, 1, emptyMap(), listOf(c)).json()) as JsonObject)["codes"] as JsonArray)[0]
        return e.toString().takeIf { ReleveVoiture.code(e) != null }
    }

    private fun ouvre(id: Long, mur: Long, ecoule: Long): Cours? = runCatching {
        dossier.mkdirs()
        val f = File(dossier, "$id$COURS")
        val lu = f.takeIf { it.isFile }?.let(::relit)
        val c = if (lu != null) Cours(id, lu.debut, f, lu.dernier, lu.sur, ecoule).also { it.codes.putAll(lu.codes) } else {
            // Un trajet déjà vieux dont le début n'a pas été enregistré : le relevé part de maintenant.
            val debut = if (mur - id in 0..TROU_MAX * 1_000) id else mur.coerceAtLeast(1)
            Cours(id, debut, f, -1, 0, ecoule).also { it.tampon.append("$ENTETE;$id;$debut\n") }
        }
        avant.values.filter { ecoule - it.second <= AVANT_MS }.forEach { note(c, it.first) }
        avant.clear()
        vide(c)
        c
    }.getOrNull()

    /** Écrit pour de bon ce qui attend. Raté (disque plein) : retenté plus tard, à la suite de la dernière ligne sûre. */
    private fun vide(c: Cours) {
        c.videA = horloge.ecoule()
        if (c.tampon.isEmpty()) return
        val octets = c.tampon.toString().toByteArray()
        try {
            RandomAccessFile(c.fichier, "rw").use { r -> r.setLength(c.sur); r.seek(c.sur); r.write(octets); r.fd.sync() }
            c.sur += octets.size
            c.tampon.setLength(0)
        } catch (_: Exception) {
            if (c.tampon.length > TAMPON_MAX && c.sur > 0) c.tampon.setLength(0)
        }
    }

    /** Range les relevés des autres trajets : rendu, il attend de partir ; pas rendu (trop court, oublié), il s'efface. */
    private fun range(id: Long?, rendu: Long?): Boolean {
        var fini = false
        for (f in fichiers(COURS)) {
            val sien = f.name.removeSuffix(COURS).toLongOrNull()
            if (sien != null && sien == id) continue
            if (sien != null && sien == rendu && f.renameTo(File(dossier, "$sien$FINI"))) fini = true else f.delete()
        }
        finis().dropLast(GARDES).forEach(::efface)
        return fini
    }

    private fun fichiers(suffixe: String): List<File> = dossier.listFiles()?.filter { it.isFile && it.name.endsWith(suffixe) }.orEmpty()

    /** Les relevés à envoyer, du plus ancien au plus récent. */
    @Synchronized fun finis(): List<Long> = fichiers(FINI).mapNotNull { it.name.removeSuffix(FINI).toLongOrNull() }.sorted()

    @Synchronized fun efface(id: Long) { File(dossier, "$id$FINI").delete() }

    /** « Oublier cet appareil » : tous les relevés s'en vont, celui en cours compris. */
    @Synchronized fun oublie() { cours = null; avant.clear(); dossier.listFiles()?.forEach { it.delete() } }

    /** Un relevé fini ; null : vide ou illisible. */
    fun lit(id: Long): ReleveVoiture? = runCatching {
        val lu = relit(File(dossier, "$id$FINI"), garde = true) ?: return null
        val n = lu.dernier + 1
        if (n < 1) return null
        val colonnes = LinkedHashMap<String, Array<Double?>>()
        lu.lignes.forEach { (i, l) -> l.forEach { (pid, v) -> colonnes.getOrPut(pid) { arrayOfNulls(n) }[i] = v } }
        if (colonnes.isEmpty() && lu.codes.isEmpty()) return null
        ReleveVoiture(id, lu.debut, n, colonnes.toSortedMap(compareBy({ it.length }, { it })).mapValues { it.value.asList() }, lu.codes.values.sortedBy { it.a })
    }.getOrNull()

    private class Lu(val debut: Long, val dernier: Int, val sur: Long, val codes: Map<String, CodeVu>, val lignes: List<Pair<Int, List<Pair<String, Double>>>>)

    /** Relit un fichier jusqu'à sa dernière ligne entière ; une ligne abîmée est sautée. */
    private fun relit(f: File, garde: Boolean = false): Lu? {
        val octets = f.takeIf { it.length() <= FICHIER_MAX }?.readBytes() ?: return null
        val fin = octets.indexOfLast { it == '\n'.code.toByte() } + 1
        val lignes = String(octets, 0, fin).split('\n')
        val tete = lignes.first().split(';')
        if (tete.size != 3 || tete[0] != ENTETE) return null
        val debut = tete[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
        var dernier = -1
        val codes = LinkedHashMap<String, CodeVu>()
        val lues = ArrayList<Pair<Int, List<Pair<String, Double>>>>()
        for (l in lignes.drop(1)) {
            if (l.startsWith("C;")) { runCatching { ReleveVoiture.code(Json.parseToJsonElement(l.drop(2))) }.getOrNull()?.let { codes[it.code] = it }; continue }
            val p = l.split(';')
            val i = p[0].toIntOrNull()?.takeIf { it > dernier && it < ReleveVoiture.LIGNES_MAX && it - dernier <= SAUT_MAX } ?: continue
            dernier = i
            if (garde) lues += i to p.drop(1).mapNotNull { x -> x.substringBefore('=').takeIf { it in HEXAS }?.let { h -> x.substringAfter('=', "").toDoubleOrNull()?.takeIf(Double::isFinite)?.let { h to it } } }
        }
        return Lu(debut, dernier, fin.toLong(), codes, lues)
    }

    companion object {
        /** Charge, eau, collecteur, régime, vitesse, air d'admission, débit d'air, distance avec voyant, tension de l'adaptateur. */
        val PIDS = listOf(0x04, 0x05, 0x0B, 0x0C, 0x0D, 0x0F, 0x10, 0x21, 0x100)
        private val HEXAS = PIDS.map(Charges::pidHex).toSet()
        const val VIDE_MS = 10_000L
        /** Une mesure rapide est relue plusieurs fois par seconde ; une lente, toutes les 10 s. */
        const val RAPIDE_MS = 4_000L
        const val LENTE_MS = 25_000L
        /** Le plus long trou, en secondes : la pause qui ne finit pas un trajet, et le temps de reprendre. */
        const val TROU_MAX = 200L
        private const val SAUT_MAX = 2 * TROU_MAX.toInt()
        const val AVANT_MS = 2 * 60_000L
        /** Au-delà, les plus anciens relevés cèdent. */
        const val GARDES = 20
        private const val TAMPON_MAX = 64 * 1024
        private const val FICHIER_MAX = 16L * 1024 * 1024
        private const val ENTETE = "R1"
        private const val COURS = ".cours"
        private const val FINI = ".fini"
    }
}
