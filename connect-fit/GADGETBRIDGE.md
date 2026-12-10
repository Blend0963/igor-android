# connect-fit : ce qui vient de Gadgetbridge

Ce module lit les fichiers FIT de la montre pour Igor Connect. Le décodeur est repris de
[Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge), **commit `87c7c32a6a4aa63b61d88aa817d1063eef656ea7`**
(4 décembre 2026), sous licence GNU Affero General Public License version 3 ou ultérieure (texte complet : `LICENSE`).
Le module entier est sous cette licence.

Chaque fichier repris garde son en-tête de licence et porte la ligne
« Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect. ». Les paquets d'origine sont gardés
(`nodomain.freeyourgadget.gadgetbridge…`) pour comparer facilement avec Codeberg.

Chemins d'origine : `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/…` ; ici :
`src/main/java/nodomain/freeyourgadget/gadgetbridge/…`.

## Écrit pour Igor Connect

| Fichier | Rôle |
|---|---|
| `src/main/kotlin/work/igor/connect/fit/Lecteur.kt` | réécriture de `service/devices/garmin/fit/FitImporter.java` sans base : rend `Lu` (objets de `:connect-contrat`) |
| `src/main/java/…/compat/GarminUtils.java` | les deux conversions des semicercles de `service/devices/garmin/GarminUtils.java` (le reste demande Android et les protobufs) ; dans `compat/` pour ne pas cacher le fichier entier que reprend `:connect-garmin` |
| `src/test/kotlin/work/igor/connect/fit/FabriqueFit.kt` | fichiers FIT d'essai fabriqués avec l'encodeur repris (`FitFile`) ; les aides de la nuit brute viennent de `app/src/test/java/…/devices/garmin/GarminRawSleepFitImportTest.kt` |
| `src/test/kotlin/work/igor/connect/fit/LecteurTest.kt` | les essais |

## Les classes générées (FitCodeGen), reprises telles quelles

À ce commit, les messages, les énumérations et une partie des définitions de champs FIT **ne sont pas dans les sources** :
Gadgetbridge les fabrique à la construction (`FitCodeGenerator/`, `FitCodeGen.kt`) depuis
`FitCodeGenerator/src/main/resources/fit_profile.json`. Nous avons lancé ce générateur **sans le modifier**, avec pour
dossier « manuel » celui de ce module, et gardé sa sortie (le générateur n'est pas repris) :

- `service/devices/garmin/fit/NativeFITMessages.java` ;
- `service/devices/garmin/fit/messages/` : `FitRecordDataFactory.java` et 219 classes `Fit*.java` (trois s'appellent
  `AbstractFit*` parce qu'une classe manuelle les complète : `FitMonitoring`, `FitSleepDataRaw`, `FitStressLevel`) ;
- `service/devices/garmin/fit/enums/` : 87 énumérations (sans `FitDevice.java`, la liste des appareils Garmin, qui
  demande `model.DeviceType` et ne sert pas ici) ;
- `service/devices/garmin/fit/fieldDefinitions/` : `FieldDefinitions.java` et les `FieldDefinition<Énumération>.java`.

Pour refaire : `FitCodeGen <fit_profile.json> <sortie>/nodomain/freeyourgadget/gadgetbridge/service/devices/garmin/fit
connect-fit/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/garmin/fit`.

Seules modifications des fichiers générés : `enums/BatteryStatus.java`, `enums/ExerciseCategory.java`,
`enums/SwimStroke.java`, `enums/WaterType.java` : le libellé `R.string.x` (ressource Android) devient la chaîne `"x"`
(`label` est un `String`), sans `@StringRes` ni import de `R`.

## Fichiers manuels repris

Dossier `service/devices/garmin/fit/` :

| Fichier | Changement |
|---|---|
| `DevFieldDefinition.java`, `FieldDefinition.java`, `FieldDefinitionFactory.java`, `FieldInterface.java`, `FitDebug.java`, `FitFile.java`, `FitLocalMessageBuilder.java`, `FitRecordDataBuilder.java`, `NativeFITMessage.java`, `RecordData.java`, `RecordDefinition.java`, `RecordHeader.java` | aucun |
| `baseTypes/*.java` (8 fichiers) | aucun |
| `exception/FitParseException.java` | aucun |
| `fieldDefinitions/FieldDefinition{Alarm,Bool,DateTime,DayOfWeek,ExerciseCategory,FileType,LocalDateTime,Temperature}.java` | aucun |
| `fieldDefinitions/FieldDefinitionCoordinate.java` | importe `compat.GarminUtils` au lieu de `service.devices.garmin.GarminUtils` |
| `messages/FitMonitoring.java`, `messages/FitSleepDataRaw.java`, `messages/FitStressLevel.java` | aucun |
| `enums/EnumHelper.java` | sans Android : `getString(String label, Enum)` rend le nom de l'énumération (ce que Gadgetbridge fait quand la ressource manque) |
| `RawSleepStream.kt` | retirés : `ESTIMATED_SLEEP_DATA`, `stageSamples()`, `sleepEvents()` (lignes de la base greenDAO) ; le reste est inchangé |

Autres dossiers :

| Fichier | Changement |
|---|---|
| `service/devices/garmin/GarminByteBufferReader.java`, `ChecksumCalculator.java`, `FileType.java`, `GarminTimeUtils.java` | aucun |
| `service/devices/garmin/messages/MessageWriter.java` | aucun |
| `util/GBToStringBuilder.java`, `util/ArrayUtils.java` | aucun |
| `util/sleep/SleepLabels.kt`, `SleepMinute.kt`, `SleepStageEstimator.kt` | aucun (l'estimation des phases depuis les données brutes, octobre 2026) |

## Non repris

`FitImporter.java` (réécrit en `Lecteur.kt`), `FitAsyncProcessor.java`, `RawSleepNights.kt` (base de données),
`GpxRouteFileConverter.java`, `AntGadget.kt`, `workouts/`, `enums/GarminSport.java` (demande `model.ActivityKind` ;
le Lecteur traduit directement les numéros de sport FIT), les classes manuelles `messages/FitRecord.java`,
`messages/FitSession.java` (seulement des conversions vers `model.ActivityPoint`), `messages/FitWeatherConditions.java`,
`fieldDefinitions/FieldDefinitionWeatherAqi.java`, `FieldDefinitionWeatherStatus.java` (météo, M2 : le générateur
fournit alors leurs versions simples).

## Réécrit en Kotlin (parcours vers la montre)

`src/main/kotlin/work/igor/connect/fit/ParcoursFit.kt` réécrit `service/devices/garmin/fit/GpxRouteFileConverter.java`
et `util/gpx/GpxTurnDetector.java` (même commit) : mêmes enregistrements dans le même ordre (file_id de type parcours,
file_creator, course, lap, event START, records, event STOP_DISABLE_ALL après les records, course_point des virages),
même vitesse supposée (1,4 m/s), mêmes seuils de virage ; nom de produit « Igor » ; sans profondeur, température ni
vitesse ; ajout de la relecture (`relis`) avant tout envoi.

## Dépendances

`androidx.annotation:annotation-jvm` (les `@Nullable`, bibliothèque JVM sans Android), `org.slf4j:slf4j-api` (les
journaux du code repris ; sans liaison slf4j, rien n'est écrit), `org.apache.commons:commons-lang3`
(`StringUtils`, `ToStringBuilder`), `:connect-contrat`.

## Fichiers d'essai publics

`src/test/resources/fit/Settings2.fit` et `DeveloperData.fit` viennent de
[fitdecode](https://github.com/polyvertex/fitdecode) (commit `48b6554`, `tests/files/`, licence MIT), par les essais de
Gadgetbridge (`TestFitFileSettings2.fit`, `TestFitFileDevelopersField.fit`) ; `Settings2.txt` et `DeveloperData.txt`
sont les lectures attendues écrites par Gadgetbridge (`GarminSupportTest`).
