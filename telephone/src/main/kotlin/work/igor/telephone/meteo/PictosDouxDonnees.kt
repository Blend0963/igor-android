package work.igor.telephone.meteo

// Fabriqué par telephone/outils/pictos_doux.py depuis le croquis 166 (famille « Doux », svg/doux et svg/doux/mini) :
// ne pas modifier à la main. Repère 64 × 64, couleurs du fond sombre.
internal object PictosDouxDonnees {
    val riches: Map<SorteCiel, List<FormeDoux>> = mapOf(
        SorteCiel.SOLEIL to listOf(
            FormeDoux(TraceDoux.Cercle(32f, 32f, 34.5f), remplissage = PeintureDoux.Radiale(0.5f, 0.5f, 0.5f, listOf(ArretDoux(0.45f, 0x73E2A94AL), ArretDoux(1f, 0x00E2A94AL)))),
            FormeDoux(TraceDoux.Cercle(32f, 32f, 15f), remplissage = PeintureDoux.Radiale(0.4f, 0.35f, 0.7f, listOf(ArretDoux(0f, 0xFFF8DC9CL), ArretDoux(1f, 0xFFE2A94AL)))),
        ),
        SorteCiel.LUNE to listOf(
            FormeDoux(TraceDoux.Cercle(30f, 33f, 30.4f), remplissage = PeintureDoux.Radiale(0.5f, 0.5f, 0.5f, listOf(ArretDoux(0.4f, 0x4CD9D2C4L), ArretDoux(1f, 0x00D9D2C4L)))),
            FormeDoux(TraceDoux.Chemin("M28.08 14.1A19 19 0 1 0 47.7 39.92A16.34 16.34 0 0 1 28.08 14.1z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 1f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFD9D2C4L)))),
            FormeDoux(TraceDoux.Chemin("M51 9Q51 13 55 13Q51 13 51 17Q51 13 47 13Q51 13 51 9z"), remplissage = PeintureDoux.Uni(0xFFD9D2C4L)),
            FormeDoux(TraceDoux.Chemin("M55 27.4Q55 30 57.6 30Q55 30 55 32.6Q55 30 52.4 30Q55 30 55 27.4z"), remplissage = PeintureDoux.Uni(0xFFD9D2C4L)),
        ),
        SorteCiel.PEU_NUAGEUX to listOf(
            FormeDoux(TraceDoux.Cercle(23f, 22f, 25.3f), remplissage = PeintureDoux.Radiale(0.5f, 0.5f, 0.5f, listOf(ArretDoux(0.45f, 0x73E2A94AL), ArretDoux(1f, 0x00E2A94AL)))),
            FormeDoux(TraceDoux.Cercle(23f, 22f, 11f), remplissage = PeintureDoux.Radiale(0.4f, 0.35f, 0.7f, listOf(ArretDoux(0f, 0xFFF8DC9CL), ArretDoux(1f, 0xFFE2A94AL)))),
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 12f, ty = 14f, echelle = 0.82f),
        ),
        SorteCiel.PEU_NUAGEUX_NUIT to listOf(
            FormeDoux(TraceDoux.Cercle(22f, 22f, 20.8f), remplissage = PeintureDoux.Radiale(0.5f, 0.5f, 0.5f, listOf(ArretDoux(0.4f, 0x4CD9D2C4L), ArretDoux(1f, 0x00D9D2C4L)))),
            FormeDoux(TraceDoux.Chemin("M20.68 9.07A13 13 0 1 0 34.11 26.73A11.18 11.18 0 0 1 20.68 9.07z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 1f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFD9D2C4L)))),
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 12f, ty = 14f, echelle = 0.82f),
        ),
        SorteCiel.NUAGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFF8A8379L), ArretDoux(1f, 0xFF4A4540L))), opacite = 0.9f, tx = 26f, ty = 2f, echelle = 0.55f),
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = -2f, ty = 8f, echelle = 1f),
        ),
        SorteCiel.BROUILLARD to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), opacite = 0.8f, tx = 4f, ty = -6f, echelle = 0.85f),
            FormeDoux(TraceDoux.Chemin("M10 42H54"), remplissage = null, trait = PeintureDoux.Uni(0xD9ECE7DEL), epaisseur = 5f),
            FormeDoux(TraceDoux.Chemin("M16 50H48"), remplissage = null, trait = PeintureDoux.Uni(0xA6ECE7DEL), epaisseur = 5f),
            FormeDoux(TraceDoux.Chemin("M10 58H40"), remplissage = null, trait = PeintureDoux.Uni(0x73ECE7DEL), epaisseur = 5f),
        ),
        SorteCiel.BRUINE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Cercle(22f, 50f, 2.4f), remplissage = PeintureDoux.Uni(0xFF59D0E0L)),
            FormeDoux(TraceDoux.Cercle(33f, 54f, 2.4f), remplissage = PeintureDoux.Uni(0xFF59D0E0L)),
            FormeDoux(TraceDoux.Cercle(44f, 50f, 2.4f), remplissage = PeintureDoux.Uni(0xFF59D0E0L)),
        ),
        SorteCiel.PLUIE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M22 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M33 49c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M44 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
        ),
        SorteCiel.FORTE_PLUIE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFF8A8379L), ArretDoux(1f, 0xFF4A4540L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M18 44c3.3 5.5 4.95 8.25 0 11c-4.95 -2.75 -3.3 -5.5 0 -11z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M27 49c3.3 5.5 4.95 8.25 0 11c-4.95 -2.75 -3.3 -5.5 0 -11z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M36 44c3.3 5.5 4.95 8.25 0 11c-4.95 -2.75 -3.3 -5.5 0 -11z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M45 49c3.3 5.5 4.95 8.25 0 11c-4.95 -2.75 -3.3 -5.5 0 -11z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
        ),
        SorteCiel.PLUIE_NEIGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M22 46l-2.7 9"), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 4f),
            FormeDoux(TraceDoux.Chemin("M28 56L38 56M30.5 51.67L35.5 60.33M35.5 51.67L30.5 60.33"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 2.4f),
            FormeDoux(TraceDoux.Chemin("M44 46l-2.7 9"), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 4f),
        ),
        SorteCiel.NEIGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M17 52L27 52M19.5 47.67L24.5 56.33M24.5 47.67L19.5 56.33"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 2.4f),
            FormeDoux(TraceDoux.Chemin("M28 56L38 56M30.5 51.67L35.5 60.33M35.5 51.67L30.5 60.33"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 2.4f),
            FormeDoux(TraceDoux.Chemin("M39 52L49 52M41.5 47.67L46.5 56.33M46.5 47.67L41.5 56.33"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 2.4f),
        ),
        SorteCiel.GRELE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Cercle(22f, 51f, 3.4f), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 2.4f),
            FormeDoux(TraceDoux.Cercle(33f, 55f, 3.4f), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 2.4f),
            FormeDoux(TraceDoux.Cercle(44f, 51f, 3.4f), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 2.4f),
        ),
        SorteCiel.ORAGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFF8A8379L), ArretDoux(1f, 0xFF4A4540L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M33 38l-8 13h7l-4 11l11-15h-7l4-9z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFF8DC9CL), ArretDoux(1f, 0xFFE2A94AL)))),
        ),
        SorteCiel.VENT to listOf(
            FormeDoux(TraceDoux.Chemin("M8 22h28a7 7 0 1 0-7-7"), remplissage = null, trait = PeintureDoux.Uni(0xFF9A948AL), epaisseur = 4.5f),
            FormeDoux(TraceDoux.Chemin("M8 34h40a7 7 0 1 1-7 7"), remplissage = null, trait = PeintureDoux.Uni(0xCC9A948AL), epaisseur = 4.5f),
            FormeDoux(TraceDoux.Chemin("M8 46h22"), remplissage = null, trait = PeintureDoux.Uni(0x999A948AL), epaisseur = 4.5f),
        ),
    )
    val minis: Map<SorteCiel, List<FormeDoux>> = mapOf(
        SorteCiel.SOLEIL to listOf(
            FormeDoux(TraceDoux.Chemin("M50 32L55 32M44.73 44.73L48.26 48.26M32 50L32 55M19.27 44.73L15.74 48.26M14 32L9 32M19.27 19.27L15.74 15.74M32 14L32 9M44.73 19.27L48.26 15.74"), remplissage = null, trait = PeintureDoux.Uni(0xFFE2A94AL), epaisseur = 5f),
            FormeDoux(TraceDoux.Cercle(32f, 32f, 14f), remplissage = PeintureDoux.Radiale(0.4f, 0.35f, 0.7f, listOf(ArretDoux(0f, 0xFFF8DC9CL), ArretDoux(1f, 0xFFE2A94AL)))),
        ),
        SorteCiel.LUNE to listOf(
            FormeDoux(TraceDoux.Chemin("M27.77 11.11A22 22 0 1 0 50.49 41.01A18.919999999999998 18.919999999999998 0 0 1 27.77 11.11z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 1f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFD9D2C4L)))),
        ),
        SorteCiel.PEU_NUAGEUX to listOf(
            FormeDoux(TraceDoux.Chemin("M38 22L43 22M33.61 32.61L37.14 36.14M23 37L23 42M12.39 32.61L8.86 36.14M8 22L3 22M12.39 11.39L8.86 7.86M23 7L23 2M33.61 11.39L37.14 7.86"), remplissage = null, trait = PeintureDoux.Uni(0xFFE2A94AL), epaisseur = 5f),
            FormeDoux(TraceDoux.Cercle(23f, 22f, 11f), remplissage = PeintureDoux.Radiale(0.4f, 0.35f, 0.7f, listOf(ArretDoux(0f, 0xFFF8DC9CL), ArretDoux(1f, 0xFFE2A94AL)))),
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 12f, ty = 14f, echelle = 0.82f),
        ),
        SorteCiel.PEU_NUAGEUX_NUIT to listOf(
            FormeDoux(TraceDoux.Chemin("M20.48 7.08A15 15 0 1 0 35.97 27.46A12.9 12.9 0 0 1 20.48 7.08z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 1f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFD9D2C4L)))),
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 12f, ty = 14f, echelle = 0.82f),
        ),
        SorteCiel.NUAGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = -3f, ty = 4f, echelle = 1.1f),
        ),
        SorteCiel.BROUILLARD to listOf(
            FormeDoux(TraceDoux.Chemin("M8 24H56"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 6f),
            FormeDoux(TraceDoux.Chemin("M14 36H50"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 6f),
            FormeDoux(TraceDoux.Chemin("M8 48H44"), remplissage = null, trait = PeintureDoux.Uni(0xFFECE7DEL), epaisseur = 6f),
        ),
        SorteCiel.BRUINE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Cercle(26f, 50f, 3.4f), remplissage = PeintureDoux.Uni(0xFF59D0E0L)),
            FormeDoux(TraceDoux.Cercle(40f, 50f, 3.4f), remplissage = PeintureDoux.Uni(0xFF59D0E0L)),
        ),
        SorteCiel.PLUIE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M26 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M40 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
        ),
        SorteCiel.FORTE_PLUIE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFF8A8379L), ArretDoux(1f, 0xFF4A4540L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M22 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M33 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
            FormeDoux(TraceDoux.Chemin("M44 44c3 5 4.5 7.5 0 10c-4.5 -2.5 -3 -5 0 -10z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFA6ECF4L), ArretDoux(1f, 0xFF3FB4C8L)))),
        ),
        SorteCiel.PLUIE_NEIGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M26 46l-3 10"), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 6f),
            FormeDoux(TraceDoux.Cercle(40f, 51f, 4.2f), remplissage = PeintureDoux.Uni(0xFFECE7DEL)),
        ),
        SorteCiel.NEIGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Cercle(26f, 51f, 4.2f), remplissage = PeintureDoux.Uni(0xFFECE7DEL)),
            FormeDoux(TraceDoux.Cercle(40f, 51f, 4.2f), remplissage = PeintureDoux.Uni(0xFFECE7DEL)),
        ),
        SorteCiel.GRELE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFFAF7F1L), ArretDoux(1f, 0xFFABA397L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Cercle(26f, 51f, 4.4f), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 3f),
            FormeDoux(TraceDoux.Cercle(40f, 51f, 4.4f), remplissage = null, trait = PeintureDoux.Uni(0xFF59D0E0L), epaisseur = 3f),
        ),
        SorteCiel.ORAGE to listOf(
            FormeDoux(TraceDoux.Chemin("M16 48a10 10 0 0 1 0-20a15 15 0 0 1 28-2a11 11 0 0 1 4 22z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFF8A8379L), ArretDoux(1f, 0xFF4A4540L))), tx = 0f, ty = -8f, echelle = 1f),
            FormeDoux(TraceDoux.Chemin("M33 38l-8 13h7l-4 11l11-15h-7l4-9z"), remplissage = PeintureDoux.Lineaire(0f, 0f, 0f, 1f, listOf(ArretDoux(0f, 0xFFF8DC9CL), ArretDoux(1f, 0xFFE2A94AL))), tx = -3f, ty = -3f, echelle = 1.1f),
        ),
        SorteCiel.VENT to listOf(
            FormeDoux(TraceDoux.Chemin("M8 22h28a7 7 0 1 0-7-7"), remplissage = null, trait = PeintureDoux.Uni(0xFF9A948AL), epaisseur = 6f),
            FormeDoux(TraceDoux.Chemin("M8 34h40a7 7 0 1 1-7 7"), remplissage = null, trait = PeintureDoux.Uni(0xCC9A948AL), epaisseur = 6f),
        ),
    )
}
