# Mindustry Industrial — mod Java

Factorio-like pacifique pour Mindustry **v160.8 officiel**, livré en mod (pas de fork).
Cahier des charges : https://claude.ai/artifact/KHLEpKCiRFphbFKvJP3ypC — jalons J0 → J9 (J0 à J6 faits ; suite détaillée en fin de `NOTES.md`).
Le développeur n'a qu'un téléphone (Galaxy S25 Ultra) : tout se compile et se teste via ce dépôt et GitHub Actions.
Répondre en français, court.

## Carte du code (≈ 400 lignes, tout lire est inutile)
- `src/industrial/IndustrialMod.java` — point d'entrée : crée la planète, l'arbre, les profils.
- `IndustrialPlanet.java` — Serpulo pacifique (règles, nettoyage des ennemis, bannissements).
- `CivilianFilter.java` — ce qui est civil / militaire.
- `IndustrialTechTree.java` — arbre miroir de Serpulo, nœuds détachés, progression sous `industrial-req-*`.
- `ResearchProfiles.java` — bascule profil classique ↔ industriel (cœur de la séparation).
- `Intermediates.java` — J3 et J5 : produits des paliers 1 et 2, leurs usines, déchets (résidus, eau sale), coûts industriels des bâtiments (table `costs`). `Assembler.java` — usine à recette au choix.
- `SectorRegions.java` — J1 et J6 : région de chaque secteur selon sa position et sa distance au départ (`distance()`), anciennes bases figées sous `industrial-kept-regions`.
- `Iridium.java` — J6 : minerai rare et sa foreuse. `WearDrill.java` — foreuse à un seul minerai qui use des outils.
- `Kits.java` — kits de construction : atelier, 3 niveaux, coûts en kits hors secteur de départ une fois le kit recherché (`refresh()` à chaque chargement et changement de profil).
- `RoutedPad.java` — J4.1 : rampe avec matériau et destination propres (clés `industrial-pad-*`). `ExportRoutes.java` — répartition des arrivées (`industrial-share-*`). `RoutesUI.java` — liste des rampes.
- `LogisticsNetwork.java` — J4.2 : instantané des liaisons entre secteurs (calcul, placement, alertes ; clés `industrial-landing-*`). `LogisticsMap.java` — carte logistique (dessin, gestes, panneau).
- `tests/servertest/` — 167 vérifications sur serveur sans affichage. `tests/uitest/` — pilote du client pour captures.

## Commandes (préférer ces scripts à l'exploration)
- `./build.sh test` — compile + 167 vérifications (~1 min). À lancer avant tout push.
- `tools/api.sh <classe> [motif]` — signatures d'une classe du jeu, depuis le jar. **Premier réflexe pour l'API.**
- `tools/src.sh [-g motif] <chemin>` — un fichier source officiel, mis en cache. Ne jamais cloner Mindustry (2 Go).
- `tools/ui-shots.sh` — captures du vrai client (Xvfb). Seulement si l'interface change ; ne regarder que les captures utiles.

## Économie de quota (règles)
- Lire le minimum : `grep -n`, plages de lignes, `tools/api.sh -g`. Pas de fichiers entiers sans raison.
- Ne jamais afficher de logs complets : filtrer (`grep -E 'FAIL|RESULT|Exception'`, `tail -20`).
- Pas de rapports longs : une ligne par étape dans `NOTES.md`, c'est tout.
- Une étape = une branche + une PR courte. Pas de sous-agents sauf demande explicite.
- Ne pas relire ce qui vient d'être écrit ; ne pas re-vérifier ce que `build.sh test` vérifie déjà.

## Pièges connus
- L'environnement cloud bloque Maven Central et Gradle : on compile avec `javac` contre `Mindustry.jar` (releases GitHub, accessibles). Le dex Android (`d8`) n'existe que dans GitHub Actions.
- `UnlockableContent.unlocked` est `protected` : passer par `Reflect.set`.
- Le constructeur `TechNode` s'inscrit dans `TechTree.all` et écrase `content.techNode` : restaurer après coup (voir `IndustrialTechTree.load`).
- `Block.isVisible()` exige `shownPlanets` contenant la planète : `root.addPlanet(planet)`.
- Le client desktop lit `user.home` Java, pas `$HOME` : `-Duser.home=…`.
- Ne jamais écrire dans les clés natives `*-unlocked` / `req-*` depuis le profil industriel.

## Livraison
Push sur `main` → Actions compile (+ dex), lance les vérifications, publie `Releases → latest`
(lien fixe : https://github.com/Ankool29/Mindustry-Industrial-Mod/releases/download/latest/mindustry-industrial.jar).
Fin de chaque étape : dire au développeur quoi tester sur le S25, en 3 à 5 points.
