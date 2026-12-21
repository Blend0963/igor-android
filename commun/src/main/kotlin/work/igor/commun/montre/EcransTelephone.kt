package work.igor.commun.montre

/**
 * Les écrans de l'application Igor qu'Igor Sport ouvre par leur nom (le module de la carte ne voit pas le téléphone) :
 * envoyer un GPX à la montre, ajouter les photos d'une sortie. Les noms vivent ici, une seule fois.
 */
object EcransTelephone {
    const val ENVOI_GPX = "work.igor.telephone.montre.EnvoiParcoursActivity"
    const val PHOTOS = "work.igor.telephone.montre.PhotosSortieActivity"
    const val EXTRA_SEANCE = "seance"
    const val EXTRA_DEBUT = "debut"
    const val EXTRA_DUREE = "duree"
    const val EXTRA_DEJA = "deja"
}
