# CollecteurLiens — TODO

Dépôt dédié : LethargicRunner/CollecteurLiens (ne contient QUE ce projet).

## Définition (validée avec Mat)
- Icône : feuille + entonnoir + lien (validée)
- Menu Partager d'Android : « Ajouter à ma liste » → enregistre le lien, bulle, on reste sur la page
- Par lien : adresse + date d'ajout + site d'origine
- Doublons : bulle « Déjà dans la liste », rien n'est ajouté, jamais exporté
- Fichier continu (liens.csv) + export à la demande (liens_AAAAMMJJ_HHMMSS.csv)
- Anciens liens : bouton « Archiver » déplace la liste vers l'archive (archive.csv)
- Tri : site d'origine, puis date, puis ordre alphabétique

## Hypothèses prises par Claude (à confirmer au test)
- « Anciens liens » = liens archivés ; un lien déjà archivé compte aussi comme doublon
- Date : du plus ancien au plus récent (le jour d'abord, puis l'alphabétique)
- Fichiers visibles dans Téléchargements/CollecteurLiens/ ; colonnes : lien,site,date (le lien est la 1re colonne)

## v0.2.0 — à tester
- [ ] L'icône s'affiche bien (feuille, entonnoir, lien)
- [ ] Le menu Partager affiche « Ajouter à ma liste »
- [ ] Partager un lien YouTube / TikTok : « ✓ Lien ajouté », on reste sur la page
- [ ] Repartager le même lien (aussi youtu.be vs youtube.com/watch) : « Déjà dans la liste »
- [ ] Téléchargements/CollecteurLiens/liens.csv se met à jour à chaque ajout
- [ ] Archiver : la liste passe dans l'archive, archive.csv se remplit
- [ ] Un lien archivé, repartagé : « Déjà dans la liste »
- [ ] Le tri est bon : site, puis date, puis alphabétique
- [ ] Le téléchargeur sait lire le CSV (il peut falloir ne lire que la 1re colonne)

## Plus tard
- [ ] Widget écran d'accueil (nombre de liens en attente)
- [ ] Envoi direct vers le téléchargeur sans passer par le fichier
