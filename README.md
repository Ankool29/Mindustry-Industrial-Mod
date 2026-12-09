# Mindustry Industrial (mod)

Mod Java pour Mindustry v160.8 qui ajoute **Serpulo industrielle** : une copie pacifique de Serpulo, façon Factorio.

- Ni vagues, ni bases ennemies, ni invasions ; tourelles et unités militaires interdites.
- **Recherche séparée** de la campagne classique : ses propres déblocages et sa propre progression.
- Secteurs et sauvegardes séparés (planète distincte).
- Aucun fichier du jeu modifié : le mod se met à jour indépendamment de Mindustry.

## Installer sur Android

1. Télécharger `mindustry-industrial.jar` depuis **Releases → latest**.
2. Mindustry → **Mods** → **Importer un mod** → **Importer depuis un fichier** → choisir le `.jar`.
3. Redémarrer le jeu, puis **Campagne** → liste des planètes → **Serpulo industrielle**.

## Comment la recherche est séparée

Le jeu enregistre les déblocages de façon globale. Le mod garde deux profils :

- **classique** : les clés natives du jeu, jamais modifiées par la campagne industrielle ;
- **industriel** : `industrial-unlocks-v1` et `industrial-req-*`.

Le profil industriel est chargé dans les objets du jeu uniquement quand on est sur la planète industrielle (en partie, sur la carte des planètes ou dans sa recherche). Tout déblocage écrit par le jeu pendant ce temps est immédiatement reporté dans le profil industriel et la clé classique est restaurée, même en cas de plantage.

## Développement

- `src/industrial/` : le mod. `tests/servertest/` : vérifications sur serveur sans affichage (jamais livrées).
- `./build.sh test` : compile contre le jeu officiel, ajoute le dex Android si le SDK est présent, lance les vérifications.
- Chaque push sur `main` compile dans GitHub Actions et met à jour la release `latest`.

## Travailler avec Claude Code

- `CLAUDE.md` : carte du code, commandes et règles d'économie, chargés automatiquement.
- `/etape <description>` : réalise une étape du cahier de bout en bout (code, vérifications, PR, ligne dans `NOTES.md`).
- `/verif` : état des vérifications et de la CI en trois lignes.
