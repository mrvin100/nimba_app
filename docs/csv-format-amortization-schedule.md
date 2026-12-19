# Format du fichier d'échéancier — Tableau d'amortissement (NIMBA-14, NIMBA-87)

Spécification figée du fichier CSV d'upload de l'échéancier. Le parseur (NIMBA-15)
et les analystes DRI partagent cette référence unique. Document métier complet :
`nimba-tableau-amortissement-trades-fiche-metier.md`.

## Fichiers acceptés (NIMBA-87)

L'analyste dépose soit le classeur lui-même, soit un export « Enregistrer sous » d'Excel
2013, 2016, 2019 ou Microsoft 365. Le type de fichier se reconnaît à son contenu, pas à son
extension.

| Fichier | Encodage | Séparateur |
|---|---|---|
| CSV UTF-8 (délimité par des virgules) | UTF-8 avec BOM | `;` ou `,` selon les paramètres régionaux |
| CSV (délimité par des virgules / séparateur point-virgule) | Windows-1252 (ANSI) | `;` ou `,` |
| CSV Macintosh | Mac Roman, fins de ligne CR | `;` ou `,` |
| CSV MS-DOS | OEM 850 | `;` ou `,` |
| Texte (séparateur : tabulation) | Windows-1252 (ANSI) | tabulation |
| Texte Unicode | UTF-16 avec BOM | tabulation |
| Classeur Excel (.xlsx) | — | — |
| Classeur Excel 97-2003 (.xls) | — | — |

- **Encodage :** un BOM décide (UTF-8, UTF-16). Sinon le lecteur essaie, dans cet ordre et
  sans tolérer d'octet invalide, UTF-8, Windows-1252, OEM 850 puis Mac Roman, et retient le
  premier qui fait apparaître l'en-tête du tableau. Un fichier qu'aucun ne lit est rejeté
  avec un message explicite.
- **Séparateur de colonnes :** point-virgule `;` (forme canonique des fichiers d'exemple).
  La virgule `,`, la tabulation et la barre verticale `|` sont aussi acceptées : le lecteur
  essaie les séparateurs présents dans les 40 premières lignes non vides, du plus fréquent
  au moins fréquent, et retient le premier qui fait apparaître l'en-tête du tableau (un bloc
  de paramètres clairsemé au-dessus du tableau ne le trompe donc pas). Avec la virgule comme
  séparateur, une virgule dans un montant est un séparateur de milliers.
- **Classeur :** la feuille lue est la première qui contient l'en-tête du tableau. Un TA à
  plusieurs durées (« 12 Mois », « 24 Mois »…) se lit feuille par feuille : le paramètre
  `sheet` de l'aperçu et de l'upload choisit la feuille, et l'aperçu renvoie la liste des
  feuilles. Les cellules numériques sont lues à leur valeur exacte, les cellules date
  comme des dates, les formules par leur dernier résultat enregistré ; une cellule en
  erreur (`#REF!`, `#DIV/0!`…) rejette la ligne en citant l'erreur. Un classeur protégé
  par mot de passe est rejeté avec un message.
- **Ce que l'aperçu affiche :** le format reconnu, l'encodage, le séparateur et la feuille
  lue (champ `source` de la réponse), pour que l'analyste voie comment son fichier a été
  compris.

## Conventions

- **Format de date :** `JJ/MM/AAAA` (canonique) ; `M/J/AAAA` (export Excel anglais, choisi
  quand il donne une progression mensuelle cohérente) et `AAAA-MM-JJ` sont aussi acceptés.
- **Séparateur décimal des montants :** le point `.` est la forme canonique des fichiers
  d'exemple ; le parseur accepte aussi la virgule décimale (`,`) par tolérance.
- **En-tête :** une ligne d'en-tête portant les 12 colonnes ci-dessous est obligatoire ;
  l'ordre des colonnes n'est pas significatif. Les intitulés français du TA (« N° »,
  « Date », « Intérêt », « Loyer HT »…) sont reconnus comme les noms snake_case, après mise
  en minuscules et retrait des accents et de la ponctuation. Les lignes de paramètres
  au-dessus de l'en-tête et une ligne TOTAL en fin de tableau sont ignorées.
- **Ligne TOTAL :** facultative et ignorée. La somme des `loyer_ttc` (hors VR) est
  recalculée et affichée comme donnée de contrôle.

## Les 12 colonnes (dans l'ordre canonique)

| # | En-tête | Type | Obligatoire | Description |
|---|---|---|---|---|
| 1 | `numero_echeance` | texte | oui | Entier positif, ou la valeur littérale `VR` |
| 2 | `date_echeance` | date `JJ/MM/AAAA` | oui sauf ligne `VR` | Jour de l'échéance ; vide pour la VR |
| 3 | `interet` | montant | oui | Intérêt ; pour la VR, porte le montant de la valeur résiduelle |
| 4 | `equipement` | montant | oui | Quote-part équipement |
| 5 | `assurance` | montant | oui | Quote-part assurance |
| 6 | `tracking` | montant | oui | Quote-part tracking |
| 7 | `immatriculation` | montant | oui | Quote-part immatriculation |
| 8 | `capital` | montant | oui | = equipement + assurance + tracking + immatriculation |
| 9 | `loyer_ht` | montant | oui | = capital + interet |
| 10 | `taxes` | montant | oui | Taxes (TAF) |
| 11 | `loyer_ttc` | montant | oui | = loyer_ht + taxes — **montant du trade** |
| 12 | `capital_restant_du` | montant | non | Capital restant dû (collecté pour usage futur) |

## Règles de validation

- L'en-tête doit contenir les 12 colonnes obligatoires. Un fichier où aucune ligne ne les
  porte toutes rejette le fichier.
- Une colonne obligatoire vide, ou non numérique là où un nombre est attendu, rejette la
  ligne avec un message identifiant la ligne et la colonne.
- `numero_echeance` accepte les entiers positifs et la valeur littérale `VR`.
- Un fichier sans aucune ligne de données (en-tête seul) est rejeté.
- La cohérence arithmétique (colonnes 8/9/11) est vérifiée séparément (NIMBA-16), avec une
  tolérance d'arrondi ; la ligne `VR` est exclue de ces contrôles.

## Ligne VR (valeur résiduelle)

`numero_echeance` = `VR`, `date_echeance` vide. La colonne `interet` porte le montant de la
valeur résiduelle ; `equipement`, `assurance`, `tracking`, `immatriculation`, `capital`,
`loyer_ht` valent 0 ; `loyer_ttc` = VR + `taxes`.

## Fichiers d'exemple

- `examples/exemple-echeancier-valide.csv` — cas réel ETS OC ET FRÈRES : 24 échéances + 1
  ligne VR (25 lignes de données), arithmétiquement cohérent.
- `examples/exemple-echeancier-invalide.csv` — en-tête valide mais deux anomalies servant de
  fixtures de test : une colonne obligatoire vide (`capital` de la 2ᵉ ligne) et une
  incohérence arithmétique (`loyer_ttc` de la 3ᵉ ligne).
