---
description: Réaliser une étape du cahier (un jalon ou une partie de jalon) de façon économe
argument-hint: <ce qu'il faut faire>
---
Étape demandée : $ARGUMENTS

1. Lis `NOTES.md` (court) ; ne relis pas tout le code : la carte est dans CLAUDE.md.
2. Écris un plan de 5 lignes maximum, puis code directement (pas d'attente de validation si l'étape est claire).
3. API du jeu : `tools/api.sh` d'abord, `tools/src.sh -g` ensuite. Jamais de clone de Mindustry.
4. Ajoute ou adapte les vérifications dans `tests/servertest/` pour ce qui est testable sans affichage.
5. `./build.sh test` doit passer. Captures (`tools/ui-shots.sh`) seulement si l'interface a changé.
6. Branche `etape/<nom-court>`, commit, push, PR courte (titre + 5 lignes).
7. Ajoute UNE ligne à `NOTES.md` : date · étape · résultat · à tester sur S25.
8. Réponse finale : ce qui a changé (2 lignes) + quoi tester sur le S25 (3 à 5 points). Rien d'autre.
