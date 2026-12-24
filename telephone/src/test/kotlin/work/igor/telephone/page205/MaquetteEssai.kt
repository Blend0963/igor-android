package work.igor.telephone.page205

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import work.igor.commun.maquette.ImageMaquette
import work.igor.commun.maquette.PlanMaison
import work.igor.commun.maquette.RenduLogiciel
import work.igor.telephone.maquette.LocalDessinMaquette
import work.igor.telephone.maquette.LocalMaquettePrete
import work.igor.telephone.maquette.MaquettePrete

/**
 * La maquette dans les captures : une maison INVENTÉE (jamais le vrai plan), avec les appareils de la maison des essais, et le
 * rendu logiciel à la place d'OpenGL (Paparazzi n'a pas de carte graphique) : le même calcul, ligne pour ligne.
 */
internal object MaquetteEssai {
    private const val PLAN = """{"plan":{"v":1,"cadre":[100,100,900,1300],"hauteur":118,
      "murs":[[100,100,330,125],[730,100,900,125],[100,100,125,1300],[875,100,900,1300],[100,1275,900,1300],[125,690,520,715],[620,690,640,1000],[640,980,780,1000]],
      "fenetre":[330,100,730,125],"plante":[830,185],
      "meubles":[{"nom":"Canapé","boites":[[180,250,300,560,0,45,1.1],[180,250,215,560,45,80,1.1],[180,250,300,285,45,62,1.1],[180,525,300,560,45,62,1.1]]},{"nom":"Table","boites":[[360,330,470,480,30,38,1.5]]},
        {"nom":"Table à manger","boites":[[600,400,790,520,66,74,1.4],[640,340,690,385,0,46,1],[640,535,690,580,0,46,1]]},{"nom":"Meuble télé","boites":[[140,600,360,650,0,48,0.9]]},
        {"nom":"Lit","fixe":true,"boites":[[180,900,440,1200,0,50,1.2],[180,1180,440,1215,50,92,1.1]]},{"nom":"Armoire","boites":[[140,730,360,790,0,112,0.8]]},{"nom":"Cuisine","boites":[[815,720,872,1240,0,90,0.95]]},{"nom":"Bureau","boites":[[660,1180,800,1270,62,72,1.3]]}],
      "pieces":[{"nom":"Salon","boite":[125,125,875,690]}],
      "emplacements":{"light.light_1":{"x":420,"y":400,"z":100},"light.light_2":{"x":750,"y":860,"z":100},"light.light_3":{"x":690,"y":460,"z":100},"light.light_4":{"x":330,"y":1040,"z":95},
        "cover.cover_1":{"x":530,"y":140,"z":70},"fan.fan_1":{"x":800,"y":300,"z":60},"media_player.player_1":{"x":640,"y":200,"z":60},"media_player.player_2":{"x":250,"y":625,"z":90},"vacuum.vacuum_1":{"x":560,"y":1200,"z":20},
        "igor.voix":{"x":170,"y":170,"z":60}}},"rev":"0123456789abcdef"}"""
    val prete by lazy { MaquettePrete(PlanMaison.lis(PLAN)!!.plan!!) }

    /** Dessine à [l] × [h], calculé à la moitié puis agrandi : assez fin pour une capture, et vite fait. */
    val dessin = { m: MaquettePrete, im: ImageMaquette, l: Int, h: Int, vif: FloatArray, vif2: FloatArray ->
        val w = l * 3 / 4; val k = h * 3 / 4
        val px = RenduLogiciel(m.geometrie, m.lumiere, vif, vif2).dessine(im, m.cuites, w, k)
        Bitmap.createScaledBitmap(Bitmap.createBitmap(px, w, k, Bitmap.Config.ARGB_8888), l, h, true).asImageBitmap()
    }

    @Composable fun Avec(contenu: @Composable () -> Unit) = CompositionLocalProvider(LocalMaquettePrete provides prete, LocalDessinMaquette provides (dessin as (MaquettePrete, ImageMaquette, Int, Int, FloatArray, FloatArray) -> ImageBitmap), content = contenu)
}
