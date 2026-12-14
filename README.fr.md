# Journal chiffré

Un journal personnel libre pour celles et ceux qui écrivent des choses destinées à rester secrètes. Les entrées, les pratiques, les notes d'humeur, les modèles personnels et les étiquettes sont tous stockés chiffrés. Vous pouvez écrire à tout moment, même lorsque le journal est caché ; pour lire, il faut le mot de passe secret.

## Comment cela fonctionne

- À la première connexion, vous fixez un **mot de passe secret**. Par défaut, le journal propose une phrase aléatoire de six mots (≈77 bits) que vous retapez de mémoire. Un mot de passe personnel n'est accepté que s'il n'est pas plus faible (nbvcxz, à partir de 64 bits). Le mot de passe de connexion et le mot de passe secret sont deux choses différentes.
- Chaque utilisateur possède une paire de clés X25519.
  - **La clé publique** est stockée en clair. Chaque document est scellé avec elle : X25519 + HKDF-SHA256 + AES-256-GCM, avec une clé à usage unique nouvelle à chaque enregistrement. C'est pourquoi écrire ne demande aucun mot de passe.
  - **La clé privée** est enveloppée par une clé dérivée du mot de passe (Argon2id, 64 Mio, 3 passes). Elle ne sert qu'à la lecture et reste dans la mémoire du serveur tant que le journal est ouvert.
- Tout ce qui est personnel tient dans une ligne d'une seule table, `SEALED_DOCUMENT` : id, propriétaire, version et texte chiffré. Le type, les dates, les titres, les textes, les notes et les étiquettes sont tous à l'intérieur, et le texte en clair est complété jusqu'à un multiple de 512 octets.
- **« Tout cacher »** est un bouton rouge sur chaque écran, ainsi que `Ctrl+Maj+H`. Il efface la clé privée de la mémoire, et chaque onglet ouvert perd ce qu'il affichait.
- **Écrire à l'aveugle.** Tant que le journal est caché, vous pouvez créer des entrées, commencer des pratiques à partir de modèles intégrés ou partagés et noter votre humeur. Vous ne pourrez les lire qu'après « Ouvrir ».
- **Masquage progressif** (réglé dans les Paramètres, conservé dans le navigateur) :
  - le mode focus floute tout sauf le bloc en cours d'écriture ;
  - le rideau floute tout après 30 secondes d'inactivité ou dès que vous quittez l'onglet ; une touche ou un clic le lève ;
  - « Tout cacher » se déclenche tout seul après 5 minutes sans activité, avec un filet de sécurité de 15 minutes sur le serveur.
- Le navigateur ne reçoit rien de superflu :
  - le champ du mot de passe secret n'est pas reconnu comme un mot de passe, les navigateurs ne proposent donc pas de l'enregistrer (sans garantie) ;
  - la correction orthographique, la traduction de la page et l'historique des formulaires sont désactivés ;
  - les pages ne sont pas mises en cache ;
  - les en-têtes interdisent à la page elle-même la caméra, le microphone, la localisation et la capture d'écran (cela n'arrête pas les enregistreurs d'écran du système d'exploitation).

## Paranoïa

- **Mot de passe de panique.** Si l'on vous force à ouvrir le journal, saisissez-le à la place du mot de passe secret. Le journal est détruit en silence, un nouveau journal vide s'ouvre, et le mot de passe de panique en devient le mot de passe normal. Réserves :
  - les sauvegardes de la base contiennent toujours l'ancien journal (chiffré avec votre vrai mot de passe) ;
  - détruire des données sous la contrainte peut avoir des conséquences juridiques ;
  - le code est ouvert, celui qui vous contraint peut donc connaître la fonction.
- **Veille automatique.** Choisissez 7, 30 ou 90 jours : sans connexion pendant ce délai, le journal s'efface de lui-même. Chaque connexion et chaque « Ouvrir » relance le compte à rebours ; les Paramètres indiquent ce qu'il reste. L'heure de la dernière visite est stockée en clair.
- Le mot de passe de panique et la veille automatique ne sont visibles et modifiables que lorsque le journal est ouvert, et les retirer ou les changer exige le mot de passe secret. « Effacer le journal » ne demande aucun mot de passe : c'est la sortie pour qui l'a oublié. Ainsi, qui détient votre mot de passe de connexion peut effacer le journal, mais non le lire.
- **« Paranoïa totale »** (dans ce navigateur) :
  - le texte dans l'éditeur, les listes et les graphiques est toujours flouté, même pendant la frappe ; maintenez la souris sur un bloc ou Alt dans un champ pour lire ;
  - le mot de passe secret ne se saisit qu'avec un clavier à l'écran dont les touches sont rebattues après chaque appui, un enregistreur de frappe n'obtient donc rien ;
  - rideau après 10 secondes, « Tout cacher » après une minute.

  Un enregistreur d'écran voit malgré tout ce que vous choisissez de regarder, ainsi que les clics sur le clavier à l'écran. Contre un ordinateur compromis, seul un autre ordinateur sain protège vraiment.

## Démarrage

Java 21 et PostgreSQL 16 (ou Docker).

```bash
docker compose up -d diary-postgres      # base de données sur localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Autre port : `./gradlew bootRun --args='--server.port=8091'`. Réglages de la base : `main.datasource.*` ou variables d'environnement Spring. PostgreSQL uniquement.

Connexion par défaut `admin` / `admin`. L'administrateur crée les utilisateurs et accorde `ui-minimal`, `diary-user` et `diary-own-rows` ; `diary-user` ne peut exister sans `diary-own-rows`. Il n'y a pas d'inscription libre. Un utilisateur dont le journal n'est pas vide ne peut être supprimé : il l'efface d'abord dans les Paramètres.

Tests : `./gradlew test` (nécessite Docker).

## Avant de laisser entrer d'autres personnes

- Changez le mot de passe `admin` et retirez `ui.login.defaultUsername` / `ui.login.defaultPassword`.
- `admin` dispose d'un accès complet. Cela ne lui permet de lire le journal de personne, puisqu'il n'y a que du texte chiffré, mais qui exploite le serveur pourrait remplacer le logiciel. Faites confiance au serveur autant qu'à son exploitant.
- Pour la gestion des utilisateurs, créez un compte distinct avec `user-admin` et `user-admin-rows` : il n'accorde que les rôles du journal et ne peut toucher aux utilisateurs privilégiés.
- HTTPS uniquement (un proxy inverse tel que nginx ou Caddy). Derrière un proxy, mettez `server.forward-headers-strategy=native`, sinon la protection contre les tentatives de connexion voit tous les clients comme une seule IP.
- Sauvegardez la base ; les sauvegardes ne contiennent que du texte chiffré.

## Ce qui est protégé et ce qui ne l'est pas

**La cryptographie n'a fait l'objet d'aucun audit indépendant.** Le schéma est
bâti sur des primitives standard (X25519, HKDF-SHA256, AES-256-GCM, Argon2id) et
n'invente rien, mais il a été assemblé par une seule personne et relu par
personne d'autre. Avant de confier à ce journal quelque chose qui pourrait vous
mettre en danger réel, partez du principe qu'une erreur d'assemblage est
possible. La relecture et la critique du schéma sont les bienvenues.

**Protégé :**
- contre une fuite de la base, des sauvegardes et contre l'administrateur de l'installation : seul du texte chiffré est stocké ;
- contre un regard de passage : mode focus, rideau, « Tout cacher » ;
- contre l'altération de documents isolés : un texte chiffré est lié à sa ligne et à son propriétaire, un document déplacé ou modifié ne s'ouvre donc pas et est signalé comme endommagé. Une clé publique remplacée est repérée à l'« Ouvrir », réparée et signalée.

**Non protégé :**
- **le serveur tant que le journal est ouvert.** La clé privée et le texte déchiffré se trouvent dans la mémoire du serveur ; le chiffrement a lieu sur le serveur, non dans le navigateur ; Java ne peut garantir qu'aucune copie ne subsiste ;
- **un ordinateur compromis.** Les extensions du navigateur, les enregistreurs de frappe et les enregistreurs d'écran voient ce que vous voyez. Face à une menace sérieuse, utilisez un appareil distinct de confiance ou un système live tel que Tails, et un profil de navigateur sans extensions ;
- **ce que l'on peut faire à la base sans que cela se voie tant que le journal est caché :** ajouter un document falsifié (la clé publique est publique), rejouer une ancienne version, supprimer un document, remplacer la clé publique jusqu'au prochain « Ouvrir » ; ce qui est écrit à l'aveugle entre-temps peut être scellé pour quelqu'un d'autre ;
- **les métadonnées :** combien de documents vous avez, leur taille approximative (à 512 octets près) et quelles lignes ont changé entre deux sauvegardes ;
- **les modèles partagés** sont en clair, sans quoi personne ne les verrait. Les réponses qui s'y rapportent sont toujours chiffrées ;
- **la copie lisible** issue des Paramètres est du Markdown en clair sur votre ordinateur.

**Un mot de passe secret oublié ne peut être récupéré.** Il n'est stocké nulle part. Nous conseillons de ne pas le noter : un mot de passe écrit transforme un journal chiffré en journal de papier. « Effacer le journal », dans les Paramètres, supprime tout pour que vous puissiez recommencer.

## Export

- **Sauvegarde scellée**, disponible même lorsque le journal est caché : `keys.json` (clés et paramètres Argon2), `documents.json` (documents tels qu'ils sont stockés) et `FORMAT.txt` (comment les déchiffrer). Elle ne s'ouvre qu'avec le mot de passe secret et peut être conservée n'importe où.
- **Copie lisible** (Markdown) : seulement lorsque le journal est ouvert, avec un avertissement.

Il n'y a pas encore d'import ; le format y est prêt.

## Licences

- Mots anglais des phrases de passe : EFF Large Wordlist, CC BY 3.0.
- La liste russe est dérivée de FrequencyWords (Hermit Dave), CC BY-SA 4.0 ; voir `src/main/resources/com/company/diary/passphrase/README.md`.
- Le journal lui-même est distribué sous licence Apache 2.0, voir `LICENSE`.

---

**Autres langues:** [English](README.md) · [Русский](README.ru.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Italiano](README.it.md)
