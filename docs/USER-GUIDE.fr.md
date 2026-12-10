# Layout Designer : guide de l'utilisateur

Le Layout Designer met en page la fiche d'une table EBX par glisser-déposer, sans code ni compilation. Il est réservé
aux administrateurs. Les utilisateurs métier n'en voient que le résultat : la fiche de la table.

## 1. Commencer une mise en page

**Depuis la liste des mises en page** : la page *Mises en page de fiches* (dataset `LayoutDesigner`, table *Mises en
page de fiches*, **Actions › Record form layouts**, ou son entrée dans une perspective) liste les mises en page
enregistrées : table, modèle, version, état, dernière modification. *Ouvrir le designer* en ouvre une sur un dataset de
son modèle.

Pour en commencer une nouvelle, choisissez l'**espace de données** et le **dataset** avec les sélecteurs d'EBX (arbre
et recherche), puis la **table** (la liste suit le dataset choisi), puis *Continuer*.

**Depuis la table elle-même** : ouvrez la table, **Actions › Design the record form**.

La première fois, le designer propose une mise en page de départ construite depuis le modèle : un onglet *Général*
avec un panneau par groupe du modèle (deux colonnes), les champs hors groupe dans un premier panneau, et un onglet par
association. C'est un brouillon tant que vous ne l'enregistrez pas.

## 2. L'écran

| Zone | Contenu |
|---|---|
| Barre du haut | *Aperçu avec* (la fiche montrée dans l'aperçu), *Langue* (celle de l'aperçu et des textes saisis), *Traductions*, mode *Concevoir* / *Aperçu*, *Largeur* (tester un écran étroit), *Aide*, *Fermer*, *</> Code*, *Annuler*, *Enregistrer* |
| Palette (gauche) | les **champs** de la table par groupe (recherche par libellé ou chemin ; un champ placé est marqué), ses **associations**, les **blocs**, les **composants enregistrés** |
| Fiche (centre) | la fiche telle qu'elle s'affichera, avec les vraies valeurs de l'enregistrement choisi |
| Inspecteur (droite) | les réglages de ce que vous avez cliqué : onglet, ligne, bloc ou champ, ou l'activation de la fiche. Sous 1 280 px de large, il s'ouvre en panneau latéral à droite tant qu'un élément est sélectionné |

## 3. Construire la fiche

- **Onglets** : *+ Onglet*, glissez un onglet pour le déplacer. L'inspecteur règle son libellé (un par langue) et un
  compteur : la somme des lignes des associations cochées, affichée dans le titre (« Commandes (5) »).
- **Lignes** : *+ Ligne à 1 colonne* ou *à 2 colonnes*, en proportions 1:1, 2:1 ou 1:2. Sous 900 px, une ligne à deux
  colonnes s'affiche sur une seule, colonne de gauche d'abord.
- **Champs** : glissez un champ dans un panneau ; posé sur une colonne vide, il crée un panneau autour de lui. Par
  champ : un libellé propre à cette fiche (vide = le libellé du modèle, traduit par EBX), un widget, la lecture seule,
  le libellé au-dessus sur toute la largeur. Un champ obligatoire absent de la fiche est signalé : la création d'un
  enregistrement échouerait sans lui.
- **Associations** : glissez-en une pour poser sa grille.
- **Blocs** : glissez depuis la palette ; posé entre deux lignes, un bloc ouvre une nouvelle ligne ; posé sur un
  onglet, il part à la fin de celui-ci.
- **Retirer** : sélectionnez un bloc ou un champ et appuyez sur Suppr (la touche « delete » d’un clavier Mac), ou déposez-le
  sur la corbeille en bas à droite de la fenêtre. « Annuler » le remet.
- Chaque modification dit ce qu'elle a fait (« le panneau X a été créé autour de Y ») et *Annuler* la défait.

### Widgets d'un champ

La liste ne propose que les widgets qui conviennent au type du champ, en deux groupes.

- **Saisie** : texte, texte sur une ligne, zone de texte, nombre, date, case à cocher, Oui / Non (radio), liste
  déroulante, liste sans « Créer » (clé étrangère), boutons radio. Le widget d'EBX s'applique si rien n'est choisi.
- **Affichage (lecture seule)** : chiffre mis en avant, pastille, lien, code, et depuis la 1.4.0 pastille colorée par
  valeur, montant avec devise, valeur avec unité, pourcentage en barre, note en étoiles, date relative (« dans 12
  jours »), durée, pays (nom et drapeau), téléphone et e-mail (avec Copier), adresse web, couleur, code-barres EAN /
  GTIN (barres et clé de contrôle), identifiant copiable, puces, valeur masquée (certains rôles peuvent tout afficher),
  lien vers la fiche d'une clé étrangère, vignette, coordonnées GPS, oui / non en icône. Leurs réglages (devise, unité,
  couleurs par valeur…) apparaissent sous la liste. En choisir un coche *Lecture seule* : un widget d'affichage sert
  toujours sur un enregistrement existant depuis la 1.4.4 (le champ passe en lecture seule, même dans une fiche
  enregistrée avant sans la case cochée) ; à la création d'un enregistrement, le champ garde la saisie d'EBX.

### Comportements d'un champ

Sous *Comportements*, dans l'inspecteur du champ :

- **Afficher seulement si (en direct)** : le champ apparaît ou disparaît pendant la saisie d'un autre champ, sans
  enregistrer (`Famille est l'une des valeurs Essuie-glaces`, `Consentement est renseigné`…) ; sa valeur peut être
  gardée ou vidée quand il se cache ;
- **Obligatoire si (astérisque en direct)** : l'astérisque suit une valeur ;
- **Lecture seule si** : pour certaines valeurs d'un champ, et/ou pour certains rôles, sauf pour d'autres (calculé à
  l'ouverture).

Un comportement change l'affichage, pas la validation d'EBX : pour bloquer l'enregistrement, ajoutez une règle au modèle.

- **Charger une grille à l'ouverture de son onglet** (inspecteur d'un bloc grille) : la fiche s'ouvre plus vite quand elle contient plusieurs grilles natives ; la grille est construite, dans un cadre, la première fois que son onglet s'affiche, avec sa barre d'outils et son « + ».

## 4. Les blocs

| Bloc | Réglages |
|---|---|
| **Panneau** | titre, note sous le titre, champs, tout le panneau en lecture seule |
| **Bandeau d'identité** | champ titre, champs de sous-titre, puces, jauge (un champ de 0 à 100, avec son propre libellé depuis la 1.22.0), pastille d'état. Affiche « Nouvel enregistrement » en création |
| **Chiffres clés** | une rangée de valeurs courtes, plus le nombre de lignes d'une association |
| **Rapport de validation** | voir section 5 |
| **Association** | *Grille native* (la grille d'EBX : barre d'outils, filtre, pagination, création) ou *Cartes* (champs choisis sur chaque carte, la grille complète sous *Gérer les lignes* ; depuis 1.35.0 un clic sur une carte ouvre la ligne, dans une fenêtre par-dessus la fiche par défaut, dans un nouvel onglet, ou pas du tout) ; titre (par défaut, le libellé de l'association), libellé du bouton d'ajout |
| **Carte** | un champ latitude et un champ longitude, ou (1.7.0) des champs d'adresse placés par la recherche d'OpenStreetMap, appelée par le serveur EBX ; OpenStreetMap dans un cadre de hauteur fixe, option *Grande carte*. Carte calculée depuis l'adresse : chaque adresse inconnue est cherchée dans un service de géocodage (une demande par seconde au plus sur le service public) et gardée dans un cache ; elle apparaît à l'ouverture suivante, ou tout de suite avec le bouton « Localiser maintenant » de la carte. Pour beaucoup d'enregistrements, ajoutez des champs latitude et longitude à la table et choisissez-les dans le bloc |
| **Horaires d'ouverture** | ouvert maintenant (dans le fuseau de la fiche), la semaine en cours une carte par jour, les prochains jours exceptionnels. Choisissez l'association des horaires de la semaine et ses champs jour, ouverture et fermeture (et un champ « fermé » facultatif), éventuellement les codes du champ jour, l'association des horaires exceptionnels et ses champs, le nombre d'exceptions listées et le champ fuseau horaire de la fiche. Détails dans la référence du format |
| **Structure du groupe** | la clé étrangère vers la maison mère et l'association des filiales : maison mère, la fiche, ses filiales |
| **Doublons** | l'état Match and Merge de la fiche (golden, fusionnée, groupe). Sans l'add-on, le bloc le dit |
| **Texte d'aide** | un paragraphe pour l'utilisateur |
| **Composant enregistré** | un bloc Java écrit par un développeur (section 9) |


Depuis la 1.4.0 :

| Bloc | Ce qu'il montre |
|---|---|
| **Frise chronologique** | les lignes d'une association sur une frise, la plus récente en haut, colorées selon un champ |
| **Historique des modifications** | qui a changé quoi et quand, pour les champs choisis (historisation activée sur la table) |
| **Complétude** | la part des champs renseignés (chacun avec un poids), les manquants avec *Aller au champ* |
| **Cycle de vie (étapes)** | les étapes d'un champ statut, l'étape courante mise en avant, les étapes de sortie en rouge |
| **Liste de contrôle** | des points cochés selon une condition : champ renseigné, valeur, ou prédicat XPath |
| **Répartition (graphique)** | les lignes d'une association regroupées par un champ, comptées, sommées ou moyennées, en barres ou en anneau |
| **Totaux d'une association** | somme, moyenne, minimum, maximum ou nombre de lignes, en nombre, montant ou pourcentage |
| **Matrice** | les lignes d'une association croisées sur deux champs (disponibilité par pays et par canal) |
| **Fiche liée** | les champs choisis de l'enregistrement visé par une clé étrangère, avec un lien pour l'ouvrir |
| **Contacts** | les personnes d'une association en cartes, e-mail et téléphone avec Copier, le contact principal en tête |
| **Galerie d'images** | les images de champs média ou d'adresse, de la fiche ou d'une association ; *Cadrage* : vignettes carrées (recadrées) ou images entières (bandeaux, logos) |
| **Documents** | les fichiers d'une association : nom, type, date (en rouge une fois une échéance passée), lien |
| **Liens et actions** | des boutons vers une adresse construite avec les valeurs de la fiche (`https://boutique.exemple.fr/p/${./Sku}`) |
| **Période de validité** | à venir, en vigueur, bientôt échu ou expiré, avec les jours restants |
| **Valeurs par source** (1.9.0) | sur une fiche de référence Match and Merge : la valeur donnée par chaque source fusionnée, la valeur retenue mise en évidence |
| **Workflows en cours** (1.9.0) | les workflows ouverts sur la fiche, qui tient chaque tâche et depuis quand, la tâche ouverte dans une fenêtre |
| **Traductions** (1.9.0) | pour chaque langue : la part traduite et les champs manquants |
| **Héritage** (1.9.0) | dans un jeu de données enfant : ce que la fiche hérite et ce qui est modifié ici |
| **Évolution d'une valeur** (1.9.0) | la courbe d'une valeur dans l'historique de la fiche (en escalier ou en ligne), la valeur actuelle, l'écart, la liste des changements avec leur auteur |
| **Sites sur la carte** (1.9.0) | les lignes d'une association (établissements, adresses) sur une carte OpenStreetMap avec leur liste ; placées par coordonnées ou par adresse. Carte calculée depuis l'adresse : chaque adresse inconnue est cherchée dans un service de géocodage (une demande par seconde au plus sur le service public) et gardée dans un cache ; elle apparaît à l'ouverture suivante, ou tout de suite avec le bouton « Localiser maintenant » de la carte. Pour beaucoup d'enregistrements, ajoutez des champs latitude et longitude à la table et choisissez-les dans le bloc |
| **Hiérarchie graphique** (1.8.0) | le groupe de la fiche en organigramme centré sur elle, en arbre repliable avec recherche, ou en anneaux ; un clic ouvre la fiche d'une entité |
| **Changements de la demande** (1.6.0) | dans l'espace de travail d'un workflow, ce que la fiche change par rapport à la référence, champ par champ (ancienne → nouvelle valeur) ; depuis la 1.28.0, aussi ce que changent ses objets liés (les associations que vous nommez, ou tout l'objet métier déclaré sur la table) : lignes modifiées, ajoutées ou retirées, chaque ligne modifiée s'ouvrant champ par champ |
| **Utilisé par** (1.6.0) | les enregistrements d'autres tables qui pointent vers celui-ci, comptés par table, avec quelques exemples |
| **Informations de l'enregistrement** (1.5.0) | qui a créé la fiche et quand, qui l'a modifiée en dernier et quand, en grille ou sur une ligne ; rien à configurer |
| **Adresse formatée** | les champs d'adresse mis en forme selon le pays, avec un lien vers la carte |
| **Arborescence** | le fil d'Ariane d'une clé parent sur plusieurs niveaux, et les enfants |

Depuis la 1.22.0, quatre blocs sur les lignes d'une association (chacun peut ne garder que certaines lignes, selon les
valeurs d'un champ) :

| Bloc | Ce qu'il montre |
|---|---|
| **Matrice de chaleur** | les lignes comptées sur deux champs ordonnés (probabilité × impact des risques d'un projet), colorées du vert au rouge |
| **Planning (Gantt)** | une barre par ligne entre deux dates, prévu et réel, avec la date du jour (phases d'un projet) |
| **Prévu / réel** | deux mesures additionnées côte à côte avec l'écart, au total ou par valeur (budget et dépensé) |
| **Couverture** | combien de lignes ont un champ renseigné, et lesquelles non (comptes locaux rattachés au plan groupe) |

Réglages communs à tous les blocs : **Afficher seulement si (en direct)**, une condition sur un autre champ évaluée
pendant la saisie (sur un panneau, les valeurs des champs cachés peuvent être vidées) ; **Afficher seulement si (XPath,
à l'ouverture)**, un prédicat sur la fiche ; **Masquer à la création d'une fiche**.

Un **panneau** peut aussi tirer ses champs d'une **table de configuration** du dataset : *Champs pilotés par une table
de configuration* indique la table, le champ de la fiche qui pilote (la famille) et les colonnes famille, attribut
(chemin ou nom du champ) et, en option, obligatoire. Un champ que la table cite pour une famille ne s'affiche que pour
cette famille, en direct ; un champ qu'elle ne cite jamais reste affiché.

Une **ligne** peut être une **section repliable** (inspecteur de la ligne) : un titre, ouverte ou repliée à l'ouverture.

## 5. Le bloc « Rapport de validation »

Il affiche le rapport de validation de la fiche tel qu'EBX le calcule à partir des contraintes et des règles du
modèle : rien à configurer côté données.

- choisissez les gravités affichées (erreurs, avertissements, informations), le regroupement (par gravité, par
  onglet, aucun) et le nombre de messages avant « autres » ;
- chaque message dit **où** se trouve le champ sur cette fiche (*Vue d'ensemble › Fidélité › Points*) et, avec
  *Aller au champ*, ouvre le bon onglet et met le champ en évidence ;
- **boutons d'action** : un bouton n'apparaît que si un message porte sur le champ, le groupe ou l'association choisis,
  et ouvre l'endroit où l'on corrige (par exemple *Ajouter une adresse* pour une adresse de facturation électronique
  manquante) ;
- *Masquer le bloc quand le rapport est vide*.

Les messages arrivent dans la langue de l'utilisateur. Un message rédigé dans une seule langue (une règle de
validation DMA saisie en anglais) s'affiche dans la langue par défaut de l'instance, puis en anglais.

## 6. Les langues

Chaque texte saisi (libellés d'onglets, titres, notes, libellés de boutons, textes d'aide, libellés de champs) a une
valeur par langue de l'instance. Choisissez la langue dans *Langue* et saisissez ; un soulignement en pointillé marque
un texte non traduit dans la langue affichée. *Traductions* liste tous les textes de la fiche avec ce qui manque par
langue, et *Seulement les textes à traduire* restreint la liste. Un texte absent dans une langue s'affiche dans la
langue par défaut. Les libellés du modèle et les messages de validation viennent d'EBX, déjà traduits.

Les écrans du designer lui-même sont en français ou en anglais, selon la langue de l'utilisateur.

## 7. Qui voit quoi : rôles, variantes, fiche personnelle

Par défaut **tout le monde voit toute la fiche**, comme avant la 1.10.0. Rien n'est à régler si ce n'est pas utile ;
ensuite, trois niveaux, du plus léger au plus complet :

1. **Restreindre une partie.** Sélectionnez un onglet, un bloc ou un champ : la partie *Qui voit* de l'inspecteur a
   deux listes de rôles, *Visible pour* (vide = tout le monde) et *Lecture seule pour*. Les rôles viennent de l'annuaire
   d'EBX ; un autre nom se tape dans le champ dessous (annuaire LDAP ou SSO). Un onglet masqué emporte ses blocs, un
   panneau dont tous les champs sont masqués disparaît. Un champ obligatoire masqué pour un rôle l'empêche de créer une
   fiche : le designer le signale.
2. **Une variante pour un rôle.** *Fiche › + Nouvelle variante* (ou *Profils et variantes › Dupliquer en variante*)
   copie la fiche en cours ; donnez-lui un nom et les rôles qui la reçoivent, puis modifiez-la comme une autre. À
   l'ouverture, chacun reçoit la première variante dont il a un rôle (l'ordre se règle dans *Profils et variantes*),
   sinon la fiche standard. Exemple : une fiche « Demande de création » d'un seul onglet pour le demandeur.
3. **La fiche personnelle.** Cochez *Les utilisateurs peuvent personnaliser leur fiche* dans *Profils et variantes* :
   un bouton *Personnaliser ma fiche* apparaît en haut de la fiche (et dans le menu Actions de l'enregistrement). Chacun
   y change l'ordre des onglets, l'onglet ouvert en premier, masque ou replie un bloc, ou l'épingle dans un premier
   onglet *Mes essentiels*. Ce n'est jamais une copie : une évolution faite ensuite dans le designer arrive chez tout le
   monde, un nouveau bloc apparaît à sa place. Cochez *Toujours affiché* sur un onglet ou un bloc qui doit rester (ex. :
   paiements bloqués). Pendant la création d'une fiche, rien n'est masqué ni replié. *Revenir à la fiche standard*
   efface l'organisation de l'utilisateur.

*Aperçu en tant que* (en haut) montre la fiche d'un rôle ou d'un utilisateur de l'annuaire : en mode *Concevoir*, ce
qu'il ne voit pas est barré et grisé ; en mode *Aperçu*, il disparaît, et la fiche passe sur la variante qu'il recevrait.
*Profils et variantes* liste les variantes, *qui reçoit quelle fiche* et le tableau *Qui voit quoi* (un clic sur une
ligne la sélectionne).

Les administrateurs voient tout (option décochable). **Ce n'est pas de la sécurité** : un champ absent de la fiche reste
lisible dans la vue tableau, un export ou les API ; ce sont les permissions d'EBX qui protègent la donnée.

### Conditions liées aux workflows (1.17.0)

Dans l'inspecteur de chaque bloc, et de chaque bouton d'un bloc *Actions*, *Selon les workflows* le masque :

- selon le **contexte de la fiche** : *Hors workflow* (par exemple, pas de bouton « Changer le RIB » dans une tâche) ou
  *Dans une tâche de workflow* (un bloc d'aide pour la personne qui fait la tâche) ;
- selon une **demande en cours sur la fiche** : *Masquer si en cours* ou *Seulement si en cours*, pour une publication de
  workflow précise ou toutes, avec les variables qui désignent la fiche (`tiersXPath`…).

### Conditions sur la session de l'utilisateur (1.23.0)

Dans l'inspecteur de chaque bloc, de chaque champ d'un panneau et de chaque bouton d'un bloc *Actions*, *Selon la session
de l'utilisateur* ne l'affiche que si la session EBX de la personne qui ouvre la fiche le permet :

- selon le **tracking info de la session** (`Session.getTrackingInfo()`) : *Est égal à*, *Contient*, *Différent de*,
  *Ne contient pas*, *Renseigné* ou *Vide*, avec le texte à comparer ;
- selon une **variable de session** (`Session.getAttribute(nom)`) : son nom, puis les mêmes choix (*Renseigné* par défaut).

Peu importe ce qui a posé la valeur dans la session (tâche de workflow, trigger, service utilisateur). La comparaison ne
tient pas compte de la casse, les deux conditions doivent être vraies, et la session est lue à l'ouverture de la fiche :
une valeur posée pendant qu'elle est ouverte compte à l'affichage suivant. Le canevas étiquette l'élément avec sa condition.

Cela arrange l'affichage et ne protège rien. Le composant web d'EBX accepte un paramètre `trackingInfo` dans son adresse :
un utilisateur peut peut-être choisir le tracking info qu'une condition compare. Pour une condition qui doit tenir, préférez une **variable de session**, et réservez à EBX (permissions) ce
qui doit vraiment être refusé. Un bouton de workflow est re-testé au lancement (sa condition sur la fiche, sur les
workflows et sur la session) : s'il ne tient plus, rien n'est lancé et l'utilisateur en est prévenu. Après un lancement, la
première tâche s'ouvre si elle est prête dans la seconde environ ; sinon l'utilisateur va dans sa boîte de réception, où
elle apparaîtra.

## 8. Enregistrer, déclarer, utiliser

- **Version 1.20.0** : dans le panneau de la carte, *Affichages au choix de l’utilisateur* (cartes, cartes larges, liste) ;
  dans le panneau de recherche, *Grouper par* (un titre et un nombre par valeur) et l’*En-tête de la page* (bouton de
  création, liens vers d’autres tables ou des adresses) ; un bouton *Fiches liées* par comptage de fiches liées
  (contacts, filiales…) ; les conditions de date *dans les jours* (depuis aujourd’hui, négatif = passé) ; la page a un
  bouton ↑/↓ à côté du tri.
- **Fraîcheur** (réglages de l’explorateur) : *À la demande* (par défaut) partage les résultats calculés et les garde
  jusqu’à ce qu’un utilisateur clique **Actualiser** sur la page ou jusqu’à l’âge maximum (60 minutes par défaut) ; la page
  indique quand ils ont été calculés et signale si des données ont changé depuis. *Automatique* recalcule dès que les
  données changent : à réserver aux petites tables ou à peu d’utilisateurs.
- **Enregistrer** écrit la mise en page (JSON) comme nouvelle version dans `LayoutDesigner/FormLayout`. Elle s'affiche à
  la prochaine ouverture d'une fiche, **sans redémarrage**, dès que la table déclare la fiche conçue.
- **Activation** (le bandeau sous l'en-tête, depuis la 1.9.0 : orange = pas encore utilisée, bleu = en attente du
  redémarrage, violet = modèle DMA, vert = active et vue pour la dernière fois sur telle fiche ; *Voir les étapes* ouvre
  le guide) :
  - modèle packagé dans un module (depuis la 1.30.0) : le designer **décrit** la déclaration et ne modifie aucun
    fichier du module. *Voir les étapes* donne la ligne `recordForm` à ajouter à l'`osd:table` de la table dans le XSD
    du module, côté source du module ; elle prend effet quand le module est livré et le serveur démarré. Le bandeau
    passe au bleu dès que le XSD du serveur porte la ligne, au vert dès qu'une fiche s'est affichée avec la mise en
    page. Sur un serveur de développement démarré avec `-Debx.layoutDesigner.xsdActivation=true`, *Activer* écrit la
    ligne lui-même, avec une copie de sauvegarde (**redémarrez le serveur une fois**), et *Remettre la fiche
    précédente* l'annule (nouveau redémarrage) ;
  - modèle DMA, quatre étapes dans l'écran du modèle : déclarer `com.on.ebx.layout.runtime.ConfigurableForm` dans la
    **Librairie de composants** du modèle (*Nom du composant*, *Configuration › Règle* ; EBX en déduit le type UIForm),
    le choisir pour la table dans **Mise en page du formulaire › Composant**, **publier** le modèle, ouvrir une fiche
    pour vérifier. Pas de redémarrage. L'opération MCP `set_form_layout` du serveur `data-model` fait les deux
    premières étapes ;
  - quand le designer ne trouve pas le XSD du module sur le serveur (dossier introuvable), le guide donne la ligne à
    coller et ne peut pas dire si elle y est : seule une fiche affichée avec la mise en page fait passer le bandeau au
    vert.
- **</> Code** : le JSON enregistré, et la même mise en page en classe `UIForm` figée pour un projet qui ne veut pas
  du designer à l'exécution (facultatif).

### Références disparues (1.17.1)

Une mise en page nomme des champs, des tables, des publications de workflow et des composants enregistrés. Quand l'un
d'eux disparaît (champ supprimé du modèle puis modèle republié, publication retirée, module désinstallé), rien ne
casse : la fiche l'omet. Mais la mise en page le signale :

- l'enregistrement `FormLayout` porte un message de validation par référence (erreur pour un champ ou une table,
  avertissement pour une publication, un composant, ou un modèle sans dataset sur cette instance) ; l'enregistrement
  n'est jamais bloqué ;
- le designer affiche *N référence(s) à vérifier* dans la barre du haut ; un clic les liste avec *Voir le bloc* et
  *Retirer*. Un champ disparu d'un panneau s'affiche en ligne rouge avec son propre bouton de retrait ; chaque bloc
  concerné porte une étiquette rouge.

## 9. Pour les développeurs : composants enregistrés

Un module peut ajouter son propre bloc. Implémentez `com.on.ebx.layout.runtime.LayoutComponent` (`getLabel(Locale)`,
`write(UIFormPaneWriter, UIFormContext, JsonNode block, Locale)`) et enregistrez-le une fois au démarrage :

```java
LayoutComponents.register("acme.creditScore", new CreditScoreComponent());
```

Il apparaît alors dans la palette sous *Composants enregistrés* ; le runtime ouvre un panneau avec le titre et la note
du bloc, et le composant écrit à l'intérieur. Le module n'a besoin du jar runtime qu'à la compilation (il est dans
celui du serveur à l'exécution).

Depuis la 1.27.0 :

- `ComponentSupport.current()`, dans `write`, donne ce qu'utilisent les blocs du designer : la fiche (`record()`, null
  pendant une création), `rows(association, max)` (les lignes que l'utilisateur peut voir, lues une fois par affichage),
  `linked(cléÉtrangère)`, les valeurs comme EBX les affiche (`display`, `raw`, `key`, `date`), les permissions de champ et
  de fiche de l'utilisateur (`canRead`, `canSee`), `openAttributes(fiche)` (un lien qui ouvre une fiche dans la fenêtre
  modale d'EBX, une sous-session du formulaire), `once(clé)` (une feuille de style ou un script écrits une fois par
  affichage), `userId()`, `text(...)` et `label(...)`.
- `designerSpec()` renvoie un JSON `{"def": {…clés par défaut…}, "spec": […contrôles…], "d": ["fr", "en"]}` : le
  designer affiche alors les réglages du composant dans l'inspecteur, avec les mêmes contrôles que ses propres blocs
  (`field`, `tfield`, `assoc`, `table`, `col`, `items`, `loc`, `tones`, `num`, `hint` ; `when` `{"filled": clé}` /
  `{"empty": clé}`). `layout_describe_table` et l'export du modèle le portent (`settings` / `designer`).
- `title(bloc, locale)` donne au panneau un titre par défaut quand la mise en page n'en pose pas.

Exemple complet : le module `ebx-effective-dated`, dont les composants `dated.asOfTree`, `dated.stateTimeline` et
`dated.delta` étaient des blocs du designer (`asOfTree`, `stateTimeline`, `delta`) jusqu'à la 1.26.0.

## 10. Limites

- **Modèles DMA** : le designer ne sait pas écrire lui-même la déclaration (déclarez la classe dans l'écran du modèle
  ou avec `set_form_layout`), ni la lire : l'état affiché dans la barre du haut indique alors *Modèle DMA : déclaration à
  vérifier*. Pour un modèle de module, l'état vient de son fichier XSD ; une déclaration s'applique au redémarrage suivant.
- **Aller au champ** suppose un message rattaché à un champ. Une règle posée sur la table (une contrainte sur plusieurs
  champs) porte sur la fiche entière : le message s'affiche, sans emplacement ni lien. Un bouton d'action lié à un
  champ n'apparaît donc jamais pour une telle règle.
- EBX n'évalue pas une **règle de champ** sur un champ vide : une règle « courriel ou mobile » se pose sur la table.
- La **carte** est uniquement OpenStreetMap (une iframe) : le navigateur de l'utilisateur doit joindre
  openstreetmap.org.
- Une **condition** impossible à évaluer (un XPath faux) laisse le bloc affiché et écrit un avertissement dans
  `kernel.log`.
- Une mise en page par table et par modèle : tous les datasets du modèle la partagent.

## 11. Les explorateurs

Un explorateur est une page de recherche sur une table : une recherche, des facettes, des tuiles, un tri et une carte
par fiche. Ouvrez une table, puis **Actions › Concevoir l’explorateur** (ou *L’explorateur* dans la barre du designer de
fiche).

- **Palette** : les champs de la table (avec *+ Facette*, *+ Carte*, *+ Recherche*, *+ Tuile* ; un bouton déjà utilisé
  affiche ✓ et retire le champ quand on clique dessus), les valeurs calculées (le nombre de lignes de chaque
  association, les suspects de Match and Merge) et les éléments (une facette « À surveiller » de drapeaux, une tuile, une
  variante, les actions).
- **Canevas** : l’explorateur lui-même, sur jusqu’à 200 fiches de la table. Cliquez une zone pour la régler, ou
  directement un attribut sur une carte pour changer son widget, ses options, sa zone ou qui le voit. Glissez un champ
  sur une zone pour l’ajouter.
- **Longues listes** : un champ à nombreuses valeurs n’affiche jamais toute sa liste. Les facettes montrent les 10
  valeurs les plus fréquentes, puis 10 de plus jusqu’à 50, puis une recherche ; une couleur par valeur ne nomme que les
  valeurs choisies, toutes les autres prennent la couleur par défaut ; la valeur d’une condition se saisit avec des
  suggestions.
- **Qui voit quoi** : une facette, une tuile, un attribut de carte ou une action peut être réservé à des rôles ; une
  *variante* est une autre version de tout l’explorateur pour des rôles. *Aperçu en tant que* montre l’explorateur d’un
  rôle. Les droits EBX s’ajoutent, sur la vraie page : un utilisateur ne voit, ne compte et ne trouve que les fiches et les
  champs qu’EBX lui laisse lire.
- **Version 1.20.0** : dans le panneau de la carte, *Affichages au choix de l’utilisateur* (cartes, cartes larges,
  liste) ; dans le panneau de recherche, *Grouper par* (un titre et un nombre de fiches par valeur) et l’*En-tête de la
  page* (bouton de création, liens vers d’autres tables ou adresses) ; un bouton *Fiches liées* par nombre de fiches
  liées (contacts, filiales…) ; des conditions de date *dans les jours* (comptés depuis aujourd’hui, négatif = passé) ;
  la page a un bouton ↑/↓ à côté du tri.
- **Date « en vigueur au »** (1.25.0, réglages de l’explorateur) : pour une table d’états datés (une ligne par version
  d’une entité, d’une date à une date), la page reçoit une date, aujourd’hui par défaut, et seules les lignes en vigueur
  à cette date comptent, facettes et tuiles comprises. La date suit l’utilisateur d’un explorateur à l’autre. Une valeur
  calculée peut montrer un champ de l’état d’une entité liée à cette date (le nom du fonds tel qu’il était alors).
- **Fiche précédente / suivante** (1.29.0) : une fiche ouverte depuis une carte s’ouvre dans la table telle que la page
  la filtre ; EBX affiche donc les mêmes flèches précédent / suivant que depuis une vue table. Elles suivent le filtre
  de la page, dans l’ordre de la vue table (pas le tri de l’explorateur) ; fermer la fiche laisse la table filtrée dans
  la fenêtre. Décochez *Flèches précédent / suivant sur la fiche ouverte* (panneau de recherche, sous l’en-tête de la
  page) pour ouvrir la fiche seule, comme avant.
- **Menu Actions** (1.29.0 ; panneau de recherche, *Menu Actions (services de la table)*) : chaque entrée nomme un
  service de la table, celui d’un module (`module@Service`) ou un service d’EBX (`@exportToCSV`, `@importFromCSV`,
  `@exportToXML`, `@importFromXML`, `@validation`, `@compare`…), avec un libellé et, au besoin, les rôles qui la voient.
  La page les présente sous **Actions**, chacune seulement aux utilisateurs qu’EBX autorise à lancer ce service sur la
  table ; le service s’ouvre dans une fenêtre. *Sur les fiches filtrées par la page* lui passe la table filtrée comme
  la page quand le filtre peut s’écrire en XPath, sinon la table entière ; ce que le service fait de ce filtre lui
  appartient. `@massUpdate`, `@massdelete` et `@viewHistory` ne s’ouvrent pas depuis une page (Javadoc d’EBX) : une
  entrée qui les nomme n’est jamais montrée.
- **Menu Actions d’EBX, comme sur une vue table** (1.37.0, refait en 1.37.1 ; panneau *Barre d’en-tête*, cliquer
  sur la barre au-dessus des cartes) : en haut de l’explorateur, le menu Actions qu’EBX construit pour la table, avec
  les mêmes groupes que la vue table : services d’EBX, *Import / Export* (toute la table), un sous-menu par module
  (Match and Merge, Data Exchange, Connecteurs, Layout Designer…), chacun montré seulement à qui EBX le permet. Un
  service ouvert depuis ce menu s’ouvre à la place de l’explorateur ; son *Fermer* mène à la vue table. Les entrées
  écrites à la main restent dans le menu de la page. `autoActions: {"exclude": [...]}` dans le JSON écarte des services.
- **Cases à cocher sur les cartes** (1.37.0 ; *Cases à cocher sur les cartes*) : chaque carte a une case, la barre une case
  *Tout cocher* (un tiret quand une partie est cochée ; son menu ▾ : cette page, toutes les fiches, aucune, 1.37.3), et un bandeau dit combien de fiches sont cochées (*Tout décocher*). Quand toutes les
  cartes affichées sont cochées, le bandeau propose *Cocher les N fiches* : toutes celles que gardent les filtres, dans
  la limite du maximum (1.37.2). Le menu de la page, et un sous-menu *Fiches cochées* du menu Actions d’EBX (1.37.2),
  agissent alors sur elles (avec Data Exchange, ses exports Excel et CSV aussi, ouverts sur les fiches cochées ; les autres
  entrées du menu d’EBX agissent sur toute la table, ce que rappelle une ligne sous la barre) : *Ouvrir la fiche* et *Dupliquer la fiche* (une cochée), *Comparer les deux fiches* (deux
  cochées, écran de comparaison d’EBX), *Exporter les fiches cochées (CSV)* (1.37.1), *Supprimer…* (demande confirmation ; chaque fiche est relue et supprimée sous
  les droits de l’utilisateur, avec les triggers et contraintes d’EBX, et un refus est nommé sans annuler les autres),
  et une entrée écrite à la main pour le service d’un module *sur les fiches filtrées par la page* reçoit les fiches
  cochées au lieu du filtre de la page. Les services d’EBX (export, import, validation) et ceux des modules ajoutés
  automatiquement s’ouvrent sur la table, jamais sur les fiches cochées : EBX documente le `xpath` de l’export comme une
  table, et son écran annonce l’export de toute la table. 500 fiches au plus (`selection.max`) ; les fiches cochées
  suivent l’utilisateur d’une page ou d’un filtre à l’autre.
- **Affichages** (1.29.0) : avec une image en bandeau (*cover*), l’image devient une image de côté dans les cartes
  larges et une vignette dans la liste.
- **Fraîcheur** (réglages de l’explorateur) : *À la demande* (par défaut) partage les résultats calculés et les garde
  jusqu’à ce que quelqu’un appuie sur **Actualiser** sur la page ou jusqu’à l’âge maximum (60 minutes par défaut) ; la
  page dit quand ils ont été calculés et si des données ont changé depuis. *Automatique* recalcule dès que les données
  changent : à réserver aux petites tables ou à peu d’utilisateurs.
- **Enregistrer** stocke l’explorateur ; il s’affiche à sa prochaine ouverture. Mettez-le dans une perspective avec une
  action sur le service *Explorateur* de la table, paramètre `ldxExplorer` = l’identifiant de l’explorateur (le lien est
  dans la barre du haut).

Le format est décrit dans [EXPLORER-FORMAT.md](EXPLORER-FORMAT.md) (en anglais).

## 12. Les pages d'accueil (1.31.0)

Une page d'accueil se compose par glisser-déposer, avec le même atelier que la fiche : palette de composants, page,
réglages. Mettez le service **Page d'accueil** (`ebx-layout-designer@HomePage`) dans le menu d'une perspective, avec le
paramètre `hpPage` = le code de la page (vide : la page par défaut). Les administrateurs et les rôles éditeurs de la
page la modifient sur place avec **Modifier la page**.

- **Composants** : bannière (avec logo), chiffres clés, actualités, titre, texte, encadré, séparateur, espace, image,
  galerie de photos, carrousel, vidéo, contenu externe, tuiles de raccourcis, boutons, liste de liens ; et les données
  EBX, lues avec les droits de l'utilisateur : *Enregistrements d'une table* (filtre, vue publiée ou colonnes choisies)
  et *Indicateurs qualité* (complétude, conformité, répartition) ; *Mes tâches* (les tâches de workflow qui attendent
  l'utilisateur, prises par lui ou proposées à ses rôles, en retard en tête, un clic ouvre la tâche) ; *Démarrer une
  demande* (lance un workflow, sa première tâche s'ouvre quand elle revient à l'utilisateur) ; *Activité récente* ;
  *Échéances* ; *Graphique* (par valeur ou par mois) ; *Doublons à décider* (Match and Merge) ; *Carte des fiches* ;
  *Recherche* (un explorateur de la table ouvert sur le texte saisi) ; et les blocs que d'autres modules enregistrent
  (*Autres modules*). Après un changement de source, **Actualiser les données**.
- **Variantes** : comme pour la fiche, une page a une version standard et des variantes données à des rôles, par ordre
  de priorité. Chacun reçoit la première variante dont il a un rôle : une page s'attribue à un rôle sans que
  l'utilisateur ait rien à construire. *Variante* dans la barre du haut, *+ Nouvelle variante (copie)*, *Voir en tant
  que* et la liste « Qui reçoit quelle page » dans les réglages de la page.
- **Page personnelle** : si la page le permet (*Les utilisateurs peuvent personnaliser leur page*), chacun peut, avec
  *Personnaliser ma page*, partir de la version qu'il reçoit et enregistrer la sienne ; *Revenir à la page de
  référence* l'abandonne.

Le détail des composants et le format sont décrits dans [HOME-PAGE.md](HOME-PAGE.md).

## 13. Passer fiches, explorateurs et pages d'accueil dans un autre environnement (1.34.0)

Les écrans *Exporter pour un autre environnement* et *Importer d'un autre environnement* d'ebx-connectors font passer la
configuration du Layout Designer d'un environnement ON EBX à un autre (développement, recette, production), élément par
élément. Ce module en est un fournisseur (contrat `ebx-promotion.provider` 1.0.0, décrit dans `docs/PROMOTION.md`
d'ebx-connectors) : le MBean `com.on.ebx.promotion:type=Provider,module=ebx-layout-designer`, enregistré au démarrage.
`-Debx.layoutDesigner.promotion=false` ne l'enregistre pas. Réservé aux administrateurs, comme le designer.

- `form` (mise en page de fiche), clé `modèle|table` : libellé, actif, la mise en page ;
- `explorer`, clé `modèle|table|libellé` : libellé, actif, l'explorateur ;
- `homePage`, clé = le code de la page : libellé, page par défaut, rôles éditeurs, la page avec ses variantes et ses annonces.

- Les clés sont les mêmes dans chaque environnement : les identifiants des lignes ne passent jamais. Deux explorateurs
  d'une table de même libellé ne peuvent pas être exportés (l'inventaire le dit) : en renommer un.
- Une table qui a **plusieurs mises en page** (le designer affiche la première, par ordre d'identifiant) : la première a
  la clé `modèle|table`, les autres `modèle|table|libellé`, et l'inventaire dit qu'elles ne sont jamais affichées.
- Un bloc de page d'accueil qui ouvre un explorateur (*Recherche*, *Doublons à décider*) est écrit avec la **clé** de
  l'explorateur, et l'import remet l'identifiant de la cible. L'explorateur figure dans les dépendances de la page ;
  s'il n'est ni sur la cible ni dans le fichier, la vérification le dit et le bloc ouvre sa table à la place.
- *Garder l'existant* (`keepExisting`) vaut pour les trois sortes : un élément déjà sur la cible et différent est laissé
  tel quel (`kept`) ; seuls les éléments absents sont créés.
- Les espaces de données nommés par les blocs d'une page d'accueil (`ds`) suivent les changements d'espace choisis à
  l'import ; un espace qui n'existe pas sur la cible donne un avertissement. La vérification les liste tels qu'écrits
  dans le fichier, chacun avec son existence sur la cible, pour que l'écran d'import propose de les changer.
- La vérification n'écrit rien. L'import écrit tous les éléments dans une seule procédure (tout ou rien), augmente la
  version de chaque ligne et note qui l'a importée et quand, comme un enregistrement dans le designer. Importer une page
  par défaut en fait la seule.
- **Jamais transférés** : les arrangements personnels d'une fiche, les pages d'accueil personnelles, les annonces
  marquées comme lues et les favoris des explorateurs.
- Hors des données de ce module : une action de perspective qui ouvre un explorateur (`ldxExplorer=<id>` dans ses
  paramètres) appartient à la perspective, et garde l'identifiant de la source.
