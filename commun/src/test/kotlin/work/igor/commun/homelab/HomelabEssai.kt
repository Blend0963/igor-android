package work.igor.commun.homelab

/** Un homelab INVENTÉ : aucun nom ni adresse de la vraie maison. */
object HomelabEssai {
    val REPONSE = """{"schema":{"internet":{"fibre":{"nom":"Internet","etat":"on","active":true,"debit":{"recu":36,"envoye":6},"delai":8,"perte":0},"mobile":{"nom":"4G","etat":"on","active":false,"debit":{"recu":0,"envoye":0}},"tunnel":{"nom":"Tunnel VPN","etat":"on","active":false,"debit":{"recu":0.4,"envoye":3.4}}},
      "routeur":{"nom":"OPNsense","debit":{"recu":36.4,"envoye":9.4},"refus":312,"cpu":18,"memoire":38},"equipements":[{"id":"r_commut","nom":"Commutateur","etat":"on"}],"wifi":{"n":11},
      "serveur":{"id":"h_serveur","nom":"serveur-1","etat":"on","cpu":34,"machines":3,"aVoir":1},
      "reseaux":[{"id":"10","nom":"Serveur","appareils":4,"debit":{"recu":25,"envoye":6}},{"id":"20","nom":"Postes","appareils":3,"debit":{"recu":6,"envoye":0.2}},{"id":"30","nom":"Objets","appareils":8,"debit":{"recu":0.1,"envoye":0.3}},{"id":"40","nom":"Vidéo","appareils":1,"debit":{"recu":0.2,"envoye":8}},{"id":"50","nom":"Invités","appareils":0,"debit":{"recu":0,"envoye":0}}],
      "echanges":[{"de":"vm-exemple","vers":"Internet","sous":"Serveur","internet":true,"debit":24},{"de":"Lampe un","vers":"vm-exemple","sous":"Objets","internet":false,"debit":0.3}]},
      "sources":{"reseau":"ok","proxmox":"ok","docker":"ok"},"resume":{"serveur":{"id":"h_serveur","cpu":34,"temperature":52},"bloques":312},
      "aVoir":[{"id":"h_calcul","titre":"vm-calcul travaille beaucoup","detail":"processeur","valeur":"86 %","genre":"machine"},{"titre":"2 conteneurs à mettre à jour","detail":"appli-une, appli-deux","genre":"maj","ids":["c1","c2"]},{"titre":"Nouvel appareil","detail":"Objets","genre":"appareil","ids":["a_neuf"]}],
      "zones":[{"id":"10","nom":"Serveur","numero":"10","passerelle":"192.0.2.1"},{"id":"20","nom":"Postes","numero":"20"},{"id":"30","nom":"Objets","numero":"30"},{"id":"40","nom":"Vidéo","numero":"40"},{"id":"50","nom":"Invités","numero":"50"}],
      "elements":[{"id":"h_serveur","nom":"serveur-1","type":"hote","zone":"10","etat":"on","cpu":34,"memoire":61,"infos":[],"actions":[{"ref":"c_000000000009","nom":"Redémarrer","genre":"bouton","coupe":true}]},
        {"id":"h_calcul","nom":"vm-calcul","type":"vm","zone":"10","hote":"h_serveur","etat":"alerte","cpu":86,"memoire":70,"infos":[],"actions":[]},
        {"id":"h_exemple","nom":"vm-exemple","type":"vm","zone":"10","hote":"h_serveur","etat":"on","cpu":34,"memoire":52,"adresse":"192.0.2.20","infos":[{"nom":"Disque","valeur":"41 %"}],"actions":[{"ref":"c_000000000001","nom":"Redémarrer","genre":"bouton","coupe":true},{"ref":"c_000000000002","nom":"Éteindre","genre":"bouton","coupe":true},{"ref":"c_000000000003","nom":"Démarrer au réveil","genre":"bascule","actif":true}],"dormantes":2},
        {"id":"h_atelier","nom":"vm-atelier","type":"vm","zone":"10","hote":"h_serveur","etat":"off","cpu":0,"infos":[],"actions":[{"ref":"c_000000000004","nom":"Démarrer","genre":"bouton"}]},
        {"id":"r_commut","nom":"Commutateur","type":"reseau","zone":"10","etat":"on","infos":[],"actions":[]},
        {"id":"a_lampe","nom":"Lampe un","type":"appareil","zone":"30","etat":"on","wifi":{"nom":"reseau-exemple","signal":-52},"infos":[],"actions":[]},
        {"id":"a_neuf","nom":"Appareil inconnu","type":"appareil","zone":"30","etat":"on","fabricant":"Exemple SA","infos":[],"actions":[]}],
      "tunnel":{"ref":"c_00000000000a","nom":"relancer","encours":false,"quand":1798490000000},
      "parefeu":[{"ref":"c_00000000000b","nom":"DNS","groupe":"Services","actif":true},{"ref":"c_00000000000c","nom":"Objets vers Internet","groupe":"Règles","actif":false}],
      "conteneurs":[{"id":"c1","nom":"appli-une","hote":"h_exemple","pile":"applis","etat":"on","cpu":1.5,"memoireMo":412,"redemarrages":0,"image":"exemple/une:1.2","majDispo":true,"actions":[{"ref":"c_00000000000d","nom":"Redémarrer","genre":"bouton","coupe":true}]},
        {"id":"c2","nom":"appli-deux","hote":"h_exemple","pile":null,"etat":"alerte","cpu":null,"memoireMo":null,"redemarrages":7,"image":null,"majDispo":true,"actions":[]},
        {"id":"c3","nom":"appli-trois","hote":"h_exemple","pile":null,"etat":"off","cpu":null,"memoireMo":null,"redemarrages":null,"image":null,"majDispo":false,"actions":[]}],
      "docker":[{"hote":"h_exemple","imagesOctets":12400000000,"volumesOctets":null,"nettoyer":{"ref":"c_00000000000e","nom":"Nettoyer les images","genre":"bouton","coupe":true}}],
      "proxmox":[{"hote":"serveur-1","stockages":[{"nom":"disque-1","utilise":412000000000,"total":1000000000000}],"sauvegarde":{"quand":1798510000000,"ok":true}}],
      "dnsReglages":{"protection":{"ref":"c_00000000000f","nom":"Protection","genre":"bascule","actif":true},"reglages":[{"ref":"c_000000000010","nom":"Navigation sûre","genre":"bascule","actif":false}],"pause":{"possible":true,"jusqua":null}},
      "coupures":[{"zone":"30","action":{"ref":"c_000000000011","nom":"Couper Internet","genre":"bascule","actif":false,"coupe":true}}],"nouveaux":["a_neuf"]}"""
    val h get() = Homelab.lis(REPONSE)
    /** [n] serveurs, et [m] machines réparties entre eux. */
    fun avecServeurs(n: Int, m: Int) = h.let { h ->
        val s = (1..n).map { ServeurLab("h_s$it", "serveur-$it", EtatLab.MARCHE, 20, m / n, 0) }
        h.copy(schema = h.schema!!.copy(serveurs = s), elements = s.map { ElementLab(it.id, it.nom, TypeLab.HOTE, it.etat) } + (0 until m).map { ElementLab("h_m$it", "vm-numero-$it", TypeLab.VM, EtatLab.MARCHE, hote = "h_s${it % n + 1}", cpu = it * 3.0) })
    }
    val REGLES = """{"etat":"ok","zones":[{"id":"10","nom":"Serveur"},{"id":"30","nom":"Objets"}],"cases":[{"de":"10","vers":"30","etat":"tout","detail":[],"refus":0},{"de":"30","vers":"10","etat":"partie","detail":["Port 8123 vers vm-exemple"],"refus":212},{"de":"30","vers":"internet","etat":"bloque","detail":[],"refus":0},{"de":"10","vers":"internet","etat":"nouveau-mot","detail":[],"refus":0}]}"""
}
