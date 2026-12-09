---
description: Vérifier l'état du dépôt et de la dernière compilation, en peu de tokens
---
Lance `./build.sh test 2>&1 | grep -E 'FAIL|RESULT|Exception|Built'` et `gh run list -L 3`.
Résume en 3 lignes : vérifications, état de la CI, lien de la release `latest`. Ne lis aucun autre fichier.
