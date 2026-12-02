/* Home page (HomePageUserService). Fed by window.HP_BOOT. Draws the page for every user and, for an editor, the
   builder: a catalogue of components dragged onto rows and columns, an inspector to set them, with the Layout
   Designer's frame (designer.css) and the look of the forms it generates (homepage.css). No library: the browser only.
   The builder posts through EBX's own form, as the designer does: hidden fields hpAction / hpTarget / hpLabel /
   hpEditors / hpDefault / hpBody, then a click on the hidden submit button #hpSubmit. */
(function(){
'use strict';
const B = window.HP_BOOT;
const root = document.getElementById('hp-app');
if (!B || !root) return;

/* ======================= locales and words ======================= */
const LOCALES = B.locales && B.locales.length ? B.locales : ['en-US'];
const DEF = B.defaultLocale || LOCALES[0];
let lang = B.userLocale || DEF;
const UI = (B.userLocale || 'en').slice(0,2) === 'fr' ? 0 : 1;   // the builder's own words: French or English
function T(o){ if (o == null) return ''; if (typeof o !== 'object') return String(o); return o[lang] || o[DEF] || Object.values(o).find(Boolean) || ''; }
function L(fr, en, it){ const o = {}; LOCALES.forEach(l => { const k = l.slice(0,2); const v = k === 'fr' ? fr : k === 'it' && it ? it : en; if (v) o[l] = v; }); return o; }
const hasText = o => o != null && (typeof o !== 'object' ? String(o) !== '' : Object.values(o).some(Boolean));
const W = {
 title:['Page d’accueil','Home page'], builder:['Constructeur de page','Page builder'], edit:['✎ Modifier la page','✎ Edit the page'],
 palette:['Composants','Components'], search:['Rechercher un composant…','Search a component…'], noMatch:['Aucun composant ne correspond.','No component matches.'],
 gText:['Textes','Texts'], gMedia:['Images et médias','Images and media'], gNav:['Navigation','Navigation'], gExt:['Autres modules','Other modules'], extMissing:['Aucun module en marche n’offre le bloc « {0} » : rien ne s’affiche ici.','No running module offers the block “{0}”: nothing shows here.'], gShow:['Mise en avant','Highlights'], gLayout:['Mise en page','Layout'],
 selection:['Réglages','Settings'], page:['Page','Page'], pagePick:['Page','Page'], newPage:['+ Nouvelle page','+ New page'], delPage:['Supprimer','Delete'],
 language:['Langue','Language'], mode:['Mode','Mode'], design:['Concevoir','Design'], preview:['Aperçu','Preview'], width:['Écran','Screen'],
 wDesk:['Ordinateur','Desktop'], wTab:['Tablette','Tablet'], wMob:['Mobile','Mobile'], as:['Voir en tant que','View as'], asAll:['Tout le monde (tous les blocs)','Everyone (all blocks)'],
 undo:['Annuler','Undo'], save:['Enregistrer','Save'], saved:['Enregistrée','Saved'], dirty:['Modifiée, non enregistrée','Changed, not saved'], unsaved:['Nouvelle page, non enregistrée','New page, not saved'],
 draft:['Brouillon rendu après un échec d’enregistrement : rien n’est perdu, corrigez puis enregistrez.','Draft given back after a failed save: nothing is lost, fix it and save.'],
 quit:['Quitter l’édition','Leave editing'], quitDirty:['Des modifications ne sont pas enregistrées. Quitter quand même ?','Some changes are not saved. Leave anyway?'],
 openDirty:['Des modifications ne sont pas enregistrées. Changer de page quand même ?','Some changes are not saved. Switch page anyway?'],
 addRow:['+ Ligne','+ Row'], cols1:['1 colonne','1 column'], cols2:['2 colonnes','2 columns'], cols3:['3 colonnes','3 columns'], cols4:['4 colonnes','4 columns'],
 dropHere:['Déposez un composant ici','Drop a component here'], here:['Ici','Here'], newRow:['Nouvelle ligne','New row'], dropRemove:['Déposer ici pour retirer de la page','Drop here to remove from the page'],
 binTip:['Corbeille : glissez ici un composant pour le retirer','Bin: drag a component here to remove it'],
 row:['Ligne','Row'], up:['Monter','Up'], down:['Descendre','Down'], dup:['Dupliquer','Duplicate'], del:['Retirer','Remove'], delRow:['Supprimer la ligne','Delete the row'], rowSettings:['Régler la ligne','Row settings'],
 columns:['Colonnes','Columns'], ratio:['Proportions','Proportions'], rowBg:['Fond de la ligne','Row background'], rowPad:['Marge intérieure','Inner spacing'], rowAlign:['Alignement vertical','Vertical alignment'],
 none:['Aucun','None'], paper:['Blanc encadré','White, framed'], soft:['Violet clair','Light purple'], navy:['Bleu nuit','Navy'], top:['Haut','Top'], stretch:['Même hauteur','Same height'], middle:['Centre','Middle'],
 sS:['Petite','Small'], sM:['Moyenne','Medium'], sL:['Grande','Large'],
 help1:['Glissez un composant de la palette sur la page : dans une colonne, entre deux lignes, ou sur « + Ligne ».','Drag a component from the palette onto the page: into a column, between two rows, or onto “+ Row”.'],
 help2:['Un clic sur un composant de la palette l’ajoute sous la sélection.','A click on a palette component adds it under the selection.'],
 help3:['Cliquez un composant ou une ligne de la page pour la régler ici ; glissez-le pour le déplacer, dans la corbeille pour le retirer.','Click a component or a row of the page to set it here; drag it to move it, onto the bin to remove it.'],
 help4:['Textes : **gras**, *italique*, [lien](https://…), listes « - », titres « # ». Variables : {hello} {user} {firstName} {login} {date}.','Texts: **bold**, *italic*, [link](https://…), “-” lists, “#” headings. Variables: {hello} {user} {firstName} {login} {date}.'],
 pageSettings:['Réglages de la page','Page settings'], code:['Code de la page','Page code'], codeHint:['Paramètre « {0} » de l’action de perspective (service {1}). Vide : la page par défaut.','Parameter “{0}” of the perspective action (service {1}). Empty: the default page.'],
 label:['Nom de la page','Page name'], isDefault:['Page par défaut (action sans paramètre)','Default page (action with no parameter)'], editors:['Rôles qui peuvent modifier la page','Roles that may edit the page'],
 editorsHint:['Les administrateurs le peuvent toujours. Créer, supprimer et choisir la page par défaut leur est réservé.','Administrators always can. Creating, deleting and choosing the default page is theirs only.'],
 maxW:['Largeur maximale','Maximum width'], full:['Pleine largeur','Full width'], bgPage:['Couleur de fond','Background colour'], bgImg:['Image de fond','Background image'], gapL:['Espacement','Spacing'], accent:['Couleur d’accent','Accent colour'],
 version:['Version {0}, enregistrée le {1} par {2}.','Version {0}, saved on {1} by {2}.'], notYet:['Pas encore enregistrée.','Not saved yet.'],
 appearance:['Apparence','Appearance'], frame:['Cadre','Frame'], fNone:['Aucun','None'], fCard:['Carte','Card'], fPanel:['Panneau titré','Titled panel'], fTone:['Encadré coloré','Coloured box'],
 bTitle:['Titre du cadre','Frame title'], bNote:['Note sous le titre','Note under the title'], tone:['Couleur','Colour'], align:['Alignement','Alignment'], left:['Gauche','Left'], center:['Centre','Centre'], right:['Droite','Right'],
 pad:['Marge intérieure','Inner spacing'], pdDef:['Normale','Normal'], pd0:['Aucune','None'], bg:['Fond personnalisé','Custom background'], minH:['Hauteur minimale (px)','Minimum height (px)'],
 audience:['Audience','Audience'], roles:['Visible pour les rôles','Visible for the roles'], rolesHint:['Vide : tout le monde. Sinon, seuls les utilisateurs d’un de ces rôles voient le composant (filtré sur le serveur).','Empty: everyone. Otherwise only users holding one of these roles see the component (filtered on the server).'],
 roleAdd:['Ajouter un rôle…','Add a role…'], mob:['Masquer sur mobile','Hide on mobile'],
 tAccent:['Violet','Purple'], tInfo:['Bleu','Blue'], tOk:['Vert','Green'], tWarn:['Orange','Orange'], tBad:['Rouge','Red'], tMuted:['Gris','Grey'], tNavy:['Bleu nuit','Navy'],
 add:['+ Ajouter','+ Add'], item:['Élément','Item'], upload:['Importer…','Import…'], uploadHint:['L’image importée est gardée dans la page (réduite à 1 280 px). Pour de grandes images, préférez une adresse.','An imported image is kept in the page (reduced to 1,280 px). For large images, prefer an address.'],
 tooBig:['La page dépasse {0} Ko : Tomcat refuse les envois de plus de 2 Mo par défaut. Remplacez des images importées par des adresses.','The page exceeds {0} KB: Tomcat refuses posts over 2 MB by default. Replace imported images with addresses.'],
 linkKind:['Destination','Destination'], kUrl:['Adresse (URL)','Address (URL)'], kEbx:['Données EBX','EBX data'], url:['Adresse','Address'], newTab:['Ouvrir dans un nouvel onglet','Open in a new tab'],
 ds:['Espace de données','Dataspace'], dsSet:['Jeu de données','Dataset'], dsTable:['Table (chemin)','Table (path)'], dsPred:['Filtre XPath (facultatif)','XPath filter (optional)'], ebxHint:['Ouvre la table dans la perspective courante. Ex. : Reference · Products · /root/Product · ./status=\'A\'','Opens the table in the current perspective. E.g. Reference · Products · /root/Product · ./status=\'A\''],
 newTitle:['Nouvelle page','New page'], newCode:['Code (lettres, chiffres, - _ .)','Code (letters, digits, - _ .)'], newLabel:['Nom','Name'], newFrom:['Partir de','Start from'],
 fromTpl:['Modèle d’accueil','Welcome template'], fromBlank:['Page vide','Blank page'], fromCopy:['Copie de la page courante','Copy of the current page'], create:['Créer','Create'], cancel:['Annuler','Cancel'],
 badCode:['Code invalide : 1 à 80 lettres, chiffres, - _ .','Invalid code: 1 to 80 letters, digits, - _ .'], codeUsed:['Ce code est déjà pris.','This code is already used.'],
 delConfirm:['Supprimer définitivement la page « {0} » ? Les actions de perspective qui la nomment afficheront la page par défaut.','Delete page “{0}” for good? Perspective actions naming it will show the default page.'],
 emptyView:['Cette page d’accueil est encore vide.','This home page is still empty.'], emptyViewSub:['Un administrateur peut la composer avec « Modifier la page ».','An administrator can build it with “Edit the page”.'],
 noPage:['Aucune page d’accueil n’a encore été créée.','No home page has been created yet.'], missing:['La page « {0} » n’existe pas : la page par défaut est affichée.','Page “{0}” does not exist: the default page is shown.'],
 notInstalled:['La table des pages d’accueil n’existe pas encore : redémarrez EBX une fois après l’installation de cette version du module.','The home page table does not exist yet: restart EBX once after installing this version of the module.'],
 noImg:['Image : saisissez une adresse ou importez un fichier','Image: type an address or import a file'], noUrl:['Contenu externe : saisissez l’adresse de la page','External content: type the page address'], noVid:['Vidéo : saisissez une adresse YouTube, Vimeo ou d’un fichier .mp4','Video: type a YouTube, Vimeo or .mp4 address'],
 noItems:['Ajoutez des éléments dans les réglages','Add items in the settings'], open:['Ouvrir ↗','Open ↗'], ifrHint:['Certains sites refusent d’être affichés dans une autre page (en-tête X-Frame-Options) : ils restent blancs.','Some sites refuse to be shown inside another page (X-Frame-Options header): they stay blank.'],
 unknown:['Composant inconnu : {0}','Unknown component: {0}'],
 gData:['Données EBX','EBX data'], refresh:['↻ Actualiser les données','↻ Refresh the data'], refreshTip:['Relit les données EBX de la page telle qu’elle est ici (sans l’enregistrer)','Reads the EBX data again for the page as it stands here (without saving it)'],
 stale:['Réglages modifiés : les données seront relues avec « Actualiser les données ».','Settings changed: the data is read again with “Refresh the data”.'], noSrc:['Choisissez la table à lire dans les réglages','Choose the table to read in the settings'],
 noData:['Aucune donnée','No data'], denied:['Vous n’avez pas accès à ces données.','You may not see this data.'], unavailable:['Ces données ne sont pas disponibles pour le moment.','This data is not available for now.'], more:['Voir tout ›','See all ›'], nRec:['{0} enregistrement(s)','{0} record(s)'], nRecOf:['{0} sur {1}','{0} of {1}'],
 src:['Source','Source'], dsPick:['— espace de données —','— dataspace —'], setPick:['— jeu de données —','— dataset —'], tblPick:['— table —','— table —'],
 view:['Vue publiée (colonnes et tri)','Published view (columns and sort)'], viewNone:['Aucune (colonnes ci-dessous)','None (columns below)'], viewHint:['Les vues de la table apparaissent après « Actualiser les données ».','The table’s views show after “Refresh the data”.'],
 cols:['Colonnes affichées','Columns shown'], colsHint:['Aucune cochée : celles de la vue, sinon les premiers champs.','None ticked: the view’s, else the first fields.'], fieldsAfter:['Les champs de la table apparaissent après « Actualiser les données ».','The table’s fields show after “Refresh the data”.'],
 sortBy:['Trier par','Sort by'], sortDef:['— tri de la vue ou de la clé —','— view’s or key order —'], desc:['Ordre décroissant','Descending order'], maxRows:['Nombre maximum de lignes','Maximum rows'],
 rStyle:['Présentation','Presentation'], sTable:['Tableau','Table'], sList:['Liste','List'], sCards:['Cartes','Cards'], showTotal:['Nombre total dans le titre','Total count in the title'], showMore:['Lien « Voir tout »','“See all” link'], rowLink:['Ouvrir la fiche au clic','Open the record on click'],
 qFields:['Champs dont mesurer la complétude','Fields whose completeness is measured'], qGroup:['Répartition par','Breakdown by'], qNoGroup:['— aucune —','— none —'], qChart:['Graphique de répartition','Breakdown chart'], donut:['Anneau','Donut'], bars:['Barres','Bars'],
 qValid:['Inclure la validation EBX (erreurs, avertissements)','Include EBX validation (errors, warnings)'], qValidHint:['Calcule le rapport de validation de la table : plus long sur de gros volumes.','Computes the table’s validation report: slower on large volumes.'],
 tShow:['Tâches affichées','Tasks shown'], tAll:['Toutes','All'], tMine:['Prises par moi','Taken by me'], tOffered:['Proposées à mes rôles','Offered to my roles'],
 tPubs:['Workflows','Workflows'], tPubsHint:['Aucun coché : les tâches de tous les workflows.','None ticked: the tasks of every workflow.'], tPubsTyped:['Noms de publication, séparés par des virgules (vide : tous)','Publication names, comma separated (empty: all)'],
 tSort:['Ordre','Order'], tOldest:['Les plus anciennes d’abord','Oldest first'], tNewest:['Les plus récentes d’abord','Newest first'], tLateFirst:['Les tâches en retard viennent toujours en tête.','Late tasks always come first.'],
 tSummary:['Compteurs en tête (prises, proposées, en retard)','Counters on top (taken, offered, late)'], tShowWf:['Nom de la demande sous chaque tâche','Request name under each task'], tMore:['Lien vers la boîte de réception','Link to the inbox'],
 tEmpty:['Texte quand rien n’attend','Text when nothing is waiting'], tEmptyDef:['Aucune tâche en attente.','Nothing is waiting for you.'],
 tTaken:['prises par moi','taken by me'], tOfferedN:['proposées','offered'], tLate:['en retard','late'], tLateB:['En retard','Late'], tStarted:['En cours','In progress'], tAllocated:['À moi','Mine'], tOfferedB:['Proposée','Offered'],
 tTo:['Proposée à {0}','Offered to {0}'], tSince:['depuis {0}','for {0}'], tInbox:['Ouvrir la boîte de réception ›','Open the inbox ›'], nTask:['{0} tâche(s)','{0} task(s)'], nTaskOf:['{0} sur {1}','{0} of {1}'],
 tCut:['Plus de 500 tâches : les compteurs portent sur les 500 premières.','More than 500 tasks: the counters cover the first 500.'],
 lPubs:['Workflows proposés','Workflows offered'], lPubsHint:['Dans l’ordre coché. Aucun : tous ceux que l’utilisateur peut lancer.','In the order ticked. None: every one the user may launch.'], lTiles:['Tuiles','Tiles'], lButtons:['Boutons','Buttons'], lDesc:['Description de chaque workflow','Description of each workflow'],
 lNone:['Aucune demande ne peut être lancée d’ici.','No request can be started from here.'], lConfirm:['Lancer la demande « {0} » ?','Start the request “{0}”?'], lDesign:['Le lancement se fait en dehors de l’éditeur.','Requests are started outside the builder.'],
 rWhat:['Fiches','Records'], rChanged:['Modifiées','Changed'], rCreated:['Créées','Created'], rWho:['Par','By'], rAnyone:['Tout le monde','Anyone'], rMe:['Moi','Me'], rDays:['Sur les derniers jours','Over the last days'], rCols:['Champs sous chaque fiche','Fields under each record'], rColsHint:['Au plus 6.','At most 6.'],
 rBy:['par {0}','by {0}'], rByMe:['par moi','by me'], rAgo:['il y a {0}','{0} ago'], rNone:['Rien sur la période.','Nothing over the period.'], rCut:['Seules les 2 000 fiches les plus récentes sont regardées.','Only the 2,000 newest records are looked at.'],
 dField:['Champ date surveillé','Date field watched'], dPick:['— choisissez un champ date —','— choose a date field —'], dDays:['Jours à venir','Days ahead'], dLate:['Inclure les dates dépassées','Include dates already past'],
 dLateN:['dépassées','past due'], dToday:['aujourd’hui','today'], dIn:['dans {0}','in {0}'], dLateBy:['{0} de retard','{0} late'], dNone:['Aucune échéance sur la période.','Nothing due over the period.'],
 cBy:['Compter par','Count by'], cByValue:['Valeur d’un champ','Value of a field'], cByMonth:['Mois','Month'], cField:['Champ','Field'], cFieldNone:['— date de création —','— creation date —'], cGroups:['Barres au plus','Bars at most'], cMonths:['Nombre de mois','Number of months'],
 cOthers:['Autres','Others'], cEmpty:['(vide)','(empty)'], cScan:['Compté sur {0} enregistrements.','Counted on {0} records.'],
 sLabel:['Libellé','Label'], sExpNone:['— la table des suspects —','— the suspects table —'], sTile:['Tuile de l’explorateur','Explorer tile'], sTileNone:['— aucune (l’explorateur tel quel) —','— none (the explorer as it is) —'], sTileHint:['La tuile ouverte au clic, par exemple celle des doublons suspectés.','The tile opened by a click, for instance the duplicate suspects one.'], sExpOpen:['Ouvrir les doublons dans l’explorateur','Open the duplicates in the explorer'], sMds:['Les doublons proposés par Match and Merge sur cette table.','The suspect pairs Match and Merge left on this table.'],
 mLat:['Champ latitude','Latitude field'], mLng:['Champ longitude','Longitude field'], mPick:['— choisissez un champ —','— choose a field —'], mSub:['Précision sous le nom','Detail under the name'], mMax:['Fiches au plus','Records at most'], mH:['Hauteur (px)','Height (px)'],
 mPlaced:['{0} sur la carte','{0} on the map'], mPlacedOf:['{0} sur la carte, sur {1}','{0} on the map, of {1}'], mNone:['Aucune fiche n’a de coordonnées.','No record has coordinates.'], zIn:['Zoom avant','Zoom in'], zOut:['Zoom arrière','Zoom out'],
 xExp:['Ouvrir dans l’explorateur','Open in the explorer'], xExpNone:['— la table (recherche plein texte) —','— the table (full-text search) —'], xPh:['Texte du champ','Field text'], xBtn:['Libellé du bouton','Button label'], xEmpty:['Saisissez un texte à chercher.','Type something to search for.'],
 qGood:['Seuil « bon » (%)','“Good” threshold (%)'], qWarn:['Seuil « à surveiller » (%)','“Watch” threshold (%)'],
 qCompl:['Complétude','Completeness'], qComplSub:['moyenne des champs mesurés','average of the measured fields'], qValidT:['Conformité','Compliance'], qValidSub:['fiches sans erreur de validation','records with no validation error'],
 qTotal:['Enregistrements','Records'], qErrors:['Erreurs','Errors'], qWarnings:['Avertissements','Warnings'], qInErr:['Fiches en erreur','Records in error'],
 qByField:['Complétude par champ','Completeness by field'], qScan:['Mesuré sur {0} enregistrements.','Measured on {0} records.'],
 qCut:['Le rapport de validation d’EBX s’arrête au-delà d’un certain nombre de messages : les erreurs et les fiches en erreur sont des minimums, la conformité un maximum.','EBX’s validation report stops after a number of messages: errors and records in error are minimums, compliance a maximum.'], qAtLeast:['au moins','at least'], qAtMost:['au plus','at most'],
 count:['Afficher le nombre d’enregistrements (lu dans EBX)','Show the record count (read from EBX)'], href:['Ouvrir plutôt cette adresse (facultatif)','Open this address instead (optional)'], hrefHint:['Ex. une action du menu : /ebx-ui/ui/custom/<perspective>/action/<id>','E.g. a menu action: /ebx-ui/ui/custom/<perspective>/action/<id>'],
 variant:['Variante','Variant'], stdPage:['Page standard','Standard page'], newVariantOpt:['+ Nouvelle variante (copie)','+ New variant (copy)'], newVariantName:['Variante','Variant'],
 audTitle:['Profils et variantes','Profiles and variants'], personalOn:['Les utilisateurs peuvent personnaliser leur page','Users can personalise their page'],
 personalHint:['Un bouton « Personnaliser ma page » apparaît sur la page : chacun part de la variante qu’il reçoit et enregistre sa propre version, qu’il peut à tout moment abandonner pour revenir à celle-ci.','A “Personalise my page” button appears on the page: each user starts from the variant they get and saves their own version, which they can drop at any time to come back to this one.'],
 variantsHint:['À l’ouverture, chacun reçoit la première variante dont il a un rôle, sinon la page standard. Aucun utilisateur n’a rien à construire.','When opened, each user gets the first variant they have a role for, else the standard page. Users have nothing to build.'],
 variantName:['Nom de la variante','Variant name'], variantRoles:['Rôles qui la reçoivent','Roles that get it'], forOthers:['pour tous les autres','for everyone else'], noRoleYet:['aucun rôle : personne ne la reçoit','no role: nobody gets it'],
 editing:['en cours','editing'], openV:['Ouvrir','Open'], delVariant:['Supprimer la variante','Delete the variant'], delVariantQ:['Supprimer la variante « {0} » ?','Delete variant “{0}”?'], whoGets:['Qui reçoit quelle page','Who gets which page'],
 editingVariant:['Variante « {0} » · {1}','Variant “{0}” · {1}'],
 myPage:['Ma page d’accueil','My home page'], personalize:['✎ Personnaliser ma page','✎ Personalise my page'], backToRef:['Revenir à la page de référence','Back to the reference page'],
 backToRefQ:['Abandonner votre page personnelle et revenir à la page de référence ?','Drop your personal page and go back to the reference page?'],
 youPersonal:['Votre page personnelle','Your personal page'], refChanged:['la page de référence a changé depuis que vous l’avez personnalisée','the reference page has changed since you personalised it'],
 personalBuilder:['Ma page d’accueil · personnalisation','My home page · personalisation'], personalFrom:['Construite à partir de « {0} »','Built from “{0}”'],
 annTitle:['Annonces','Announcements'], annHint:['En tête de TOUTES les versions de la page (standard, variantes, pages personnelles), entre deux dates, pour tous ou pour des rôles. Dates à l’heure du serveur ({0}).','At the top of EVERY version of the page (standard, variants, personal pages), between two dates, for everyone or for some roles. Dates in the server’s time ({0}).'],
 annLevel:['Niveau','Level'], lvInfo:['Information','Information'], lvWarn:['Attention','Warning'], lvAlert:['Alerte','Alert'], annHead:['Titre','Title'], annText:['Texte','Text'],
 annFrom:['Afficher à partir du (vide : dès maintenant)','Show from (empty: now)'], annUntil:['Jusqu’au (vide : sans fin)','Until (empty: no end)'], annRoles:['Pour les rôles (vide : tout le monde)','For the roles (empty: everyone)'],
 annDismiss:['L’utilisateur peut la masquer (« J’ai lu »)','Users may hide it (“Got it”)'], gotIt:['J’ai lu','Got it'], annNew:['Maintenance prévue','Planned maintenance'],
 annNewText:['ON EBX sera indisponible le … de … à …','ON EBX will be unavailable on … from … to …'], stScheduled:['à venir','scheduled'], stActive:['affichée','showing'], stEnded:['terminée','ended'], annUntilShort:['jusqu’au {0}','until {0}'],
 logoPos:['Position du logo','Logo position'], lpTop:['Au-dessus du titre','Above the title'], lpLeft:['À gauche du texte','Left of the text'], lpCorner:['Coin haut droit','Top right corner'], logoH:['Hauteur du logo (px)','Logo height (px)'], logoPlate:['Logo sur fond blanc','Logo on a white plate'], hidden:['masqué pour ce rôle','hidden for this role'], vis:['visible : {0}','visible: {0}']
};
function c(k){ const a = W[k]; let s = a ? a[UI] : k; for (let i = 1; i < arguments.length; i++) s = s.split('{' + (i - 1) + '}').join(arguments[i]); return s; }
const cl = a => Array.isArray(a) ? a[UI] : a;

/* ======================= safe output ======================= */
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
const dec = s => String(s).replace(/&lt;/g,'<').replace(/&gt;/g,'>').replace(/&quot;/g,'"').replace(/&#39;/g,"'").replace(/&amp;/g,'&');
/* only http(s), mailto, tel, same-site paths and anchors; for images, also data:image */
function safeUrl(u, img){
  u = String(u == null ? '' : u).trim(); if (!u) return '';
  if (/^(https?:\/\/|mailto:|tel:|\/|#|\.\.?\/|\?)/i.test(u)) return u;
  if (img && /^data:image\/(png|jpe?g|gif|webp|svg\+xml);base64,[a-z0-9+/=\s]+$/i.test(u)) return u;
  if (/^[a-z][a-z0-9+.-]*:/i.test(u)) return '';            // javascript:, data:… and other schemes
  return 'https://' + u;                                   // "www.example.com"
}
const isExternal = u => /^https?:\/\//i.test(u) && !u.startsWith(location.origin);
function tgt(u, newTab){ return newTab || (newTab == null && isExternal(u)) ? ' target="_blank" rel="noopener noreferrer"' : ' target="_top"'; }

const cssUrl = u => esc(String(u).replace(/['"()\\\s]/g, ch => '%' + ch.charCodeAt(0).toString(16).toUpperCase().padStart(2, '0')));
const pick = (v, list, d) => list.includes(String(v)) ? String(v) : d;
const HEX = /^#[0-9a-f]{3}([0-9a-f]{3})?([0-9a-f]{2})?$/i, HEX6 = /^#[0-9a-f]{6}$/i;
/* {hello} {user} {firstName} {login} {date} */
function hello(){ const h = new Date().getHours(), l = lang.slice(0,2);
  if (l === 'fr') return h >= 18 || h < 5 ? 'Bonsoir' : 'Bonjour';
  if (l === 'it') return h >= 18 || h < 5 ? 'Buonasera' : 'Buongiorno';
  if (l === 'de') return h < 11 ? 'Guten Morgen' : h < 18 ? 'Guten Tag' : 'Guten Abend';
  if (l === 'es') return h < 13 ? 'Buenos días' : h < 20 ? 'Buenas tardes' : 'Buenas noches';
  return h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening'; }
function vars(s){
  const name = (B.user && B.user.name) || '', login = (B.user && B.user.login) || '';
  let date = ''; try { date = new Date().toLocaleDateString(lang, {weekday:'long', day:'numeric', month:'long', year:'numeric'}); } catch (_){ date = new Date().toDateString(); }
  return String(s).replace(/\{(hello|user|firstName|login|date)\}/g, (m, k) => k === 'hello' ? hello() : k === 'user' ? name : k === 'firstName' ? (name.split(/\s+/)[0] || login) : k === 'login' ? login : date);
}
const tx = o => esc(vars(T(o)));
/* a small, safe Markdown: paragraphs, # headings, - and 1. lists, > quotes, **bold**, *italic*, `code`, [text](url) */
function inline(s){
  return s.replace(/`([^`]+)`/g, '<code>$1</code>')
    .replace(/\*\*([^*]+)\*\*/g, '<b>$1</b>')
    .replace(/(^|[^*\w])\*([^*\s][^*]*?)\*(?!\*)/g, '$1<i>$2</i>')
    .replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, (m, t, u) => { const url = safeUrl(dec(u)); return url ? `<a href="${esc(url)}"${tgt(url)}>${t}</a>` : t; });
}
function md(src){
  const lines = esc(vars(T(src))).split(/\r?\n/), out = []; let para = [], list = null;
  const flushP = () => { if (para.length){ out.push('<p>' + para.map(inline).join('<br>') + '</p>'); para = []; } };
  const flushL = () => { if (list){ out.push(`<${list.t}>${list.items.map(i => '<li>' + inline(i) + '</li>').join('')}</${list.t}>`); list = null; } };
  for (const raw of lines){
    const l = raw.trim(); let m;
    if (!l){ flushP(); flushL(); continue; }
    if ((m = l.match(/^(#{1,3})\s+(.*)$/))){ flushP(); flushL(); const n = m[1].length + 2; out.push(`<h${n}>${inline(m[2])}</h${n}>`); continue; }
    if ((m = l.match(/^[-*•]\s+(.*)$/))){ flushP(); if (!list || list.t !== 'ul'){ flushL(); list = {t:'ul', items:[]}; } list.items.push(m[1]); continue; }
    if ((m = l.match(/^\d+[.)]\s+(.*)$/))){ flushP(); if (!list || list.t !== 'ol'){ flushL(); list = {t:'ol', items:[]}; } list.items.push(m[1]); continue; }
    if ((m = l.match(/^&gt;\s?(.*)$/))){ flushP(); flushL(); out.push('<blockquote>' + inline(m[1]) + '</blockquote>'); continue; }
    flushL(); para.push(l);
  }
  flushP(); flushL(); return out.join('');
}

/* ======================= links ======================= */
function perspectiveKey(){ try { const m = window.top.location.pathname.match(/\/ebx-ui\/ui\/custom\/([^/]+)/); return m ? decodeURIComponent(m[1]) : null; } catch (_){ return null; } }
/* a table (or a dataset, a dataspace) of EBX, inside the current perspective when there is one */
function ebxUrl(it){
  const ds = String(it.ds || '').trim(), set = String(it.dataset || '').trim(); let tbl = String(it.table || '').trim();
  if (!ds) return '';
  if (tbl && tbl[0] !== '/') tbl = '/' + tbl;
  const key = perspectiveKey();
  let u = (key ? `/ebx-ui/ui/custom/${encodeURIComponent(key)}/data/` : '/ebx-ui/ui/advanced/data/') + 'B' + encodeURIComponent(ds);
  if (set){ u += '/' + encodeURIComponent(set); if (tbl) u += tbl.split('/').map(encodeURIComponent).join('/'); }
  if (set && tbl && String(it.pred || '').trim()) u += '?predicate=' + encodeURIComponent(String(it.pred).trim());
  return u;
}
/* EBX's inbox, inside the current perspective when there is one; with a task, that task selected (one of mine is opened,
   one offered to my roles is shown in the inbox, where the user decides to take it) */
function taskUrl(r){
  let u = '/ebx/?service=%40workflow&workflowView=inbox';
  if (r && r.k) u += '&xpath=' + encodeURIComponent(r.k) + '&startWorkItem=' + (r.st === 'offered' ? 'false' : 'true');
  const key = perspectiveKey();
  return key ? u + '&perspectiveName=' + encodeURIComponent(key) + '&scope=full' : u;
}
/* "3 days", "2 hours": how long a task has waited, in the page's language */
function ago(ms){
  const s = Math.max(0, (Date.now() - ms) / 1000), units = [['year', 31536000], ['month', 2592000], ['week', 604800], ['day', 86400], ['hour', 3600], ['minute', 60]];
  for (const [u, n] of units) if (s >= n){ const v = Math.floor(s / n); try { return new Intl.NumberFormat(lang, {style:'unit', unit:u, unitDisplay:'long'}).format(v); } catch (_){ return v + ' ' + u; } }
  try { return new Intl.NumberFormat(lang, {style:'unit', unit:'minute', unitDisplay:'long'}).format(1); } catch (_){ return '1 minute'; }
}
/* "3 days", "1 month": a number of days as the page's language writes it */
function dur(days){ const u = days >= 60 ? ['month', Math.round(days / 30)] : days >= 14 ? ['week', Math.round(days / 7)] : ['day', days];
  try { return new Intl.NumberFormat(lang, {style:'unit', unit:u[0], unitDisplay:'long'}).format(u[1]); } catch (_){ return u[1] + ' ' + u[0]; } }
function dayDiff(today, day){ const a = Date.parse(today + 'T12:00:00'), b = Date.parse(day + 'T12:00:00'); return isNaN(a) || isNaN(b) ? null : Math.round((b - a) / 86400000); }
function fmtDay(d){ try { return new Date(d + 'T12:00:00').toLocaleDateString(lang, {day:'numeric', month:'short', year:'numeric'}); } catch (_){ return d; } }
function fmtMonth(m){ try { return new Date(m + '-15T12:00:00').toLocaleDateString(lang, {month:'short', year:'2-digit'}); } catch (_){ return m; } }
/* a request launched from a "Start a request" block whose first task is the user's: open it */
if (B.launched) setTimeout(() => { try { window.top.location.href = taskUrl({k:B.launched, st:'mine'}); } catch (_){ /* stays on the page */ } }, 0);
/* the search block: the explorer of the table, with the text typed (written where the explorer keeps its state for this
   user), or the table itself with a full-text search */
/* an explorer of a table, inside the current perspective when there is one */
function explorerHref(ds, set, tbl, exp){
  const key = perspectiveKey(), inP = key ? '&perspectiveName=' + encodeURIComponent(key) + '&scope=full' : '';
  return '/ebx/?branch=' + encodeURIComponent(ds) + '&instance=' + encodeURIComponent(set) + '&xpath=' + encodeURIComponent(tbl) + '&service=' + encodeURIComponent('ebx-layout-designer@Explorer') + '&ldxExplorer=' + encodeURIComponent(exp) + inP;
}
/* opens an explorer on a text or a tile: written where the explorer keeps its state for this user, then read at its load */
function openExplorer(ds, set, tbl, exp, q, tile){
  try { sessionStorage.setItem('ldx:' + ((B.user && B.user.login) || '') + ':' + exp, JSON.stringify({q:q || '', sel:{}, tile:tile || null, sort:0, dir:'', collapsed:{}, selLabels:{}})); } catch (_){ /* no storage: the explorer opens as it was */ }
  window.top.location.href = explorerHref(ds, set, tbl, exp);
}
function runSearch(box){
  const inp = box.querySelector('input'), q = (inp && inp.value || '').trim(); if (!q){ if (inp) inp.focus(); return; }
  const ds = box.dataset.ds, set = box.dataset.set, tbl = box.dataset.tbl, exp = box.dataset.exp;
  if (exp){ openExplorer(ds, set, tbl, exp, q, null); return; }
  window.top.location.href = ebxUrl({ds, dataset:set, table:tbl, pred:"osd:search('', '" + q.replace(/'/g, "''") + "')"});
}
/* records on an OpenStreetMap map (the tiles the forms' map blocks use): fit, zoom, a pin opens its record */
function drawMap(box){
  let P = []; try { P = JSON.parse(box.dataset.map || '[]'); } catch (_){ return; }
  if (!P.length) return;
  const px = (lat, lon, z) => { const n = 256 * Math.pow(2, z), r = lat * Math.PI / 180; return [(lon + 180) / 360 * n, (1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * n]; };
  let z = null, cx = 0, cy = 0;
  const draw = () => {
    const Wd = box.clientWidth || 600, H = box.clientHeight || 360;
    if (z == null){ const la = P.map(p => p.lat), lo = P.map(p => p.lon), n = Math.max(...la), so = Math.min(...la), e = Math.max(...lo), w = Math.min(...lo);
      z = 15; while (z > 1){ const a = px(n, w, z), b = px(so, e, z); if (b[0] - a[0] <= Wd - 60 && b[1] - a[1] <= H - 60) break; z--; } if (P.length === 1) z = 13;
      const a = px(n, w, z), b = px(so, e, z); cx = (a[0] + b[0]) / 2; cy = (a[1] + b[1]) / 2; }
    const left = cx - Wd / 2, top = cy - H / 2, max = Math.pow(2, z); let h = '';
    for (let tx = Math.floor(left / 256); tx <= Math.floor((left + Wd) / 256); tx++) for (let ty = Math.floor(top / 256); ty <= Math.floor((top + H) / 256); ty++){
      if (ty < 0 || ty >= max) continue; const wx = ((tx % max) + max) % max;
      h += `<img class="hp-map-t" alt="" draggable="false" src="https://tile.openstreetmap.org/${z}/${wx}/${ty}.png" style="left:${Math.round(tx * 256 - left)}px;top:${Math.round(ty * 256 - top)}px">`; }
    P.forEach(p => { const q = px(p.lat, p.lon, z); h += `<a class="hp-map-p" href="${esc(p.u)}" target="_top" title="${esc(p.n + (p.s ? ' · ' + p.s : ''))}" style="left:${Math.round(q[0] - left)}px;top:${Math.round(q[1] - top)}px"></a>`; });
    h += `<div class="hp-map-z"><button type="button" data-mz="1" aria-label="${esc(c('zIn'))}">+</button><button type="button" data-mz="-1" aria-label="${esc(c('zOut'))}">−</button></div><div class="hp-map-a">© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a></div>`;
    box.innerHTML = h; };
  box._zoom = d => { const nz = Math.max(1, Math.min(18, z + d)); if (nz === z) return; const f = Math.pow(2, nz - z); cx *= f; cy *= f; z = nz; draw(); };
  draw();
}
/* {href, attrs} of an item: an address or EBX data */
function linkOf(it){
  if (!it) return null;
  if (it.kind === 'ebx'){ const o = safeUrl(it.href); if (o) return {href:o, attrs:tgt(o, isExternal(o) ? null : false)}; const u = ebxUrl(it); return u ? {href:u, attrs:' target="_top"'} : null; }
  const u = safeUrl(it.url); return u ? {href:u, attrs:tgt(u, it.newTab ? true : (isExternal(u) ? null : false))} : null;
}
const aOpen = (lk, cls, extra) => lk ? `<a class="${cls || ''}" href="${esc(lk.href)}"${lk.attrs}${extra || ''}>` : `<div class="${cls || ''}"${extra || ''}>`;
const aClose = lk => lk ? '</a>' : '</div>';

/* ======================= the component catalogue ======================= */
/* each component: g (palette group), ic (icon), l (name), frame (default frame), def() (new props), spec (inspector), r(b, ctx) (html) */
const TONES = [['accent', W.tAccent], ['info', W.tInfo], ['ok', W.tOk], ['warn', W.tWarn], ['bad', W.tBad], ['muted', W.tMuted], ['navy', W.tNavy]];
const LINK_SPEC = [
  {k:'seg', p:'kind', l:W.linkKind, o:[['url', W.kUrl], ['ebx', W.kEbx]]},
  {k:'text', p:'url', l:W.url, when:o => o.kind !== 'ebx', ph:'https://…'},
  {k:'chk', p:'newTab', l:W.newTab, when:o => o.kind !== 'ebx'},
  {k:'text', p:'ds', l:W.ds, when:o => o.kind === 'ebx', ph:'Reference'},
  {k:'text', p:'dataset', l:W.dsSet, when:o => o.kind === 'ebx'},
  {k:'text', p:'table', l:W.dsTable, when:o => o.kind === 'ebx', ph:'/root/…', mono:true},
  {k:'text', p:'pred', l:W.dsPred, when:o => o.kind === 'ebx', mono:true, hint:W.ebxHint},
  {k:'text', p:'href', l:W.href, when:o => o.kind === 'ebx', mono:true, hint:W.hrefHint}
];
/* tiles and key figures can show the number of records of their EBX table */
const COUNT_SPEC = LINK_SPEC.concat([{k:'chk', p:'count', l:W.count, when:o => o.kind === 'ebx'}]);
const fmtN = n => { try { return Number(n).toLocaleString(lang); } catch (_){ return String(n); } };
const countOf = (ctx, i) => { const d = ctx.data; return d && d.counts && d.counts[i] != null && d.counts[i] !== '!' ? d.counts[i] : null; };
const toneOf = t => pick(t, TONES.map(x => x[0]), 'accent');
/* announcements: at the top of every version of the page; chosen on the server for readers (dates, roles, read) */
const LEVELS = ['info', 'warn', 'alert'], ANN_IC = {info:'i', warn:'!', alert:'⚠'};
function annAt(t, end){ t = String(t || '').trim().replace(' ', 'T'); if (!t) return null; const d = new Date(t.length === 10 ? t + 'T00:00:00' : t); if (isNaN(d)) return null; return t.length === 10 && end ? d.getTime() + 86399999 : d.getTime(); }
function annState(a){ const now = Date.now(), f = annAt(a.from), u = annAt(a.until, true); return f != null && now < f ? 'scheduled' : u != null && now > u ? 'ended' : 'active'; }
const stL = st => c(st === 'scheduled' ? 'stScheduled' : st === 'ended' ? 'stEnded' : 'stActive');
function fmtWhen(t){ const at = annAt(t, true); if (at == null) return esc(t || ''); const d = new Date(at); try { return esc(String(t).trim().length === 10 ? d.toLocaleDateString(lang, {day:'numeric', month:'long'}) : d.toLocaleString(lang, {day:'numeric', month:'long', hour:'2-digit', minute:'2-digit'})); } catch (_){ return esc(t); } }
function annHtml(list, design){
  if (!Array.isArray(list) || !list.length) return '';
  return `<div class="hp-anns">${list.map(a => { const lv = pick(a.level, LEVELS, 'info'); const st = design ? annState(a) : 'active';
    return `<div class="hp-ann hp-ann-${lv}${st !== 'active' ? ' hp-ann-off' : ''}" role="${lv === 'alert' ? 'alert' : 'status'}"><span class="hp-ann-ic" aria-hidden="true">${ANN_IC[lv]}</span><div class="hp-ann-bd">${hasText(a.head) ? `<b class="hp-ann-hd">${tx(a.head)}</b>` : ''}${hasText(a.text) ? `<div class="hp-md">${md(a.text)}</div>` : ''}${design ? `<small class="hp-ann-st">${esc(stL(st))}${a.from ? ' · ' + fmtWhen(a.from) : ''}${a.until ? ' → ' + fmtWhen(a.until) : ''}${a.roles && a.roles.length ? ' · ' + esc(a.roles.join(', ')) : ''}</small>` : a.until ? `<small class="hp-ann-st">${esc(c('annUntilShort', ''))}${fmtWhen(a.until)}</small>` : ''}</div>${!design && a.dismiss ? `<button type="button" class="hp-ann-ok" data-ann="${esc(a.id)}">${esc(c('gotIt'))}</button>` : ''}</div>`; }).join('')}</div>`;
}
const ANN_LIST = {k:'list', p:'ann', l:W.annTitle, lab:it => (T(it.head) || T(it.text).slice(0, 40) || c('item')) + ' · ' + stL(annState(it)),
  nw:() => ({id:nid('a'), level:'warn', head:L(W.annNew[0], W.annNew[1]), text:L(W.annNewText[0], W.annNewText[1]), from:'', until:'', roles:[], dismiss:true}),
  spec:[{k:'seg', p:'level', l:W.annLevel, o:[['info', W.lvInfo], ['warn', W.lvWarn], ['alert', W.lvAlert]]}, {k:'text', p:'head', l:W.annHead, loc:true}, {k:'md', p:'text', l:W.annText, loc:true, rows:3},
    {k:'dt', p:'from', l:W.annFrom}, {k:'dt', p:'until', l:W.annUntil, end:true}, {k:'roles', p:'roles', l:W.annRoles}, {k:'chk', p:'dismiss', l:W.annDismiss}]};
const ph = (ctx, k) => ctx.design ? `<div class="hp-ph">${esc(c(k))}</div>` : '';
const imgTag = (src, alt, extra) => { const u = safeUrl(src, true); return u ? `<img src="${esc(u)}" alt="${esc(alt || '')}" loading="lazy"${extra || ''}>` : ''; };

const COMP = {
  heading:{g:'gText', ic:'H', l:['Titre','Heading'], frame:'none',
    def:() => ({ey:L('',''), text:L('Un titre','A heading'), sub:L('',''), level:'2'}),
    spec:[{k:'text', p:'ey', l:['Sur-titre','Eyebrow'], loc:true}, {k:'text', p:'text', l:['Titre','Heading'], loc:true}, {k:'area', p:'sub', l:['Sous-titre','Subtitle'], loc:true},
      {k:'seg', p:'level', l:['Taille','Size'], o:[['1', W.sL], ['2', W.sM], ['3', W.sS]]}],
    r:b => `${hasText(b.ey) ? `<div class="hp-ey">${tx(b.ey)}</div>` : ''}<h2 class="hp-h hp-l${pick(b.level, ['1', '2', '3'], '2')}">${tx(b.text)}</h2>${hasText(b.sub) ? `<div class="hp-sub">${tx(b.sub)}</div>` : ''}`},
  text:{g:'gText', ic:'¶', l:['Texte','Text'], frame:'card',
    def:() => ({text:L('Votre texte. **Gras**, *italique*, [un lien](https://example.com).\n\n- une liste\n- de points','Your text. **Bold**, *italic*, [a link](https://example.com).\n\n- a list\n- of points'), size:'md'}),
    spec:[{k:'md', p:'text', l:['Texte','Text'], loc:true}, {k:'seg', p:'size', l:['Taille du texte','Text size'], o:[['sm', W.sS], ['md', W.sM], ['lg', W.sL]]}],
    r:b => `<div class="hp-md hp-${pick(b.size, ['sm', 'md', 'lg'], 'md')}">${md(b.text)}</div>`},
  callout:{g:'gText', ic:'!', l:['Encadré d’information','Callout'], frame:'tone', tone:'info',
    def:() => ({icon:'i', head:L('À savoir','Good to know'), text:L('Un message important pour les utilisateurs.','An important message for users.')}),
    spec:[{k:'text', p:'icon', l:['Pictogramme (1 caractère ou émoji)','Icon (1 character or emoji)']}, {k:'text', p:'head', l:['Titre','Title'], loc:true}, {k:'md', p:'text', l:['Texte','Text'], loc:true}],
    r:b => `<div class="hp-callout">${b.icon ? `<span class="hp-ci">${esc(b.icon)}</span>` : ''}<div class="hp-md">${hasText(b.head) ? `<b class="hp-ct">${tx(b.head)}</b>` : ''}${md(b.text)}</div></div>`},
  divider:{g:'gText', ic:'—', l:['Séparateur','Divider'], frame:'none', def:() => ({style:'line'}),
    spec:[{k:'seg', p:'style', l:['Style','Style'], o:[['line', ['Trait','Line']], ['dash', ['Pointillé','Dashed']], ['thick', ['Accent','Accent']]]}],
    r:b => `<hr class="hp-div hp-${pick(b.style, ['line', 'dash', 'thick'], 'line')}">`},
  spacer:{g:'gText', ic:'↕', l:['Espace','Spacer'], frame:'none', def:() => ({h:32}),
    spec:[{k:'num', p:'h', l:['Hauteur (px)','Height (px)'], min:4, max:400}],
    r:(b, ctx) => `<div style="height:${Math.max(4, Math.min(400, +b.h || 32))}px"${ctx.design ? ' class="hp-ph" ' : ''}></div>`},

  image:{g:'gMedia', ic:'▣', l:['Image','Image'], frame:'none',
    def:() => ({src:'', alt:L('',''), caption:L('',''), fit:'cover', h:0, r:10, link:{kind:'url', url:''}}),
    spec:[{k:'img', p:'src', l:['Image','Image']}, {k:'text', p:'alt', l:['Texte alternatif','Alternative text'], loc:true}, {k:'text', p:'caption', l:['Légende','Caption'], loc:true},
      {k:'num', p:'h', l:['Hauteur (px, 0 = automatique)','Height (px, 0 = automatic)'], min:0, max:1200}, {k:'seg', p:'fit', l:['Cadrage','Fit'], o:[['cover', ['Remplir','Fill']], ['contain', ['Entière','Whole']]]},
      {k:'num', p:'r', l:['Arrondi des coins (px)','Corner radius (px)'], min:0, max:60}, {k:'sub', p:'link', l:['Lien au clic','Link on click'], spec:LINK_SPEC}],
    r:(b, ctx) => { const i = imgTag(b.src, T(b.alt)); if (!i) return ph(ctx, 'noImg'); const lk = linkOf(b.link);
      return `<figure class="hp-img" style="--hp-h:${+b.h > 0 ? (+b.h) + 'px' : 'auto'};--hp-fit:${b.fit === 'contain' ? 'contain' : 'cover'};--hp-r:${Math.max(0, +b.r || 0)}px">${lk ? `<a href="${esc(lk.href)}"${lk.attrs}>${i}</a>` : i}${hasText(b.caption) ? `<figcaption>${tx(b.caption)}</figcaption>` : ''}</figure>`; }},
  gallery:{g:'gMedia', ic:'▦', l:['Galerie de photos','Photo gallery'], frame:'card',
    def:() => ({cols:3, ar:'1', lb:true, items:[{src:'', caption:L('','')}, {src:'', caption:L('','')}, {src:'', caption:L('','')}]}),
    spec:[{k:'num', p:'cols', l:['Colonnes','Columns'], min:1, max:8}, {k:'sel', p:'ar', l:['Format des vignettes','Thumbnail shape'], o:[['1', ['Carré','Square']], ['1.333', ['4:3','4:3']], ['1.777', ['16:9','16:9']], ['0.75', ['Portrait 3:4','Portrait 3:4']]]},
      {k:'chk', p:'lb', l:['Agrandir au clic','Enlarge on click']},
      {k:'list', p:'items', l:['Photos','Photos'], lab:it => T(it.caption) || (it.src ? String(it.src).slice(0, 40) : ''), nw:() => ({src:'', caption:L('','')}), spec:[{k:'img', p:'src', l:['Image','Image']}, {k:'text', p:'caption', l:['Légende','Caption'], loc:true}]}],
    r:(b, ctx) => { const its = (b.items || []).filter(it => safeUrl(it.src, true)); if (!its.length) return ph(ctx, 'noImg');
      return `<div class="hp-gal" style="--hp-n:${Math.max(1, Math.min(8, +b.cols || 3))};--hp-ar:${+b.ar || 1}">${its.map(it => `<figure>${imgTag(it.src, T(it.caption), b.lb ? ` data-lb="1" data-cap="${esc(T(it.caption))}"` : '')}${hasText(it.caption) ? `<figcaption>${tx(it.caption)}</figcaption>` : ''}</figure>`).join('')}</div>`; }},
  carousel:{g:'gMedia', ic:'⧉', l:['Carrousel','Carousel'], frame:'none',
    def:() => ({h:340, every:6, arrows:true, r:16, items:[{src:'', head:L('Première diapositive','First slide'), text:L('',''), link:{kind:'url', url:''}}, {src:'', head:L('Deuxième diapositive','Second slide'), text:L('',''), link:{kind:'url', url:''}}]}),
    spec:[{k:'num', p:'h', l:['Hauteur (px)','Height (px)'], min:120, max:900}, {k:'num', p:'every', l:['Défilement (secondes, 0 = manuel)','Auto-advance (seconds, 0 = manual)'], min:0, max:60},
      {k:'chk', p:'arrows', l:['Flèches','Arrows']}, {k:'num', p:'r', l:['Arrondi des coins (px)','Corner radius (px)'], min:0, max:60},
      {k:'list', p:'items', l:['Diapositives','Slides'], lab:it => T(it.head), nw:() => ({src:'', head:L('',''), text:L('',''), link:{kind:'url', url:''}}),
        spec:[{k:'img', p:'src', l:['Image','Image']}, {k:'text', p:'head', l:['Titre','Title'], loc:true}, {k:'text', p:'text', l:['Texte','Text'], loc:true}, {k:'sub', p:'link', l:['Lien','Link'], spec:LINK_SPEC}]}],
    r:(b, ctx) => { const its = b.items || []; if (!its.length) return ph(ctx, 'noItems');
      const sl = its.map((it, i) => { const lk = linkOf(it.link); const i2 = imgTag(it.src, T(it.head)) || '';
        return `${aOpen(lk, 'hp-sl' + (i === 0 ? ' on' : ''))}${i2}${hasText(it.head) || hasText(it.text) ? `<div class="hp-cap">${hasText(it.head) ? `<b>${tx(it.head)}</b>` : ''}${hasText(it.text) ? `<span>${tx(it.text)}</span>` : ''}</div>` : ''}${aClose(lk)}`; }).join('');
      const nav = its.length > 1 ? `${b.arrows ? '<button type="button" class="hp-nav p" data-car="-1" aria-label="‹">‹</button><button type="button" class="hp-nav n" data-car="1" aria-label="›">›</button>' : ''}<div class="hp-dots">${its.map((x, i) => `<button type="button" data-dot="${i}" class="${i === 0 ? 'on' : ''}" aria-label="${i + 1}"></button>`).join('')}</div>` : '';
      return `<div class="hp-car" data-every="${ctx.design ? 0 : Math.max(0, +b.every || 0)}" style="--hp-h:${Math.max(120, +b.h || 340)}px;--hp-r:${Math.max(0, +b.r || 0)}px">${sl}${nav}</div>`; }},
  video:{g:'gMedia', ic:'▶', l:['Vidéo','Video'], frame:'none', def:() => ({url:''}),
    spec:[{k:'text', p:'url', l:['Adresse (YouTube, Vimeo, .mp4)','Address (YouTube, Vimeo, .mp4)'], ph:'https://www.youtube.com/watch?v=…'}],
    r:(b, ctx) => { const u = safeUrl(b.url); if (!u) return ph(ctx, 'noVid'); let m;
      if ((m = u.match(/(?:youtube\.com\/(?:watch\?(?:.*&)?v=|embed\/|shorts\/)|youtu\.be\/)([\w-]{6,})/))) return `<div class="hp-vid"><iframe src="https://www.youtube-nocookie.com/embed/${esc(m[1])}" title="video" allow="encrypted-media; picture-in-picture; fullscreen" allowfullscreen loading="lazy"></iframe></div>`;
      if ((m = u.match(/vimeo\.com\/(?:video\/)?(\d+)/))) return `<div class="hp-vid"><iframe src="https://player.vimeo.com/video/${esc(m[1])}" title="video" allow="fullscreen; picture-in-picture" allowfullscreen loading="lazy"></iframe></div>`;
      if (/\.(mp4|webm|ogg)(\?|#|$)/i.test(u)) return `<div class="hp-vid"><video src="${esc(u)}" controls preload="metadata"></video></div>`;
      return `<div class="hp-vid"><iframe src="${esc(u)}" title="video" allowfullscreen loading="lazy" referrerpolicy="no-referrer"${isExternal(u) ? ' sandbox="allow-scripts allow-same-origin allow-presentation allow-popups"' : ''}></iframe></div>`; }},
  iframe:{g:'gMedia', ic:'⌗', l:['Contenu externe (URL)','External content (URL)'], frame:'card',
    def:() => ({url:'', h:420, sandbox:true, openLink:true}),
    spec:[{k:'text', p:'url', l:['Adresse de la page','Page address'], ph:'https://…', hint:W.ifrHint}, {k:'num', p:'h', l:['Hauteur (px)','Height (px)'], min:120, max:2000},
      {k:'chk', p:'sandbox', l:['Isoler le contenu (sandbox)','Isolate the content (sandbox)']}, {k:'chk', p:'openLink', l:['Lien « Ouvrir » dans un onglet','“Open” link in a tab']}],
    r:(b, ctx) => { const u = safeUrl(b.url); if (!u) return ph(ctx, 'noUrl');
      return `<div class="hp-ifr" style="--hp-h:${Math.max(120, +b.h || 420)}px"><iframe src="${esc(u)}" title="${esc(u)}" loading="lazy" referrerpolicy="no-referrer"${b.sandbox !== false ? ' sandbox="allow-scripts allow-same-origin allow-forms allow-popups allow-popups-to-escape-sandbox"' : ''}></iframe>${b.openLink ? `<a class="hp-ext" href="${esc(u)}" target="_blank" rel="noopener noreferrer">${esc(c('open'))}</a>` : ''}</div>`; }},

  tiles:{g:'gNav', ic:'⊞', l:['Tuiles de raccourcis','Shortcut tiles'], frame:'none',
    def:() => ({layout:'h', tw:220, items:[
      {icon:'▤', head:L('Données','Data'), text:L('Consulter les référentiels','Browse the master data'), kind:'url', url:'', tone:'accent'},
      {icon:'✓', head:L('Mes tâches','My tasks'), text:L('Les tâches qui m’attendent','The tasks waiting for me'), kind:'url', url:'', tone:'ok'},
      {icon:'?', head:L('Aide','Help'), text:L('Guides et contacts','Guides and contacts'), kind:'url', url:'', tone:'info'}]}),
    spec:[{k:'seg', p:'layout', l:['Disposition','Layout'], o:[['h', ['Icône à gauche','Icon on the left']], ['v', ['Icône au-dessus','Icon on top']]]}, {k:'num', p:'tw', l:['Largeur mini d’une tuile (px)','Minimum tile width (px)'], min:120, max:480},
      {k:'list', p:'items', l:['Tuiles','Tiles'], lab:it => T(it.head), nw:() => ({icon:'★', head:L('Raccourci','Shortcut'), text:L('',''), kind:'url', url:'', tone:'accent'}),
        spec:[{k:'text', p:'icon', l:['Pictogramme (caractère ou émoji)','Icon (character or emoji)']}, {k:'img', p:'img', l:['… ou image','… or image'], small:true}, {k:'text', p:'head', l:['Titre','Title'], loc:true}, {k:'text', p:'text', l:['Description','Description'], loc:true},
          {k:'sel', p:'tone', l:W.tone, o:TONES}].concat(COUNT_SPEC)}],
    r:(b, ctx) => { const its = b.items || []; if (!its.length) return ph(ctx, 'noItems');
      return `<div class="hp-tiles${b.layout === 'v' ? ' hp-vert' : ''}" style="--hp-tw:${Math.max(120, +b.tw || 220)}px">${its.map(it => { const lk = linkOf(it);
        const ic = safeUrl(it.img, true) ? imgTag(it.img, '') : esc(it.icon || '');
        const n = it.count ? countOf(ctx, its.indexOf(it)) : null;
        return `${aOpen(lk, 'hp-tile hp-t-' + toneOf(it.tone))}${ic ? `<span class="hp-ic">${ic}</span>` : ''}<span class="hp-tx"><b>${tx(it.head)}${n != null ? `<em class="hp-badge">${esc(fmtN(n))}</em>` : ''}</b>${hasText(it.text) ? `<span>${tx(it.text)}</span>` : ''}</span>${aClose(lk)}`; }).join('')}</div>`; }},
  buttons:{g:'gNav', ic:'⬭', l:['Boutons','Buttons'], frame:'none',
    def:() => ({items:[{label:L('Commencer','Get started'), solid:true, kind:'url', url:''}]}),
    spec:[{k:'list', p:'items', l:['Boutons','Buttons'], lab:it => T(it.label), nw:() => ({label:L('Bouton','Button'), solid:false, kind:'url', url:''}),
      spec:[{k:'text', p:'label', l:['Libellé','Label'], loc:true}, {k:'chk', p:'solid', l:['Bouton principal (plein)','Main button (filled)']}].concat(LINK_SPEC)}],
    r:(b, ctx) => { const its = b.items || []; if (!its.length) return ph(ctx, 'noItems');
      return `<div class="hp-btns">${its.map(it => { const lk = linkOf(it); return lk ? `<a class="hp-btn${it.solid ? ' hp-solid' : ''}" href="${esc(lk.href)}"${lk.attrs}>${tx(it.label)}</a>` : `<span class="hp-btn${it.solid ? ' hp-solid' : ''}">${tx(it.label)}</span>`; }).join('')}</div>`; }},
  search:{g:'gNav', ic:'⌕', l:['Recherche','Search'], frame:'card',
    def:() => ({ds:'', dataset:'', table:'', explorer:'', ph:L('Rechercher…','Search…','Cerca…'), btn:L('Rechercher','Search','Cerca')}),
    spec:[{k:'src', noPred:true}, {k:'explorer', p:'explorer', l:W.xExp}, {k:'text', p:'ph', l:W.xPh, loc:true}, {k:'text', p:'btn', l:W.xBtn, loc:true}],
    r:(b, ctx) => { if (!b.ds || !b.dataset || !b.table) return ctx.design ? `<div class="hp-ph">${esc(c('noSrc'))}</div>` : '';
      return `<div class="hp-srch" data-ds="${esc(b.ds)}" data-set="${esc(b.dataset)}" data-tbl="${esc(b.table)}" data-exp="${esc(b.explorer == null ? '' : b.explorer)}"><input type="search" placeholder="${esc(T(b.ph))}" aria-label="${esc(T(b.ph))}"><button type="button" class="hp-btn hp-solid" data-go="1">${tx(b.btn)}</button></div>`; }},
  links:{g:'gNav', ic:'≡', l:['Liste de liens','Link list'], frame:'panel', title:L('Liens utiles','Useful links'),
    def:() => ({items:[{label:L('Documentation','Documentation'), hint:L('',''), kind:'url', url:''}, {label:L('Contacter l’équipe MDM','Contact the MDM team'), hint:L('',''), kind:'url', url:''}]}),
    spec:[{k:'list', p:'items', l:['Liens','Links'], lab:it => T(it.label), nw:() => ({label:L('Lien','Link'), hint:L('',''), kind:'url', url:''}),
      spec:[{k:'text', p:'label', l:['Libellé','Label'], loc:true}, {k:'text', p:'hint', l:['Précision','Detail'], loc:true}].concat(LINK_SPEC)}],
    r:(b, ctx) => { const its = b.items || []; if (!its.length) return ph(ctx, 'noItems');
      return `<ul class="hp-links">${its.map(it => { const lk = linkOf(it) || {href:'#', attrs:''}; return `<li><a href="${esc(lk.href)}"${lk.attrs}><span>${tx(it.label)}${hasText(it.hint) ? `<small>${tx(it.hint)}</small>` : ''}</span></a></li>`; }).join('')}</ul>`; }},

  hero:{g:'gShow', ic:'▬', l:['Bannière','Banner'], frame:'none',
    def:() => ({ey:L('{date}','{date}'), head:L('{hello} {firstName}','{hello} {firstName}'), sub:L('Bienvenue sur votre espace de données de référence.','Welcome to your master data space.'), img:'', logo:'', color:'#07073C', ov:45, h:220, va:'center', dark:false,
      items:[{label:L('Accéder aux données','Go to the data'), solid:true, kind:'url', url:''}]}),
    spec:[{k:'text', p:'ey', l:['Sur-titre','Eyebrow'], loc:true}, {k:'text', p:'head', l:['Titre','Title'], loc:true}, {k:'area', p:'sub', l:['Sous-titre','Subtitle'], loc:true},
      {k:'img', p:'img', l:['Image de fond','Background image']}, {k:'color', p:'color', l:['Couleur de fond','Background colour']}, {k:'num', p:'ov', l:['Voile sur l’image (%)','Veil over the image (%)'], min:0, max:90},
      {k:'chk', p:'dark', l:['Texte foncé (fond clair)','Dark text (light background)']}, {k:'img', p:'logo', l:['Logo','Logo']},
      {k:'seg', p:'logoPos', l:W.logoPos, o:[['top', W.lpTop], ['left', W.lpLeft], ['corner', W.lpCorner]], when:o => !!o.logo}, {k:'num', p:'logoH', l:W.logoH, min:20, max:240, when:o => !!o.logo}, {k:'chk', p:'logoPlate', l:W.logoPlate, when:o => !!o.logo},
      {k:'num', p:'h', l:['Hauteur minimale (px)','Minimum height (px)'], min:80, max:800}, {k:'seg', p:'va', l:['Position verticale','Vertical position'], o:[['flex-start', W.top], ['center', W.middle], ['flex-end', ['Bas','Bottom']]]},
      {k:'list', p:'items', l:['Boutons','Buttons'], lab:it => T(it.label), nw:() => ({label:L('Bouton','Button'), solid:false, kind:'url', url:''}),
        spec:[{k:'text', p:'label', l:['Libellé','Label'], loc:true}, {k:'chk', p:'solid', l:['Bouton principal (plein)','Main button (filled)']}].concat(LINK_SPEC)}],
    r:(b, ctx, al) => { const bg = safeUrl(b.img, true); const col = HEX.test(b.color || '') ? b.color : '#07073C';
      const btns = (b.items || []).map(it => { const lk = linkOf(it); const cls = 'hp-btn' + (it.solid ? ' hp-solid' : b.dark ? '' : ' hp-light'); return lk ? `<a class="${cls}" href="${esc(lk.href)}"${lk.attrs}>${tx(it.label)}</a>` : `<span class="${cls}">${tx(it.label)}</span>`; }).join('');
      const lu = safeUrl(b.logo, true), lpos = pick(b.logoPos, ['top', 'left', 'corner'], 'top');
      const logo = lu ? `<img class="hp-logo${b.logoPlate ? ' plate' : ''}${lpos === 'corner' ? ' corner' : ''}" src="${esc(lu)}" alt="" style="--hp-lh:${Math.max(20, Math.min(240, +b.logoH || 56))}px">` : '';
      const text = `${hasText(b.ey) ? `<div class="hp-ey">${tx(b.ey)}</div>` : ''}<h2>${tx(b.head)}</h2>${hasText(b.sub) ? `<p class="hp-sub">${tx(b.sub)}</p>` : ''}${btns ? `<div class="hp-btns">${btns}</div>` : ''}`;
      const inner = !logo ? text : lpos === 'left' ? `<div class="hp-lrow">${logo}<div>${text}</div></div>` : lpos === 'top' ? logo + text : text;
      return `<div class="hp-hero hp-al-${pick(al, ['left', 'center', 'right'], 'left')}${b.dark ? ' hp-dark-text' : ''}" style="--hp-hero-bg:${esc(col)};${bg ? `background-image:url('${cssUrl(bg)}');` : ''}--hp-ov:${bg ? Math.max(0, Math.min(90, +b.ov || 0)) / 100 : 0};--hp-h:${Math.max(80, +b.h || 220)}px;--hp-va:${pick(b.va, ['flex-start', 'center', 'flex-end'], 'center')}">${lpos === 'corner' ? logo : ''}<div class="hp-in">${inner}</div></div>`; }},
  facts:{g:'gShow', ic:'#', l:['Chiffres clés','Key figures'], frame:'none',
    def:() => ({items:[{value:'1 250', label:L('Produits','Products'), sub:L('',''), tone:'accent', kind:'url', url:''}, {value:'98 %', label:L('Qualité','Quality'), sub:L('',''), tone:'ok', kind:'url', url:''}, {value:'12', label:L('À valider','To validate'), sub:L('',''), tone:'warn', kind:'url', url:''}]}),
    spec:[{k:'list', p:'items', l:['Chiffres','Figures'], lab:it => (it.value || '') + ' ' + T(it.label), nw:() => ({value:'0', label:L('Libellé','Label'), sub:L('',''), tone:'accent', kind:'url', url:''}),
      spec:[{k:'text', p:'value', l:['Valeur (si pas de comptage)','Value (when not counted)']}, {k:'text', p:'label', l:['Libellé','Label'], loc:true}, {k:'text', p:'sub', l:['Précision','Detail'], loc:true}, {k:'sel', p:'tone', l:W.tone, o:TONES}].concat(COUNT_SPEC)}],
    r:(b, ctx) => { const its = b.items || []; if (!its.length) return ph(ctx, 'noItems');
      return `<div class="hp-facts">${its.map((it, i) => { const lk = linkOf(it); const n = it.count ? countOf(ctx, i) : null; return `${aOpen(lk, 'hp-fact hp-t-' + toneOf(it.tone))}<b>${esc(n != null ? fmtN(n) : (it.value || ''))}</b><span>${tx(it.label)}</span>${hasText(it.sub) ? `<small>${tx(it.sub)}</small>` : ''}${aClose(lk)}`; }).join('')}</div>`; }},
  news:{g:'gShow', ic:'✉', l:['Actualités','News'], frame:'panel', title:L('Actualités','News'),
    def:() => ({items:[{date:new Date().toISOString().slice(0, 10), head:L('Nouvelle version du référentiel','New version of the master data'), text:L('Les nouveautés en quelques mots.','What is new, in a few words.'), img:'', kind:'url', url:''}]}),
    spec:[{k:'list', p:'items', l:['Actualités','News items'], lab:it => T(it.head), nw:() => ({date:new Date().toISOString().slice(0, 10), head:L('Titre','Title'), text:L('',''), img:'', kind:'url', url:''}),
      spec:[{k:'text', p:'date', l:['Date','Date'], ph:'2026-01-31'}, {k:'text', p:'head', l:['Titre','Title'], loc:true}, {k:'md', p:'text', l:['Texte','Text'], loc:true, rows:3}, {k:'img', p:'img', l:['Vignette','Thumbnail'], small:true}].concat(LINK_SPEC)}],
    r:(b, ctx) => { const its = b.items || []; if (!its.length) return ph(ctx, 'noItems');
      const fd = d => { if (!/^\d{4}-\d{2}-\d{2}$/.test(d || '')) return esc(d || ''); try { return esc(new Date(d + 'T12:00:00').toLocaleDateString(lang, {day:'numeric', month:'long', year:'numeric'})); } catch (_){ return esc(d); } };
      return `<ul class="hp-news">${its.map(it => { const lk = linkOf(it); const im = imgTag(it.img, '');
        return `<li class="${im ? '' : 'noimg'}">${im}<div>${it.date ? `<div class="d">${fd(it.date)}</div>` : ''}${lk ? `<a href="${esc(lk.href)}"${lk.attrs}><b>${tx(it.head)}</b></a>` : `<b>${tx(it.head)}</b>`}${hasText(it.text) ? `<div class="hp-md">${md(it.text)}</div>` : ''}</div></li>`; }).join('')}</ul>`; }},

  records:{g:'gData', ic:'☰', l:['Enregistrements d’une table','Table records'], frame:'panel', title:L('Enregistrements','Records'), data:true,
    def:() => ({ds:'', dataset:'', table:'', pred:'', view:'', cols:[], sort:'', desc:false, max:8, style:'table', showTotal:true, more:true, rowLink:true}),
    spec:[{k:'src'}, {k:'view', p:'view', l:W.view}, {k:'fields', p:'cols', l:W.cols, hint:W.colsHint}, {k:'field', p:'sort', l:W.sortBy, none:W.sortDef}, {k:'chk', p:'desc', l:W.desc, when:o => !!o.sort},
      {k:'num', p:'max', l:W.maxRows, min:1, max:50}, {k:'seg', p:'style', l:W.rStyle, o:[['table', W.sTable], ['list', W.sList], ['cards', W.sCards]]},
      {k:'chk', p:'showTotal', l:W.showTotal}, {k:'chk', p:'more', l:W.showMore}, {k:'text', p:'moreHref', l:W.href, mono:true, hint:W.hrefHint, when:o => o.more !== false}, {k:'chk', p:'rowLink', l:W.rowLink}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const open = r => b.rowLink !== false ? ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:r.pred}) : '';
      const rows = d.rows || [], cols = d.cols || [];
      let body;
      if (!rows.length) body = `<div class="hp-ph" style="border-style:solid">${esc(c('noData'))}</div>`;
      else if (b.style === 'list') body = `<ul class="hp-rl">${rows.map(r => { const u = open(r); const sub = (r.v || []).slice(1).filter(Boolean).join(' · ');
        const name = r.v && r.v[0] ? r.v[0] : r.label; const tip = ` title="${esc(sub ? name + ' · ' + sub : name)}"`;   /* a long value is cut: the whole text in the tooltip */
        return `<li>${u ? `<a href="${esc(u)}" target="_top"${tip}>` : `<div class="x"${tip}>`}<span><b>${esc(name)}</b>${sub ? `<small>${esc(sub)}</small>` : ''}</span>${u ? '</a>' : '</div>'}</li>`; }).join('')}</ul>`;
      else if (b.style === 'cards') body = `<div class="hp-rc">${rows.map(r => { const u = open(r);
        return `${u ? `<a href="${esc(u)}" target="_top">` : '<div>'}<b>${esc(r.label)}</b>${cols.map((col, i) => r.v[i] ? `<span><i>${esc(col.l)} :</i> ${esc(r.v[i])}</span>` : '').join('')}${u ? '</a>' : '</div>'}`; }).join('')}</div>`;
      else body = `<div class="hp-tbl-w"><table class="hp-tbl"><thead><tr>${cols.map(col => `<th>${esc(col.l)}</th>`).join('')}</tr></thead><tbody>${rows.map(r => { const u = open(r);
        return `<tr>${(r.v || []).map((v, i) => `<td title="${esc(v)}">${i === 0 && u ? `<a href="${esc(u)}" target="_top">${esc(v || r.label)}</a>` : esc(v)}</td>`).join('')}</tr>`; }).join('')}</tbody></table></div>`;
      const all = safeUrl(b.moreHref) || ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:b.pred}) + (d.viewPub ? (b.pred ? '&' : '?') + 'viewPublication=' + encodeURIComponent(d.viewPub) : '');
      const foot = `<div class="hp-rfoot"><span>${esc(rows.length < (d.total || 0) ? c('nRecOf', fmtN(rows.length), fmtN(d.total)) : c('nRec', fmtN(d.total || 0)))}</span>${b.more !== false ? `<a href="${esc(all)}" target="_top">${esc(c('more'))}</a>` : ''}</div>`;
      return body + foot; }},
  tasks:{g:'gData', ic:'✓', l:['Mes tâches','My tasks'], frame:'panel', title:L('Mes tâches','My tasks','Le mie attività'), data:true, noSrc:true,
    def:() => ({show:'all', pubs:[], sort:'oldest', max:6, summary:true, showWf:true, showTotal:true, more:true, empty:L(W.tEmptyDef[0], W.tEmptyDef[1])}),
    spec:[{k:'seg', p:'show', l:W.tShow, o:[['all', W.tAll], ['mine', W.tMine], ['offered', W.tOffered]]}, {k:'pubs', p:'pubs', l:W.tPubs, hint:W.tPubsHint},
      {k:'seg', p:'sort', l:W.tSort, o:[['oldest', W.tOldest], ['newest', W.tNewest]], hint:W.tLateFirst}, {k:'num', p:'max', l:W.maxRows, min:1, max:50},
      {k:'chk', p:'summary', l:W.tSummary}, {k:'chk', p:'showWf', l:W.tShowWf}, {k:'chk', p:'showTotal', l:W.showTotal}, {k:'chk', p:'more', l:W.tMore}, {k:'text', p:'empty', l:W.tEmpty, loc:true}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const rows = d.rows || [], tot = d.total || 0;
      const sum = b.summary !== false && tot ? `<div class="hp-tk-sum">${b.show !== 'offered' ? `<span class="hp-t-accent"><b>${fmtN(d.mine || 0)}</b> ${esc(c('tTaken'))}</span>` : ''}${b.show !== 'mine' ? `<span class="hp-t-info"><b>${fmtN(d.offered || 0)}</b> ${esc(c('tOfferedN'))}</span>` : ''}${d.late ? `<span class="hp-t-bad"><b>${fmtN(d.late)}</b> ${esc(c('tLate'))}</span>` : ''}</div>` : '';
      const body = !rows.length ? `<div class="hp-tk-empty"><span aria-hidden="true">✓</span>${tx(hasText(b.empty) ? b.empty : L(W.tEmptyDef[0], W.tEmptyDef[1]))}</div>`
        : `<ul class="hp-tk">${rows.map(r => { const u = taskUrl(r); const st = r.st === 'started' ? 'tStarted' : r.st === 'allocated' ? 'tAllocated' : 'tOfferedB';
          const sub = [b.showWf !== false ? (r.wf || r.pubL || r.pub) : (r.wf ? '' : r.pubL), r.st === 'offered' && r.to ? c('tTo', r.to) : '', r.since ? c('tSince', ago(r.since)) : ''].filter(Boolean).join(' · ');
          const tip = [r.l, r.d, r.wf, r.pubL].filter(Boolean).join('\n');
          return `<li class="${r.late ? 'late' : ''}"><a href="${esc(u)}" target="_top" title="${esc(tip)}"><span><b>${esc(r.l || r.pubL || '—')}</b>${sub ? `<small>${esc(sub)}</small>` : ''}</span>${r.late ? `<em class="hp-pill hp-t-bad">${esc(c('tLateB'))}</em>` : `<em class="hp-pill hp-t-${r.st === 'offered' ? 'info' : 'accent'}">${esc(c(st))}</em>`}</a></li>`; }).join('')}</ul>`;
      const foot = `<div class="hp-rfoot"><span>${esc(rows.length < tot ? c('nTaskOf', fmtN(rows.length), fmtN(tot)) : c('nTask', fmtN(tot)))}</span>${b.more !== false ? `<a href="${esc(taskUrl(null))}" target="_top">${esc(c('tInbox'))}</a>` : ''}</div>`;
      return sum + body + (rows.length || b.more !== false ? foot : '') + (d.cut ? `<p class="hp-qfoot">${esc(c('tCut'))}</p>` : ''); }},
  launch:{g:'gData', ic:'▶', l:['Démarrer une demande','Start a request'], frame:'panel', title:L('Démarrer une demande','Start a request','Avvia una richiesta'), data:true, noSrc:true,
    def:() => ({pubs:[], style:'tiles', desc:true}),
    spec:[{k:'pubs', p:'pubs', l:W.lPubs, hint:W.lPubsHint}, {k:'seg', p:'style', l:W.rStyle, o:[['tiles', W.lTiles], ['buttons', W.lButtons], ['list', W.sList]]}, {k:'chk', p:'desc', l:W.lDesc}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const ps = d.pubs || []; if (!ps.length) return `<div class="hp-tk-empty">${esc(c('lNone'))}</div>`;
      const at = p => `data-launch="${esc(p.k)}" data-ll="${esc(p.l)}"${ctx.design ? ` title="${esc(c('lDesign'))}"` : ''}`;
      if (b.style === 'buttons') return `<div class="hp-btns">${ps.map((p, i) => `<button type="button" class="hp-btn${i === 0 ? ' hp-solid' : ''}" ${at(p)}>${esc(p.l)}</button>`).join('')}</div>`;
      if (b.style === 'list') return `<ul class="hp-links hp-ln-list">${ps.map(p => `<li><button type="button" ${at(p)}><span>${esc(p.l)}${b.desc !== false && p.d ? `<small>${esc(p.d)}</small>` : ''}</span></button></li>`).join('')}</ul>`;
      return `<div class="hp-ln">${ps.map(p => `<button type="button" class="hp-ln-t" ${at(p)}><span class="hp-ln-ic" aria-hidden="true">▶</span><span><b>${esc(p.l)}</b>${b.desc !== false && p.d ? `<small>${esc(p.d)}</small>` : ''}</span></button>`).join('')}</div>`; }},
  recent:{g:'gData', ic:'↻', l:['Activité récente','Recent activity'], frame:'panel', title:L('Activité récente','Recent activity','Attività recente'), data:true,
    def:() => ({ds:'', dataset:'', table:'', what:'changed', who:'all', days:7, max:8, cols:[], showTotal:true, more:true}),
    spec:[{k:'src', noPred:true}, {k:'seg', p:'what', l:W.rWhat, o:[['changed', W.rChanged], ['created', W.rCreated]]}, {k:'seg', p:'who', l:W.rWho, o:[['all', W.rAnyone], ['me', W.rMe]]},
      {k:'num', p:'days', l:W.rDays, min:1, max:366}, {k:'num', p:'max', l:W.maxRows, min:1, max:50}, {k:'fields', p:'cols', l:W.rCols, hint:W.rColsHint}, {k:'chk', p:'showTotal', l:W.showTotal}, {k:'chk', p:'more', l:W.showMore}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const rows = d.rows || [];
      const body = !rows.length ? `<div class="hp-tk-empty">${esc(c('rNone'))}</div>` : `<ul class="hp-tk">${rows.map(r => { const u = ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:r.pred});
        const sub = [r.by ? (r.me ? c('rByMe') : c('rBy', r.by)) : '', r.t ? c('rAgo', ago(r.t)) : ''].concat((r.v || []).filter(Boolean)).filter(Boolean).join(' · ');
        return `<li><a href="${esc(u)}" target="_top" title="${esc(r.label)}"><span><b>${esc(r.label)}</b>${sub ? `<small>${esc(sub)}</small>` : ''}</span></a></li>`; }).join('')}</ul>`;
      const all = fmtN(d.total || 0) + (d.cut ? '+' : '');
      const foot = `<div class="hp-rfoot"><span>${esc(rows.length < (d.total || 0) ? c('nRecOf', fmtN(rows.length), all) : c('nRec', all))}</span>${b.more !== false ? `<a href="${esc(ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table}))}" target="_top">${esc(c('more'))}</a>` : ''}</div>`;
      return body + foot + (d.cut ? `<p class="hp-qfoot">${esc(c('rCut'))}</p>` : ''); }},
  due:{g:'gData', ic:'⏱', l:['Échéances','Due dates'], frame:'panel', title:L('Échéances','Due dates','Scadenze'), data:true,
    def:() => ({ds:'', dataset:'', table:'', pred:'', field:'', days:30, late:true, max:8, cols:[], showTotal:true, more:true}),
    spec:[{k:'src'}, {k:'field', p:'field', l:W.dField, none:W.dPick}, {k:'num', p:'days', l:W.dDays, min:0, max:3650}, {k:'chk', p:'late', l:W.dLate},
      {k:'num', p:'max', l:W.maxRows, min:1, max:50}, {k:'fields', p:'cols', l:W.rCols, hint:W.rColsHint}, {k:'chk', p:'showTotal', l:W.showTotal}, {k:'chk', p:'more', l:W.showMore}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const rows = d.rows || [];
      const sum = d.late ? `<div class="hp-tk-sum"><span class="hp-t-bad"><b>${fmtN(d.late)}</b> ${esc(c('dLateN'))}</span></div>` : '';
      const body = !rows.length ? `<div class="hp-tk-empty"><span aria-hidden="true">✓</span>${esc(c('dNone'))}</div>` : `<ul class="hp-tk">${rows.map(r => { const u = ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:r.pred});
        const n = r.d ? dayDiff(d.today, r.d) : null; const tone = n == null ? 'info' : n < 0 ? 'bad' : n <= 7 ? 'warn' : 'info';
        const when = n == null ? '' : n === 0 ? c('dToday') : n > 0 ? c('dIn', dur(n)) : c('dLateBy', dur(-n));
        const sub = [r.d ? fmtDay(r.d) : ''].concat((r.v || []).filter(Boolean)).filter(Boolean).join(' · ');
        return `<li class="${n != null && n < 0 ? 'late' : ''}"><a href="${esc(u)}" target="_top" title="${esc(r.label)}"><span><b>${esc(r.label)}</b>${sub ? `<small>${esc(sub)}</small>` : ''}</span>${when ? `<em class="hp-pill hp-t-${tone}">${esc(when)}</em>` : ''}</a></li>`; }).join('')}</ul>`;
      const foot = `<div class="hp-rfoot"><span>${esc(rows.length < (d.total || 0) ? c('nRecOf', fmtN(rows.length), fmtN(d.total)) : c('nRec', fmtN(d.total || 0)))}</span>${b.more !== false ? `<a href="${esc(ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:b.pred}))}" target="_top">${esc(c('more'))}</a>` : ''}</div>`;
      return sum + body + foot; }},
  chart:{g:'gData', ic:'▥', l:['Graphique','Chart'], frame:'panel', title:L('Répartition','Breakdown','Ripartizione'), data:true,
    def:() => ({ds:'', dataset:'', table:'', pred:'', by:'value', field:'', chart:'bars', groups:8, months:12}),
    spec:[{k:'src'}, {k:'seg', p:'by', l:W.cBy, o:[['value', W.cByValue], ['month', W.cByMonth]]}, {k:'field', p:'field', l:W.cField, none:W.cFieldNone},
      {k:'seg', p:'chart', l:W.qChart, o:[['bars', W.bars], ['donut', W.donut]], when:o => o.by !== 'month'}, {k:'num', p:'groups', l:W.cGroups, min:2, max:20, when:o => o.by !== 'month'},
      {k:'num', p:'months', l:W.cMonths, min:3, max:36, when:o => o.by === 'month'}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const gs = (d.groups || []).map(g => ({l:g.others ? c('cOthers') : g.empty ? c('cEmpty') : g.m ? fmtMonth(g.m) : g.l, n:g.n}));
      const foot = d.scanned != null && d.scanned < d.total ? `<p class="hp-qfoot">${esc(c('cScan', fmtN(d.scanned)))}</p>` : '';
      if (!gs.length || !gs.some(g => g.n)) return `<div class="hp-tk-empty">${esc(c('noData'))}</div>`;
      if (d.by === 'month'){ const mx = Math.max(1, ...gs.map(g => g.n)), W2 = 100 / gs.length;
        return `<div class="hp-mch" role="img" aria-label="${esc(gs.map(g => g.l + ' ' + g.n).join(', '))}">${gs.map((g, i) => `<div class="hp-mch-b" title="${esc(g.l)} · ${fmtN(g.n)}"><span>${g.n ? fmtN(g.n) : ''}</span><i style="height:${(g.n / mx * 100).toFixed(1)}%;background:${PAL[0]}"></i><small>${esc(g.l)}</small></div>`).join('')}</div>` + foot; }
      if (b.chart === 'donut'){ const tot = gs.reduce((a, g) => a + g.n, 0) || 1, C2 = 2 * Math.PI * 38; let off = 0;
        const arcs = gs.map((g, i) => { const len = g.n / tot * C2; const a = `<circle cx="60" cy="60" r="38" stroke="${PAL[i % PAL.length]}" stroke-dasharray="${Math.max(0, len - (gs.length > 1 ? 1.5 : 0)).toFixed(2)} ${C2.toFixed(2)}" stroke-dashoffset="${(-off).toFixed(2)}"/>`; off += len; return a; }).join('');
        return `<div class="hp-donut"><svg viewBox="0 0 120 120" aria-hidden="true">${arcs}</svg><ul>${gs.map((g, i) => `<li><i style="background:${PAL[i % PAL.length]}"></i><span title="${esc(g.l)}">${esc(g.l)}</span><b>${fmtN(g.n)}</b></li>`).join('')}</ul></div>` + foot; }
      const mx = Math.max(1, ...gs.map(g => g.n));
      return `<div class="hp-bars">${gs.map((g, i) => `<span title="${esc(g.l)}">${esc(g.l)}</span><span class="hp-bar"><i style="width:${(g.n / mx * 100).toFixed(1)}%;background:${PAL[i % PAL.length]}"></i></span><span style="color:var(--hp-title)">${fmtN(g.n)}</span>`).join('')}</div>` + foot; }},
  suspects:{g:'gData', ic:'⧉', l:['Doublons à décider','Suspects to decide'], frame:'none', data:true,
    def:() => ({ds:'', dataset:'', table:'', label:L('Doublons à décider','Suspects to decide','Duplicati da decidere'), tone:'warn'}),
    spec:[{k:'src', noPred:true}, {k:'text', p:'label', l:W.sLabel, loc:true}, {k:'sel', p:'tone', l:W.tone, o:TONES},
      {k:'explorer', p:'explorer', l:W.xExp, none:W.sExpNone}, {k:'tile', p:'tile', l:W.sTile, hint:W.sTileHint, when:o => o.explorer !== '' && o.explorer != null}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      /* the pairs to decide: an explorer of the table on one of its tiles when the block names one; else Suspected on
         Match and Merge 6.3, the suspect rows of MatchingResult before */
      const exp = b.explorer === '' || b.explorer == null ? '' : String(b.explorer);
      const u = exp ? explorerHref(b.ds, b.dataset, b.table, exp) : ebxUrl({ds:b.ds, dataset:d.mds, table:d.mdsTable || '/root/Suspected', pred:d.pred || ''});
      const xo = exp ? ` data-xopen="1" data-ds="${esc(b.ds)}" data-set="${esc(b.dataset)}" data-tbl="${esc(b.table)}" data-exp="${esc(exp)}" data-tile="${esc(b.tile || '')}"` : '';
      return `<div class="hp-facts"><a class="hp-fact hp-t-${toneOf(d.n ? b.tone : 'ok')}" href="${esc(u)}" target="_top" title="${esc(c(exp ? 'sExpOpen' : 'sMds'))}"${xo}><b>${esc(fmtN(d.n || 0))}</b><span>${tx(b.label)}</span><small>${esc(d.tableLabel || '')}</small></a></div>`; }},
  map:{g:'gData', ic:'⌖', l:['Carte des fiches','Records on a map'], frame:'panel', title:L('Sur la carte','On the map','Sulla mappa'), data:true,
    def:() => ({ds:'', dataset:'', table:'', pred:'', lat:'', lng:'', sub:'', max:300, h:360}),
    spec:[{k:'src'}, {k:'field', p:'lat', l:W.mLat, none:W.mPick}, {k:'field', p:'lng', l:W.mLng, none:W.mPick}, {k:'field', p:'sub', l:W.mSub, none:W.qNoGroup},
      {k:'num', p:'max', l:W.mMax, min:1, max:1000}, {k:'num', p:'h', l:W.mH, min:200, max:900}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const pts = (d.points || []).map(p => ({n:p.n, s:p.s || '', lat:p.lat, lon:p.lon, u:ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:p.pred})}));
      if (!pts.length) return `<div class="hp-tk-empty">${esc(c('mNone'))}</div>`;
      const all = (d.total || 0), n = pts.length;
      return `<div class="hp-map" data-map="${esc(JSON.stringify(pts))}" style="height:${Math.max(200, Math.min(900, +b.h || 360))}px"></div><div class="hp-rfoot"><span>${esc(n < all ? c('mPlacedOf', fmtN(n), fmtN(all)) : c('mPlaced', fmtN(n)))}</span><a href="${esc(ebxUrl({ds:b.ds, dataset:b.dataset, table:b.table, pred:b.pred}))}" target="_top">${esc(c('more'))}</a></div>`; }},
  quality:{g:'gData', ic:'◔', l:['Indicateurs qualité','Quality indicators'], frame:'panel', title:L('Qualité des données','Data quality'), data:true,
    def:() => ({ds:'', dataset:'', table:'', pred:'', cfields:[], group:'', chart:'donut', validation:true, good:90, warn:70}),
    spec:[{k:'src'}, {k:'fields', p:'cfields', l:W.qFields, hint:W.colsHint}, {k:'field', p:'group', l:W.qGroup, none:W.qNoGroup},
      {k:'seg', p:'chart', l:W.qChart, o:[['donut', W.donut], ['bars', W.bars]], when:o => !!o.group},
      {k:'chk', p:'validation', l:W.qValid, hint:W.qValidHint}, {k:'num', p:'good', l:W.qGood, min:1, max:100}, {k:'num', p:'warn', l:W.qWarn, min:0, max:100}],
    r:(b, ctx) => { const d = dataOf(b, ctx); if (typeof d === 'string') return d;
      const good = +b.good || 90, warn = +b.warn || 70;
      const toneP = v => v >= good ? 'ok' : v >= warn ? 'warn' : 'bad';
      const pct = v => (Math.round(v * 10) / 10).toLocaleString(lang) + ' %';
      const ring = (v, title, sub, most) => { const C2 = 2 * Math.PI * 40, f = Math.max(0, Math.min(100, v)) / 100 * C2;
        return `<div class="hp-qc hp-t-${toneP(v)}"><h4>${esc(title)}</h4><div class="hp-ring"><svg viewBox="0 0 100 100" aria-hidden="true"><circle class="bg" cx="50" cy="50" r="40"/><circle class="fg" cx="50" cy="50" r="40" stroke-dasharray="${f.toFixed(1)} ${C2.toFixed(1)}"/></svg><div>${most ? `<small>${esc(c('qAtMost'))}</small>` : ''}<b>${pct(v)}</b><span>${esc(sub)}</span></div></div></div>`; };
      const cut = !!d.reportCut, least = n => cut && n ? `<small>${esc(c('qAtLeast'))}</small>` : '';
      let html = ring(+d.completenessAvg || 0, c('qCompl'), c('qComplSub'));
      if (d.validPct != null) html += ring(+d.validPct, c('qValidT'), c('qValidSub'), cut);
      html += `<div class="hp-qc"><h4>${esc(d.tableLabel || c('qTotal'))}</h4><div class="hp-qn"><div class="hp-t-accent"><b>${fmtN(d.total || 0)}</b><span>${esc(c('qTotal'))}</span></div>${d.errors != null ? `<div class="hp-t-${d.recordsInError ? 'bad' : 'ok'}">${least(d.recordsInError)}<b>${fmtN(d.recordsInError)}</b><span>${esc(c('qInErr'))}</span></div><div class="hp-t-${d.errors ? 'bad' : 'ok'}">${least(d.errors)}<b>${fmtN(d.errors)}</b><span>${esc(c('qErrors'))}</span></div><div class="hp-t-${d.warnings ? 'warn' : 'ok'}">${least(d.warnings)}<b>${fmtN(d.warnings)}</b><span>${esc(c('qWarnings'))}</span></div>` : ''}</div></div>`;
      const fs = d.completeness || [];
      if (fs.length) html += `<div class="hp-qc"><h4>${esc(c('qByField'))}</h4><div class="hp-bars">${fs.map(f => `<span title="${esc(f.l)}">${esc(f.l)}</span><span class="hp-bar hp-t-${toneP(f.pct)}"><i style="width:${Math.max(0, Math.min(100, f.pct))}%"></i></span><span class="hp-t-${toneP(f.pct)}">${Math.round(f.pct)} %</span>`).join('')}</div></div>`;
      const gs = d.groups || [];
      if (gs.length){ const tot = gs.reduce((a, g) => a + g.n, 0) || 1;
        if (b.chart === 'bars') html += `<div class="hp-qc"><h4>${esc(c('qGroup'))} ${esc(d.groupLabel || '')}</h4><div class="hp-bars">${gs.map((g, i) => `<span title="${esc(g.l)}">${esc(g.l)}</span><span class="hp-bar"><i style="width:${(g.n / gs[0].n * 100).toFixed(1)}%;background:${PAL[i % PAL.length]}"></i></span><span style="color:var(--hp-title)">${fmtN(g.n)}</span>`).join('')}</div></div>`;
        else { const C2 = 2 * Math.PI * 38; let off = 0;
          const arcs = gs.map((g, i) => { const len = g.n / tot * C2; const a = `<circle cx="60" cy="60" r="38" stroke="${PAL[i % PAL.length]}" stroke-dasharray="${Math.max(0, len - (gs.length > 1 ? 1.5 : 0)).toFixed(2)} ${C2.toFixed(2)}" stroke-dashoffset="${(-off).toFixed(2)}"/>`; off += len; return a; }).join('');
          html += `<div class="hp-qc"><h4>${esc(c('qGroup'))} ${esc(d.groupLabel || '')}</h4><div class="hp-donut"><svg viewBox="0 0 120 120" aria-hidden="true">${arcs}</svg><ul>${gs.map((g, i) => `<li><i style="background:${PAL[i % PAL.length]}"></i><span title="${esc(g.l)}">${esc(g.l)}</span><b>${fmtN(g.n)}</b></li>`).join('')}</ul></div></div>`; } }
      return `<div class="hp-q">${html}</div>${d.scanned != null && d.scanned < d.total ? `<p class="hp-qfoot">${esc(c('qScan', fmtN(d.scanned)))}</p>` : ''}${cut ? `<p class="hp-qfoot">${esc(c('qCut'))}</p>` : ''}`; }}
};
const GROUPS = ['gShow', 'gData', 'gText', 'gMedia', 'gNav', 'gExt'];
/* blocks of other modules (HomeComponents): type "ext:<name>", drawn on the server; the palette lists those registered now */
function extR(b, ctx){ const d = dataOf(b, ctx); if (typeof d === 'string') return d;
  if (d.missing) return ctx.design ? `<div class="hp-ph">${esc(c('extMissing', d.name || String(b.type).slice(4)))}</div>` : '';
  return `<div class="hp-ext">${d.html || ''}</div>`; }
const EXT_GENERIC = {g:'gExt', ic:'◆', l:'', frame:'panel', data:true, noSrc:true, def:() => ({}), spec:[], r:extR};
(B.components || []).forEach(x => { if (!x || !x.n) return; const sp = x.spec && typeof x.spec === 'object' ? x.spec : {};
  const spec = (Array.isArray(sp.spec) ? sp.spec : []).filter(o => o && typeof o === 'object' && typeof o.k === 'string' && o.k !== 'sec' || o && o.k === 'sec');
  COMP['ext:' + x.n] = {g:'gExt', ic:'◆', l:x.l || x.n, frame:'panel', title:x.l || x.n, data:true, noSrc:!spec.some(o => o.k === 'src'), def:() => Object.assign({}, sp.def && typeof sp.def === 'object' ? sp.def : {}), spec, r:extR}; });
const compOf = t => COMP[t] || (String(t || '').startsWith('ext:') ? EXT_GENERIC : null);
const isData = t => DATA_T.has(t) || String(t || '').startsWith('ext:');
/* the charts' colours: the generated forms' palette */
const PAL = ['#7F17FF', '#3931EC', '#0B7A4B', '#B86E00', '#C73200', '#07073C', '#9E6BFF', '#5FA8A0', '#B9B3C2'];
/* a data block's data, or the html to show instead (placeholder, stale settings, error) */
const DATA = B.data || {};
const DSIG = {};
const SRC_KEYS = ['ds', 'dataset', 'table', 'pred', 'view', 'cols', 'sort', 'desc', 'max', 'cfields', 'group', 'validation', 'field', 'days', 'late', 'what', 'who', 'by', 'months', 'groups', 'lat', 'lng', 'sub'];
/* the blocks whose data is read on the server */
const DATA_T = new Set(['records', 'quality', 'tasks', 'launch', 'recent', 'due', 'chart', 'suspects', 'map']);
function sigOf(b){ if (!b) return ''; if (b.type === 'tasks') return JSON.stringify(['tasks']); if (b.type === 'launch') return JSON.stringify(['launch', b.pubs]);
  if (String(b.type).startsWith('ext:')) return JSON.stringify(b);
  if (DATA_T.has(b.type)) return JSON.stringify(SRC_KEYS.map(k => b[k]));
  return JSON.stringify((b.items || []).map(it => it.kind === 'ebx' && it.count ? [it.ds, it.dataset, it.table, it.pred] : 0)); }
function dataOf(b, ctx){
  if (!(compOf(b.type) && compOf(b.type).noSrc) && (!b.ds || !b.dataset || !b.table)) return ctx.design ? `<div class="hp-ph">${esc(c('noSrc'))}</div>` : '';
  const d = ctx.data;
  if (ctx.design && (!d || DSIG[ctx.id] !== sigOf(b))) return `<div class="hp-stale">${esc(c('stale'))}<button type="button" class="btn small" data-refresh="1">${esc(c('refresh'))}</button></div>`;
  if (!d) return '';
  if (d.error) return `<div class="hp-err">${esc(d.error === 'denied' ? c('denied') : d.error === 'unavailable' ? c('unavailable') : d.error)}</div>`;
  return d;
}

/* the appearance and audience settings every component has */
const COMMON = [
  {k:'sec', l:W.appearance},
  {k:'sel', p:'frame', l:W.frame, o:[['none', W.fNone], ['card', W.fCard], ['panel', W.fPanel], ['tone', W.fTone]]},
  {k:'text', p:'title', l:W.bTitle, loc:true, when:o => o.frame && o.frame !== 'none'},
  {k:'text', p:'note', l:W.bNote, loc:true, when:o => o.frame === 'panel'},
  {k:'sel', p:'tone', l:W.tone, o:TONES, when:o => o.frame === 'tone'},
  {k:'seg', p:'align', l:W.align, o:[['left', W.left], ['center', W.center], ['right', W.right]]},
  {k:'sel', p:'pad', l:W.pad, o:[['', W.pdDef], ['0', W.pd0], ['s', W.sS], ['l', W.sL]], when:o => o.frame && o.frame !== 'none'},
  {k:'color', p:'bg', l:W.bg, when:o => o.frame && o.frame !== 'none'},
  {k:'num', p:'minH', l:W.minH, min:0, max:2000},
  {k:'sec', l:W.audience},
  {k:'roles', p:'roles', l:W.roles, hint:W.rolesHint},
  {k:'chk', p:'mob', l:W.mob}
];

/* ======================= the page ======================= */
let seq = Date.now() % 100000;
const nid = p => p + (++seq).toString(36);
function newBlock(P, type){
  const C = COMP[type]; const id = nid('b');
  P.blocks[id] = Object.assign({type, frame:C.frame || 'none'}, C.tone ? {tone:C.tone} : {}, C.title ? {title:C.title} : {}, C.def());
  return id;
}
const newRow = (n, cols) => ({id:nid('r'), cols:n, ratio:'1'.repeat(n), c:cols || Array.from({length:n}, () => [])});
function normalize(p){
  const P = p && typeof p === 'object' ? JSON.parse(JSON.stringify(p)) : {};
  P.v = 1; P.settings = Object.assign({maxW:'full', gap:'14'}, P.settings && typeof P.settings === 'object' ? P.settings : {});
  P.settings.maxW = String(P.settings.maxW); P.settings.gap = String(P.settings.gap);
  P.blocks = P.blocks && typeof P.blocks === 'object' ? P.blocks : {};
  P.rows = Array.isArray(P.rows) ? P.rows.filter(r => r && Array.isArray(r.c)) : [];
  P.rows.forEach(r => { r.id = r.id || nid('r'); r.cols = Math.max(1, Math.min(4, +r.cols || r.c.length || 1));
    while (r.c.length < r.cols) r.c.push([]); if (r.c.length > r.cols){ const extra = r.c.splice(r.cols).flat(); r.c[r.cols - 1].push(...extra); }
    r.c = r.c.map(col => (Array.isArray(col) ? col : []).filter(id => P.blocks[id])); });
  return P;
}
/* the starting page of a new home page */
function template(){
  const P = normalize({settings:{maxW:'full'}});
  const hero = newBlock(P, 'hero'), tiles = newBlock(P, 'tiles'), text = newBlock(P, 'text'), news = newBlock(P, 'news'), facts = newBlock(P, 'facts');
  P.blocks[text].frame = 'panel'; P.blocks[text].title = L('À propos','About');
  P.blocks[text].text = L('Cette page d’accueil se compose par glisser-déposer : **textes**, **images**, **photos**, **vidéos**, contenus externes, raccourcis vers les données…\n\nModifiez-la avec « Modifier la page ».',
    'This home page is built by drag and drop: **texts**, **images**, **photos**, **videos**, external content, shortcuts to the data…\n\nChange it with “Edit the page”.');
  P.rows.push(newRow(1, [[hero]]), newRow(1, [[tiles]]), Object.assign(newRow(2, [[text, facts], [news]]), {ratio:'21'}));
  return P;
}
const PRESETS = {1:['1'], 2:['11', '21', '12', '31', '13'], 3:['111', '211', '121', '112'], 4:['1111']};
const gridOf = r => { const rt = String(r.ratio || ''); const parts = rt.length === r.cols ? rt.split('') : Array(r.cols).fill('1'); return parts.map(x => `minmax(0,${+x || 1}fr)`).join(' '); };
const sameRole = (a, b) => String(a).toLowerCase() === String(b).toLowerCase();
function visibleFor(b, as){ if (!as || !b.roles || !b.roles.length) return true; return b.roles.some(r => sameRole(r, 'everyone') || as.some(m => sameRole(m, r))); }
function roleL(k){ const d = B.directory && B.directory.roles ? B.directory.roles.find(r => sameRole(r.k, k)) : null; return d ? d.l : k; }

/* one block, in its frame */
function renderBlock(b, id, ctx0){
  const C = compOf(b.type);
  const ctx = Object.assign({}, ctx0, {id, data:DATA[id]});
  const al = pick(b.align, ['left', 'center', 'right'], 'left');
  let inner = C ? C.r(b, ctx, al) : (ctx.design ? `<div class="hp-ph">${esc(c('unknown', b.type))}</div>` : '');
  const fr = pick(b.frame, ['none', 'card', 'panel', 'tone'], 'none');
  const cls = ['hp-fr', 'hp-fr-' + fr, 'hp-al-' + al];
  if (fr === 'tone') cls.push('hp-t-' + pick(b.tone, TONES.map(x => x[0]), 'info'));
  if (b.pad && fr !== 'none') cls.push('hp-pd-' + pick(b.pad, ['0', 's', 'l'], ''));
  const st = [];
  if (b.bg && fr !== 'none' && HEX.test(b.bg)) st.push('background:' + b.bg);
  if (+b.minH > 0) st.push('min-height:' + Math.min(2000, +b.minH) + 'px');
  const tot = ['records', 'tasks', 'recent', 'due'].includes(b.type) && b.showTotal !== false && ctx.data && ctx.data.total != null && !ctx.data.error ? `<span class="hp-cnt">· ${esc(fmtN(ctx.data.total) + (ctx.data.cut && b.type === 'recent' ? '+' : ''))}</span>` : '';
  const hd = fr !== 'none' && hasText(b.title) ? `<div class="hp-hd"><div><h3>${tx(b.title)}${tot}</h3>${fr === 'panel' && hasText(b.note) ? `<p>${tx(b.note)}</p>` : ''}</div></div>` : '';
  const body = `<div class="${cls.join(' ')}"${st.length ? ` style="${st.join(';')}"` : ''}>${hd}${inner}</div>`;
  if (!ctx.design) return `<div class="hp-b${b.mob ? ' hp-mob-hide' : ''}">${body}</div>`;
  const hidden = !visibleFor(b, ctx.as);
  const tag = `<div class="btag"><span>${esc(C ? cl(C.l) : b.type)}</span>${b.roles && b.roles.length ? `<span class="role">${esc(hidden ? c('hidden') : c('vis', b.roles.map(roleL).join(', ')))}</span>` : ''}</div>`;
  return `<div class="hp-b blk${b.mob ? ' hp-mob-hide' : ''}${hidden ? ' hidden-as' : ''}${ctx.sel && ctx.sel.k === 'block' && ctx.sel.id === id ? ' sel' : ''}" draggable="true" data-drag="block" data-id="${esc(id)}">${tag}${body}</div>`;
}
/* the whole page; ctx: {design, as (roles or null), stack, sel} */
function renderPage(P, ctx){
  const s = P.settings || {};
  const style = [`--hp-max:${s.maxW === 'full' || !+s.maxW ? 'none' : (+s.maxW) + 'px'}`, `--hp-gap:${Math.max(4, Math.min(48, +s.gap || 14))}px`];
  if (HEX6.test(s.accent || '')) style.push(`--hp-accent:${s.accent}`, `--hp-accent-ink:${s.accent}`, `--hp-dash:${s.accent}66`, `--hp-soft:${s.accent}1A`);
  let html = '';
  P.rows.forEach((r, ri) => {
    const cols = r.c.map((col, ci) => {
      const blocks = col.filter(id => P.blocks[id] && (ctx.design || visibleFor(P.blocks[id], ctx.as))).map(id => renderBlock(P.blocks[id], id, ctx)).join('');
      return ctx.design ? `<div class="hp-col" data-drop="col" data-ri="${ri}" data-ci="${ci}" data-empty="${esc(c('dropHere'))}">${blocks}</div>` : (blocks || r.cols > 1 ? `<div class="hp-col">${blocks}</div>` : '');
    }).join('');
    if (!ctx.design && !cols.replace(/<div class="hp-col"><\/div>/g, '')) return;
    const rc = ['hp-row', 'hp-c' + r.cols, 'hp-al-' + pick(r.al, ['start', 'stretch', 'center'], 'start')];
    if (r.bg) rc.push('hp-rb-' + pick(r.bg, ['paper', 'soft', 'navy'], 'none'));
    if (r.pad) rc.push('hp-rp-' + pick(r.pad, ['s', 'm', 'l'], 'none'));
    if (ctx.design){
      if (ctx.sel && ctx.sel.k === 'row' && ctx.sel.id === r.id) rc.push('sel');
      html += `<div class="hp-gap" data-drop="gap" data-ri="${ri}"></div>`;
      html += `<div class="${rc.join(' ')}" data-row="${esc(r.id)}" style="grid-template-columns:${gridOf(r)}"><div class="hp-rowtag"><button type="button" data-rowact="sel" data-r="${esc(r.id)}">${esc(c('row'))} · ${r.cols}</button><button type="button" data-rowact="up" data-r="${esc(r.id)}" title="${esc(c('up'))}">↑</button><button type="button" data-rowact="down" data-r="${esc(r.id)}" title="${esc(c('down'))}">↓</button><button type="button" data-rowact="del" data-r="${esc(r.id)}" title="${esc(c('delRow'))}">✕</button></div>${cols}</div>`;
    } else html += `<div class="${rc.join(' ')}" style="grid-template-columns:${gridOf(r)}">${cols}</div>`;
  });
  if (ctx.design){
    html += `<div class="hp-gap" data-drop="gap" data-ri="${P.rows.length}"></div>`;
    html += `<div class="hp-addrow">${[1, 2, 3, 4].map(n => `<button type="button" data-addrow="${n}" data-drop="addrow" data-n="${n}">${esc(c('addRow'))} · ${esc(c('cols' + n))}</button>`).join('')}</div>`;
  }
  return `<div class="hp-page${ctx.stack ? ' hp-stack' : ''}" style="${style.join(';')}">${html}</div>`;
}
function shellStyle(P){
  const s = P.settings || {}; const st = [];
  if (HEX.test(s.bg || '')) st.push('--hp-bg-page:' + s.bg);
  const im = safeUrl(s.bgImg, true); if (im) st.push(`background-image:url('${cssUrl(im)}')`);
  return st.join(';');
}

/* carousels and the gallery's lightbox */
let timers = [];
function wireLive(box){
  timers.forEach(clearInterval); timers = [];
  box.querySelectorAll('.hp-map[data-map]').forEach(m => { try { drawMap(m); } catch (_){ /* the list stays */ } });
  box.querySelectorAll('.hp-srch input').forEach(i => i.addEventListener('keydown', e => { if (e.key === 'Enter'){ e.preventDefault(); e.stopPropagation(); if (!i.closest('.hp-canvas.design')) runSearch(i.closest('.hp-srch')); } }));
  box.querySelectorAll('.hp-car').forEach(car => {
    const slides = [...car.querySelectorAll(':scope > .hp-sl')], dots = [...car.querySelectorAll('.hp-dots button')]; if (slides.length < 2) return;
    let i = 0; const show = k => { i = (k + slides.length) % slides.length; slides.forEach((s, j) => s.classList.toggle('on', j === i)); dots.forEach((d, j) => d.classList.toggle('on', j === i)); };
    car._show = d => show(i + d); car._go = show;
    const every = +car.dataset.every; if (every > 0 && !window.matchMedia('(prefers-reduced-motion: reduce)').matches){ const t = setInterval(() => { if (!car.matches(':hover')) show(i + 1); }, every * 1000); timers.push(t); }
  });
}
function liveClick(e, design){
  const nav = e.target.closest('[data-car]'), dot = e.target.closest('[data-dot]');
  if (nav || dot){ const car = e.target.closest('.hp-car'); e.preventDefault(); e.stopPropagation(); if (car && car._show){ if (nav) car._show(+nav.dataset.car); else car._go(+dot.dataset.dot); } return true; }
  const mz = e.target.closest('[data-mz]'); if (mz){ e.preventDefault(); e.stopPropagation(); const m = mz.closest('.hp-map'); if (m && m._zoom) m._zoom(+mz.dataset.mz); return true; }
  const go = !design && e.target.closest('.hp-srch [data-go]'); if (go){ e.preventDefault(); runSearch(go.closest('.hp-srch')); return true; }
  const xo = !design && e.target.closest('[data-xopen]');
  if (xo && !e.ctrlKey && !e.metaKey && !e.shiftKey){ e.preventDefault(); const t = xo.dataset; openExplorer(t.ds, t.set, t.tbl, t.exp, '', t.tile); return true; }
  const ln = e.target.closest('[data-launch]');
  if (ln){ e.preventDefault(); if (design) return true; if (window.confirm(c('lConfirm', ln.dataset.ll || ln.dataset.launch))) submit('launch', {target:ln.dataset.launch}); return true; }
  const im = !design && e.target.closest('img[data-lb]');
  if (im){ e.preventDefault(); const lb = document.createElement('div'); lb.className = 'hp-lb'; lb.innerHTML = `<img src="${esc(im.src)}" alt=""><span>${esc(im.dataset.cap || '')}</span>`;
    const close = () => { lb.remove(); document.removeEventListener('keydown', k); }; const k = ev => { if (ev.key === 'Escape') close(); };
    lb.addEventListener('click', close); document.addEventListener('keydown', k); document.body.appendChild(lb); return true; }
  return false;
}

/* ======================= reading the page ======================= */
/* what this user sees: their own page, or the variant of their roles, or the standard page (chosen on the server) */
const saved = B.view ? normalize(B.view) : B.page && B.page.body ? normalize(B.page.body) : null;
[B.page && B.page.body].concat(B.page && B.page.body && B.page.body.variants || [], [B.view, B.baseView, B.mine]).forEach(src => {
  if (src && src.blocks) Object.keys(DATA).forEach(id => { if (src.blocks[id]) DSIG[id] = sigOf(src.blocks[id]); }); });
function noticeHtml(){ return B.notice ? `<div class="hp-notice${B.noticeError ? ' err' : ''}" role="status">${esc(B.notice)}</div>` : ''; }
function mountView(){
  document.body.classList.remove('hp-building');
  const P = saved;
  const top = [];
  if (!B.installed && B.canEdit) top.push(`<div class="hp-notice err">${esc(c('notInstalled'))}</div>`);
  if (B.page && B.page.missing) top.push(`<div class="hp-notice err">${esc(c('missing', B.page.missing))}</div>`);
  const btns = (B.viewKind === 'personal' ? `<span class="hp-mine">${esc(c('youPersonal'))}${B.baseChanged ? ' · ' + esc(c('refChanged')) : ''}</span><button type="button" class="hp-editbtn ghost" id="hp-reset">${esc(c('backToRef'))}</button>` : '')
    + (B.personal && B.installed ? `<button type="button" class="hp-editbtn" id="hp-perso">${esc(c('personalize'))}</button>` : '')
    + (B.canEdit && B.installed ? `<button type="button" class="hp-editbtn" id="hp-edit">${esc(c('edit'))}</button>` : '');
  const bar = btns ? `<div class="hp-editbar">${btns}</div>` : '';
  let content;
  if (!P || !P.rows.some(r => r.c.some(col => col.length))) content = `<div class="hp-page"><div class="hp-empty"><b>${esc(c(B.page && B.page.code ? 'emptyView' : 'noPage'))}</b><span>${esc(c('emptyViewSub'))}</span></div></div>`;
  else content = renderPage(P, {design:false, as:B.view ? null : B.canEdit ? B.myRoles || [] : null});
  const anns = annHtml(B.announcements, false);
  root.innerHTML = `<div class="hp-shell" style="${P ? shellStyle(P) : ''}">${bar}${top.length || B.notice || anns ? `<div class="hp-page" style="padding-bottom:0">${noticeHtml()}${top.join('')}${anns}</div>` : ''}${content}</div>`;
  B.notice = null;
  wireLive(root);
  root.onclick = e => { if (liveClick(e, false)) return; if (e.target.closest('#hp-edit')) return B.full ? mountBuilder('edit') : submitView('edit'); if (e.target.closest('#hp-perso')) return mountBuilder('personal');
    if (e.target.closest('#hp-reset') && confirm(c('backToRefQ'))) submitView('resetPersonal');
    const ok = e.target.closest('[data-ann]'); if (ok){ const box = ok.closest('.hp-ann'); if (box) box.remove(); submit('readAnnouncement', {target:ok.dataset.ann}); } };
}

/* ======================= the builder ======================= */
/* KIND "edit": the page itself, its standard version and its variants (one per group of roles, in priority order, as
   the layout designer's form variants); KIND "personal": the user's own page, built from the variant they get. */
let KIND = 'edit', ALLV = [], vi = 0, LAY = {personal:false, ann:[]};
let P, meta, history = [], dirty = false, mode = 'design', width = 'wide', asRole = '', sel = null, palQ = '', pendingSnap = false, built = false;
/* "changed, not saved" is the page compared with what it was when the builder opened (an undo back there is not a change);
   a new page, a preview and a draft sent back by the server are unsaved whatever happens */
let base = '', forced = false;
const stateKey = body => (body || JSON.stringify(toBody())) + '\u0000' + JSON.stringify([meta.label, meta.editors, meta.isDefault]);
function recheck(body){ if (dirty && !forced) dirty = stateKey(body) !== base; }
const $ = s => root.querySelector(s);
function snapshot(){ history.push(JSON.stringify({P, meta, ALLV, vi, LAY})); if (history.length > 80) history.shift(); dirty = true; }
function undo(){ const h = history.pop(); if (!h) return; const o = JSON.parse(h); meta = o.meta; LAY = o.LAY; ALLV = o.ALLV; vi = o.vi; P = KIND === 'edit' ? ALLV[vi].P : o.P;
  if (sel && sel.k === 'block' && !P.blocks[sel.id]) sel = null; recheck(); renderAll(); }
/* the stored page <-> the standard page and its variants */
function fromBody(body){
  const b = body && typeof body === 'object' ? body : template();
  LAY = {personal:!!b.personal, ann:Array.isArray(b.announcements) ? JSON.parse(JSON.stringify(b.announcements)).map(a => Object.assign(a, {dismiss:a.dismiss !== false})) : []};
  ALLV = [{id:'std', name:null, roles:[], P:normalize({settings:b.settings, rows:b.rows, blocks:b.blocks})}]
    .concat((Array.isArray(b.variants) ? b.variants : []).map(v => ({id:v.id || nid('v'), name:v.name || {}, roles:(v.roles || []).slice(), P:normalize(v)})));
  vi = 0; P = ALLV[0].P;
}
const pageOf = x => ({settings:x.P.settings, rows:x.P.rows, blocks:x.P.blocks});
function toBody(){
  if (KIND === 'personal') return Object.assign({v:1}, {settings:P.settings, rows:P.rows, blocks:P.blocks});
  const out = Object.assign({v:1}, pageOf(ALLV[0]));
  if (LAY.personal) out.personal = true;
  if (LAY.ann && LAY.ann.length) out.announcements = LAY.ann;
  if (ALLV.length > 1) out.variants = ALLV.slice(1).map(v => Object.assign({id:v.id, name:v.name, roles:v.roles}, pageOf(v)));
  return out;
}
const vName = v => v.id === 'std' ? c('stdPage') : (T(v.name) || c('variant'));
function variantFor(m){ for (let i = 1; i < ALLV.length; i++) if (ALLV[i].roles.length && ALLV[i].roles.some(r => m.some(x => sameRole(x, r)))) return i; return 0; }
function useVariant(i){ vi = Math.max(0, Math.min(ALLV.length - 1, i)); P = ALLV[vi].P; if (sel && sel.k !== 'page') sel = null; }
/* a copy of a variant: new block ids, so that each one's data stays its own */
function cloneP(src){
  const o = JSON.parse(JSON.stringify(src)); const map = {}; const blocks = {};
  Object.keys(o.blocks).forEach(id => { const n = nid('b'); map[id] = n; blocks[n] = o.blocks[id]; if (DATA[id]){ DATA[n] = DATA[id]; DSIG[n] = DSIG[id]; } });
  o.blocks = blocks; o.rows.forEach(r => { r.id = nid('r'); r.c = r.c.map(col => col.map(id => map[id] || id)); });
  return o;
}
function newVariant(){
  snapshot(); const src = ALLV[vi];
  ALLV.push({id:nid('v'), name:{[lang]:c('newVariantName') + ' ' + ALLV.length}, roles:[], P:cloneP(src.P)});
  useVariant(ALLV.length - 1); sel = {k:'page'}; renderAll();
}
function locate(id){ for (let ri = 0; ri < P.rows.length; ri++){ const r = P.rows[ri]; for (let ci = 0; ci < r.c.length; ci++){ const k = r.c[ci].indexOf(id); if (k >= 0) return {r, ri, ci, k}; } } return null; }
function removeRef(id, keepRow){ const Lc = locate(id); if (!Lc) return null; Lc.r.c[Lc.ci].splice(Lc.k, 1); if (!keepRow) dropIfEmpty(Lc.r); return Lc.r; }
/* a one-column row left empty goes; a row of several columns stays, its empty columns are drop zones */
function dropIfEmpty(r){ if (r && r.cols === 1 && !r.c[0].length){ const i = P.rows.indexOf(r); if (i >= 0) P.rows.splice(i, 1); } }
const rowById = id => P.rows.find(r => r.id === id);
function setCols(r, n){ n = Math.max(1, Math.min(4, n)); while (r.c.length < n) r.c.push([]); if (r.c.length > n){ const extra = r.c.splice(n).flat(); r.c[n - 1].push(...extra); } r.cols = n; r.ratio = '1'.repeat(n); }
function pageChars(){ return JSON.stringify(toBody()).length; }
const asList = () => asRole ? [asRole] : null;

function mountBuilder(kind){
  if (built && kind && kind !== KIND) built = false;
  if (!built){
    KIND = kind || 'edit'; history = []; sel = null; asRole = '';
    if (KIND === 'personal'){ P = normalize(B.mine || B.baseView || saved || template()); ALLV = []; vi = 0; }
    else fromBody(B.page && B.page.body ? B.page.body : null);
    meta = {code:(B.page && B.page.code) || (B.page && B.page.missing) || 'home', label:(B.page && B.page.label) || T(L('Accueil','Home')), editors:(B.page && B.page.editors) || '', isDefault:!!(B.page && B.page.isDefault), fresh:!(B.page && B.page.code)};
    forced = !!(KIND === 'edit' && meta.fresh || B.preview || B.draft); if (forced) dirty = true;
    if (B.draftLabel) meta.label = B.draftLabel;
    base = stateKey();
    built = true;
  }
  document.body.classList.add('hp-building');
  const pers = KIND === 'personal';
  const pages = (B.pages || []).slice(); if (meta.fresh && !pages.some(p => p.code === meta.code)) pages.unshift({code:meta.code, label:meta.label + ' *'});
  const pageOpts = pages.map(p => `<option value="${esc(p.code)}"${p.code === meta.code ? ' selected' : ''}>${esc(p.label || p.code)}${p.isDefault ? ' ★' : ''}</option>`).join('');
  const roles = (B.directory && B.directory.roles) || [];
  root.innerHTML = `<div class="ld-app" id="hp-b"><div class="wrap">
  ${noticeHtml()}${B.draft ? `<div class="explain">${esc(c('draft'))}</div>` : ''}${!B.installed ? `<div class="notice err">${esc(c('notInstalled'))}</div>` : ''}
  <header class="top">
    ${pers ? `<div class="brand"><b>${esc(c('personalBuilder'))}</b><span>${esc(c('personalFrom', meta.label))}<span id="hp-brand" hidden></span><span id="hp-brand-code" hidden></span></span></div>` : `<div class="brand"><b>${esc(c('builder'))} · <span id="hp-brand">${esc(meta.label)}</span></b><span>${esc(B.serviceKey || '')} · ${esc(B.pageParam || 'hpPage')}=<span id="hp-brand-code">${esc(meta.code)}</span></span></div>
    <div class="pick"><label for="hp-pg">${esc(c('pagePick'))}</label><div style="display:flex;gap:6px"><select id="hp-pg">${pageOpts}</select>${B.canManage ? `<button type="button" class="btn ghost" id="hp-new">${esc(c('newPage'))}</button>` : ''}</div></div>
    <div class="pick"><label for="hp-var">${esc(c('variant'))}</label><select id="hp-var" class="varsel"></select></div>`}
    <div class="pick"><label for="hp-lang">${esc(c('language'))}</label><select id="hp-lang">${LOCALES.map(l => `<option value="${esc(l)}"${l === lang ? ' selected' : ''}>${esc(l)}${l === DEF ? ' ★' : ''}</option>`).join('')}</select></div>
    <div class="pick"><label>${esc(c('mode'))}</label><div class="seg"><button type="button" id="hp-m-design" aria-pressed="true">${esc(c('design'))}</button><button type="button" id="hp-m-preview" aria-pressed="false">${esc(c('preview'))}</button></div></div>
    <div class="pick"><label>${esc(c('width'))}</label><div class="seg"><button type="button" data-w="wide" aria-pressed="true">${esc(c('wDesk'))}</button><button type="button" data-w="mid" aria-pressed="false">${esc(c('wTab'))}</button><button type="button" data-w="narrow" aria-pressed="false">${esc(c('wMob'))}</button></div></div>
    ${pers ? '' : `<div class="pick"><label for="hp-as">${esc(c('as'))}</label><select id="hp-as"></select></div>`}
    <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap"><span class="status saved" id="hp-status"></span><button type="button" class="btn ghost" id="hp-refresh" title="${esc(c('refreshTip'))}">${esc(c('refresh'))}</button><button type="button" class="btn ghost" id="hp-pset" aria-pressed="false">${esc(c('pageSettings'))}</button><button type="button" class="btn ghost" id="hp-undo" disabled>${esc(c('undo'))}</button><button type="button" class="btn primary" id="hp-save"${B.installed ? '' : ' disabled'}>${esc(c('save'))}</button>${pers && B.hasMine ? `<button type="button" class="btn ghost" id="hp-reset">${esc(c('backToRef'))}</button>` : ''}<button type="button" class="btn ghost" id="hp-quit">${esc(c('quit'))}</button></div>
  </header>
  <div class="bench">
    <aside class="side palette"><div class="side-hd"><h2>${esc(c('palette'))}</h2><input type="search" class="search" id="hp-psearch" placeholder="${esc(c('search'))}"></div><div class="side-bd" id="hp-palette" data-drop="palette"></div></aside>
    <section class="canvas-wrap"><div class="canvas-bar" id="hp-cbar"></div><div class="hp-canvas design" id="hp-canvas"></div></section>
    <aside class="side inspector" aria-label="${esc(c('selection'))}"><div class="side-hd"><div class="insp-hd"><h2>${esc(c('selection'))}</h2><button type="button" class="btn small ghost insp-close" id="hp-insp-close">✕</button></div></div><div class="side-bd" id="hp-insp"></div></aside>
    <div class="bin" id="hp-bin" data-drop="palette" role="note" title="${esc(c('binTip'))}" aria-label="${esc(c('binTip'))}"><span class="bin-tip">${esc(c('dropRemove'))}</span><span class="bin-ic" aria-hidden="true"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><g class="lid"><path d="M3 6h18"/><path d="M9 6V4h6v2"/></g><path d="M5 6l1 14h12l1-14"/><path d="M10 10v7M14 10v7"/></svg></span></div>
  </div>
  <datalist id="hp-rolelist">${roles.map(r => `<option value="${esc(r.k)}">${esc(r.l)}</option>`).join('')}</datalist>
  <dialog class="ld-dlg" id="hp-dlg" aria-labelledby="hp-dlg-t"><div class="ld-dlg-hd"><h2 id="hp-dlg-t">${esc(c('newTitle'))}</h2></div><div class="ld-dlg-bd">
    <div class="fld"><label for="hp-n-code">${esc(c('newCode'))}</label><input type="text" id="hp-n-code" class="mono" maxlength="80"></div>
    <div class="fld"><label for="hp-n-label">${esc(c('newLabel'))}</label><input type="text" id="hp-n-label" maxlength="200"></div>
    <div class="fld"><label for="hp-n-from">${esc(c('newFrom'))}</label><select id="hp-n-from"><option value="tpl">${esc(c('fromTpl'))}</option><option value="blank">${esc(c('fromBlank'))}</option><option value="copy">${esc(c('fromCopy'))}</option></select></div>
    <p class="explain" id="hp-n-err" hidden></p>
    <div class="row-btns"><button type="button" class="btn primary" id="hp-n-ok">${esc(c('create'))}</button><button type="button" class="btn ghost" id="hp-n-cancel">${esc(c('cancel'))}</button></div></div></dialog>
</div></div>`;
  B.notice = null;
  bindBuilder();
  renderAll();
}

/* ---------- palette ---------- */
function renderPalette(){
  const q = palQ.trim().toLowerCase();
  const html = GROUPS.map(g => { const items = Object.keys(COMP).filter(k => COMP[k].g === g && (!q || cl(COMP[k].l).toLowerCase().includes(q) || k.includes(q)));
    if (!items.length) return '';
    return `<div class="pgroup"><span>${esc(c(g))}</span>${items.map(k => `<button type="button" class="pitem" draggable="true" data-drag="new" data-type="${k}"><span class="hp-pal-ic" aria-hidden="true">${esc(COMP[k].ic)}</span><span class="tx"><b>${esc(cl(COMP[k].l))}</b></span></button>`).join('')}</div>`; }).join('');
  $('#hp-palette').innerHTML = (html || `<p class="hint">${esc(c('noMatch'))}</p>`) + `<p class="hint">${esc(c('help2'))}</p>`;
}

/* ---------- canvas ---------- */
function renderCanvas(){
  const cv = $('#hp-canvas');
  cv.className = 'hp-canvas ' + (mode === 'design' ? 'design' : 'preview') + (width === 'wide' ? '' : ' ' + width);
  cv.setAttribute('style', shellStyle(P));
  const anns = KIND === 'edit' ? (LAY.ann || []).filter(a => !asRole || !(a.roles && a.roles.length) || a.roles.some(r => sameRole(r, asRole))) : B.announcements;
  cv.innerHTML = (anns && anns.length ? `<div class="hp-page" style="padding-bottom:0">${annHtml(anns, KIND === 'edit')}</div>` : '') + renderPage(P, {design:mode === 'design', as:asList(), stack:width === 'narrow', sel});
  wireLive(cv);
  const nb = Object.keys(P.blocks).length;
  $('#hp-cbar').innerHTML = `${KIND === 'edit' && ALLV.length > 1 ? `<span class="asline" style="margin:0">${esc(c('editingVariant', vName(ALLV[vi]), vi === 0 ? c('forOthers') : (ALLV[vi].roles.map(roleL).join(', ') || c('noRoleYet'))))}</span>` : ''}<span><b>${P.rows.length}</b> ${esc(UI ? 'rows' : 'lignes')} · <b>${nb}</b> ${esc(UI ? 'components' : 'composants')} · ${esc(lang)}</span><span>${esc(c('help1'))}</span>`;
}

/* ---------- inspector ---------- */
const getP = (o, p) => p.split('.').reduce((a, k) => a == null ? a : a[k], o);
function setP(o, p, v){ const ks = p.split('.'); let a = o; for (let i = 0; i < ks.length - 1; i++){ if (a[ks[i]] == null || typeof a[ks[i]] !== 'object') a[ks[i]] = /^\d+$/.test(ks[i + 1]) ? [] : {}; a = a[ks[i]]; } a[ks[ks.length - 1]] = v; }
function ctl(s, o, base){
  if (s.when && !s.when(o)) return '';
  const p = base + (s.p || ''), v = s.p ? getP(o, s.p) : null, lab = esc(cl(s.l)), hint = s.hint ? `<p class="hint">${esc(cl(s.hint))}</p>` : '';
  const id = 'hp-f-' + p.replace(/\W/g, '_');
  switch (s.k){
    case 'sec': return `<h3 class="hp-sec">${lab}</h3>`;
    case 'text': case 'area': case 'md': {
      const loc = !!s.loc; const cur = loc ? (v && typeof v === 'object' ? (v[lang] || '') : (v || '')) : (v == null ? '' : String(v));
      const plh = loc && v && typeof v === 'object' && !v[lang] ? T(v) : (s.ph || '');
      const attrs = `id="${id}" data-f="${esc(p)}" data-t="${loc ? 'loc' : 'str'}" placeholder="${esc(plh)}"${s.mono ? ' class="mono"' : ''}`;
      const input = s.k === 'text' ? `<input type="text" ${attrs} value="${esc(cur)}">` : `<textarea ${attrs} rows="${s.rows || (s.k === 'md' ? 6 : 2)}">${esc(cur)}</textarea>`;
      return `<div class="fld"><label for="${id}">${lab}${loc && LOCALES.length > 1 ? ` <span class="hint">· ${esc(lang)}</span>` : ''}</label>${input}${s.k === 'md' ? `<p class="hp-vars">${esc(c('help4'))}</p>` : ''}${hint}</div>`; }
    case 'dt': { const cur = String(v == null ? '' : v).trim().replace(' ', 'T'); const val = cur.length === 10 ? cur + (s.end ? 'T23:59' : 'T00:00') : cur.slice(0, 16); // a date alone: the whole day
      return `<div class="fld"><label for="${id}">${lab}</label><div class="hp-imgrow"><input type="datetime-local" id="${id}" data-f="${esc(p)}" data-t="str" value="${esc(val)}">${cur ? `<button type="button" class="btn small ghost" data-clear="${esc(p)}">✕</button>` : ''}</div>${hint}</div>`; }
    case 'num': return `<div class="fld"><label for="${id}">${lab}</label><input type="number" id="${id}" data-f="${esc(p)}" data-t="num" value="${esc(v == null ? '' : v)}"${s.min != null ? ` min="${s.min}"` : ''}${s.max != null ? ` max="${s.max}"` : ''}>${hint}</div>`;
    case 'chk': return `<label class="chk"><input type="checkbox" data-f="${esc(p)}" data-t="chk"${v ? ' checked' : ''}> ${lab}</label>${hint}`;
    case 'sel': return `<div class="fld"><label for="${id}">${lab}</label><select id="${id}" data-f="${esc(p)}" data-t="str">${s.o.map(([k, l]) => `<option value="${esc(k)}"${String(v == null ? '' : v) === k ? ' selected' : ''}>${esc(cl(l))}</option>`).join('')}</select>${hint}</div>`;
    case 'seg': return `<div class="fld"><span class="l">${lab}</span><div class="seg" style="height:auto;flex-wrap:wrap">${s.o.map(([k, l]) => `<button type="button" data-seg="${esc(p)}" data-v="${esc(k)}" aria-pressed="${String(v == null ? s.o[0][0] : v) === k}">${esc(cl(l))}</button>`).join('')}</div>${hint}</div>`;
    case 'color': return `<div class="fld"><label for="${id}">${lab}</label><div class="hp-colorrow"><input type="color" data-f="${esc(p)}" data-t="str" value="${esc(/^#[0-9a-f]{6}$/i.test(v || '') ? v : '#ffffff')}"><input type="text" id="${id}" data-f="${esc(p)}" data-t="str" value="${esc(v || '')}" placeholder="#RRGGBB" class="mono"></div>${hint}</div>`;
    case 'img': { const u = safeUrl(v, true);
      return `<div class="fld"${s.small ? ' data-small="1"' : ''}><label for="${id}">${lab}</label>${u && !s.small ? `<img class="hp-thumb" src="${esc(u)}" alt="">` : ''}<div class="hp-imgrow"><input type="text" id="${id}" data-f="${esc(p)}" data-t="str" value="${esc(v && String(v).startsWith('data:') ? '' : (v || ''))}" placeholder="${esc(v && String(v).startsWith('data:') ? (UI ? 'imported image' : 'image importée') : 'https://…')}"><button type="button" class="btn small ghost" data-upload="${esc(p)}">${esc(c('upload'))}</button>${v ? `<button type="button" class="btn small ghost" data-clear="${esc(p)}">✕</button>` : ''}</div>${s.small ? '' : `<p class="hint">${esc(c('uploadHint'))}</p>`}</div>`; }
    case 'sub': { const so = v || {}; return `<div class="fld"><span class="l">${lab}</span><div class="hp-item">${s.spec.map(x => ctl(x, so, p + '.')).join('')}</div></div>`; }
    case 'list': { const arr = Array.isArray(v) ? v : [];
      return `<div class="fld"><span class="l">${lab} · ${arr.length}</span><div class="hp-items">${arr.map((it, i) => `<div class="hp-item"><div class="hp-item-hd"><b>${i + 1}. ${esc((s.lab && s.lab(it)) || c('item'))}</b><button type="button" data-li="up" data-p="${esc(p)}" data-i="${i}" title="${esc(c('up'))}">↑</button><button type="button" data-li="down" data-p="${esc(p)}" data-i="${i}" title="${esc(c('down'))}">↓</button><button type="button" data-li="dup" data-p="${esc(p)}" data-i="${i}" title="${esc(c('dup'))}">⧉</button><button type="button" data-li="del" data-p="${esc(p)}" data-i="${i}" title="${esc(c('del'))}">✕</button></div>${s.spec.map(x => ctl(x, it, p + '.' + i + '.')).join('')}</div>`).join('')}<button type="button" class="btn small" data-li="add" data-p="${esc(p)}">${esc(c('add'))}</button></div></div>`; }
    case 'src': { const cat = B.catalog || [];
      if (!cat.length) return ['ds', 'dataset', 'table'].map((k, i) => ctl({k:'text', p:k, l:[W.ds, W.dsSet, W.dsTable][i], mono:i === 2}, o, base)).join('') + (s.noPred ? '' : ctl({k:'text', p:'pred', l:W.dsPred, mono:true, hint:W.ebxHint}, o, base));
      const sp = cat.find(x => x.k === o.ds), st = sp && sp.datasets.find(x => x.n === o.dataset);
      const opt = (val, lab, cur) => `<option value="${esc(val)}"${val === cur ? ' selected' : ''}>${esc(lab)}</option>`;
      return `<h3 class="hp-sec">${esc(c('src'))}</h3>
        <div class="fld"><label>${esc(c('ds'))}</label><select data-f="${esc(base)}ds" data-t="src">${opt('', c('dsPick'), o.ds || '')}${cat.map(x => opt(x.k, x.l + (x.l !== x.k ? ' (' + x.k + ')' : ''), o.ds)).join('')}${o.ds && !sp ? opt(o.ds, o.ds, o.ds) : ''}</select></div>
        <div class="fld"><label>${esc(c('dsSet'))}</label><select data-f="${esc(base)}dataset" data-t="src">${opt('', c('setPick'), o.dataset || '')}${(sp ? sp.datasets : []).map(x => opt(x.n, x.l, o.dataset)).join('')}${o.dataset && !st ? opt(o.dataset, o.dataset, o.dataset) : ''}</select></div>
        <div class="fld"><label>${esc(c('dsTable'))}</label><select data-f="${esc(base)}table" data-t="src">${opt('', c('tblPick'), o.table || '')}${(st ? st.tables : []).map(x => opt(x.p, x.l + ' — ' + x.p, o.table)).join('')}${o.table && !(st && st.tables.some(x => x.p === o.table)) ? opt(o.table, o.table, o.table) : ''}</select></div>
        ${s.noPred ? '' : ctl({k:'text', p:'pred', l:W.dsPred, mono:true, hint:W.ebxHint}, o, base)}
        <div class="row-btns"><button type="button" class="btn small" data-refresh="1">${esc(c('refresh'))}</button></div>`; }
    case 'view': { const d = DATA[sel && sel.id] || {}; const vs = d.views || [];
      return `<div class="fld"><label for="${id}">${lab}</label><select id="${id}" data-f="${esc(p)}" data-t="str"><option value="">${esc(c('viewNone'))}</option>${vs.map(x => `<option value="${esc(x.k)}"${x.k === v ? ' selected' : ''}>${esc(x.l)}</option>`).join('')}${v && !vs.some(x => x.k === v) ? `<option value="${esc(v)}" selected>${esc(v)}</option>` : ''}</select>${vs.length ? '' : `<p class="hint">${esc(c('viewHint'))}</p>`}</div>`; }
    case 'field': { const fs = (DATA[sel && sel.id] || {}).fields || [];
      return `<div class="fld"><label for="${id}">${lab}</label><select id="${id}" data-f="${esc(p)}" data-t="str"><option value="">${esc(cl(s.none))}</option>${fs.map(f => `<option value="${esc(f.p)}"${f.p === v ? ' selected' : ''}>${esc(f.l)}</option>`).join('')}${v && !fs.some(f => f.p === v) ? `<option value="${esc(v)}" selected>${esc(v)}</option>` : ''}</select>${fs.length ? '' : `<p class="hint">${esc(c('fieldsAfter'))}</p>`}</div>`; }
    case 'fields': { const fs = (DATA[sel && sel.id] || {}).fields || []; const arr = Array.isArray(v) ? v : [];
      const all = fs.concat(arr.filter(x => !fs.some(f => f.p === x)).map(x => ({p:x, l:x})));
      return `<div class="fld"><span class="l">${lab}${arr.length ? ` · ${arr.length}` : ''}</span>${all.length ? `<div class="hp-checks">${all.map(f => `<label><input type="checkbox" data-pick="${esc(p)}" value="${esc(f.p)}"${arr.includes(f.p) ? ' checked' : ''}> ${esc(f.l)}<small>${esc(f.p)}</small></label>`).join('')}</div>` : `<p class="hint">${esc(c('fieldsAfter'))}</p>`}${hint}</div>`; }
    case 'pubs': { const ws = B.workflows || []; const arr = Array.isArray(v) ? v : [];
      if (!ws.length && KIND === 'edit') return `<div class="fld"><label for="${id}">${lab}</label><input type="text" id="${id}" data-f="${esc(p)}" data-t="list" class="mono" value="${esc(arr.join(', '))}">${`<p class="hint">${esc(c('tPubsTyped'))}</p>`}</div>`;
      const all = ws.concat(arr.filter(x => !ws.some(w => w.k === x)).map(x => ({k:x, l:x})));
      return `<div class="fld"><span class="l">${lab}${arr.length ? ` · ${arr.length}` : ''}</span><div class="hp-checks">${all.map(w => `<label><input type="checkbox" data-pick="${esc(p)}" value="${esc(w.k)}"${arr.includes(w.k) ? ' checked' : ''}> ${esc(w.l)}${w.l !== w.k ? `<small>${esc(w.k)}</small>` : ''}</label>`).join('')}</div>${hint}</div>`; }
    case 'explorer': { const xs = (B.explorers || []).filter(x => !o.table || x.t === o.table);
      return `<div class="fld"><label for="${id}">${lab}</label><select id="${id}" data-f="${esc(p)}" data-t="num"><option value="">${esc(s.none ? cl(s.none) : c('xExpNone'))}</option>${xs.map(x => `<option value="${x.id}"${+v === x.id ? ' selected' : ''}>${esc(x.l)} (#${x.id})</option>`).join('')}${v !== '' && v != null && !xs.some(x => x.id === +v) ? `<option value="${esc(v)}" selected>#${esc(v)}</option>` : ''}</select>${hint}</div>`; }
    case 'tile': { const x = (B.explorers || []).find(e => e.id === +o.explorer), ts = (x && x.tiles) || [];
      return `<div class="fld"><label for="${id}">${lab}</label><select id="${id}" data-f="${esc(p)}" data-t="str"><option value="">${esc(c('sTileNone'))}</option>${ts.map(t => `<option value="${esc(t.id)}"${t.id === v ? ' selected' : ''}>${esc(t.l)}</option>`).join('')}${v && !ts.some(t => t.id === v) ? `<option value="${esc(v)}" selected>${esc(v)}</option>` : ''}</select>${hint}</div>`; }
    case 'roles': { const arr = Array.isArray(v) ? v : [];
      return `<div class="fld"><span class="l">${lab}</span><div class="chips">${arr.map((r, i) => `<button type="button" class="chip on" data-rmrole="${esc(p)}" data-i="${i}" title="${esc(c('del'))}">${esc(roleL(r))} ✕</button>`).join('')}</div><input type="text" list="hp-rolelist" data-addrole="${esc(p)}" placeholder="${esc(c('roleAdd'))}" class="search">${hint}</div>`; }
  }
  return '';
}
const COMMON_PERSONAL = COMMON.filter(x => x.p !== 'roles' && !(x.k === 'sec' && x.l === W.audience));
const specOf = id => { const b = P.blocks[id]; const C = b && compOf(b.type); const common = KIND === 'personal' ? COMMON_PERSONAL : COMMON; return C ? C.spec.concat(common) : common; };
/* "Profiles and variants": personalisation, the variants and their roles, who gets what */
function audHtml(){
  const roles = ((B.directory && B.directory.roles) || []).filter(r => !sameRole(r.k, 'administrator'));
  let h = `<h3 class="hp-sec">${esc(c('audTitle'))}</h3>
    <label class="chk"><input type="checkbox" data-lay="personal"${LAY.personal ? ' checked' : ''}> ${esc(c('personalOn'))}</label><p class="hint">${esc(c('personalHint'))}</p>
    <p class="hint">${esc(c('variantsHint'))}</p><div class="vars">`;
  ALLV.forEach((v, i) => {
    const sub = i === 0 ? c('forOthers') : v.roles.length ? v.roles.map(roleL).join(', ') : c('noRoleYet');
    h += `<div class="varx${i === vi ? ' cur' : ''}"><span class="vn">${i === 0 ? '★' : i}</span><div class="vt"><b>${esc(vName(v))}</b><small>${esc(sub)}</small></div><div class="vb">${i === vi ? `<span class="pill">${esc(c('editing'))}</span>` : `<button type="button" class="btn small ghost" data-vact="open" data-i="${i}">${esc(c('openV'))}</button>`}${i > 1 ? `<button type="button" class="btn small ghost" data-vact="up" data-i="${i}" aria-label="${esc(c('up'))}">↑</button>` : ''}${i > 0 && i < ALLV.length - 1 ? `<button type="button" class="btn small ghost" data-vact="down" data-i="${i}" aria-label="${esc(c('down'))}">↓</button>` : ''}</div></div>`;
  });
  h += `</div><div class="row-btns"><button type="button" class="btn small" data-vact="new">${esc(c('newVariantOpt'))}</button></div>`;
  if (vi > 0){ const v = ALLV[vi];
    h += `<div class="fld"><label for="hp-vname">${esc(c('variantName'))}${LOCALES.length > 1 ? ` <span class="hint">· ${esc(lang)}</span>` : ''}</label><input type="text" id="hp-vname" data-vname="1" value="${esc((v.name && v.name[lang]) || '')}" placeholder="${esc(T(v.name))}"></div>
      <div class="fld"><span class="l">${esc(c('variantRoles'))}</span><div class="chips">${v.roles.map((r, i) => `<button type="button" class="chip on" data-vrm="${i}" title="${esc(c('del'))}">${esc(roleL(r))} ✕</button>`).join('')}</div><input type="text" list="hp-rolelist" data-vaddrole="1" placeholder="${esc(c('roleAdd'))}" class="search"></div>
      <div class="row-btns"><button type="button" class="btn small ghost" data-vact="del" data-i="${vi}" style="border-color:#C73200;color:#C73200">${esc(c('delVariant'))}</button></div>`; }
  if (ALLV.length > 1 && roles.length) h += `<h3 class="hp-sec">${esc(c('whoGets'))}</h3><div class="list-mini">${roles.map(r => `<label style="justify-content:space-between"><span>${esc(r.l)}</span><span style="color:var(--muted)">${esc(vName(ALLV[variantFor([r.k])]))}</span></label>`).join('')}</div>`;
  return h;
}
function renderInspector(){
  const box = $('#hp-insp'); const bench = root.querySelector('.bench');
  bench.classList.toggle('has-sel', !!sel);
  root.querySelectorAll('#hp-pset').forEach(b => b.setAttribute('aria-pressed', !!(sel && sel.k === 'page')));
  if (sel && sel.k === 'block' && P.blocks[sel.id]){
    const b = P.blocks[sel.id], C = compOf(b.type);
    box.innerHTML = `<div class="insp" data-target="block"><div><div class="kind">${esc(C ? cl(C.l) : b.type)}</div></div>
      <div class="row-btns"><button type="button" class="btn small ghost" data-bact="up">↑ ${esc(c('up'))}</button><button type="button" class="btn small ghost" data-bact="down">↓ ${esc(c('down'))}</button><button type="button" class="btn small ghost" data-bact="dup">${esc(c('dup'))}</button><button type="button" class="btn small ghost" data-bact="del">${esc(c('del'))}</button></div>
      ${specOf(sel.id).map(s => ctl(s, b, '')).join('')}</div>`;
    return;
  }
  if (sel && sel.k === 'row' && rowById(sel.id)){
    const r = rowById(sel.id);
    box.innerHTML = `<div class="insp" data-target="row"><div><div class="kind">${esc(c('row'))} ${P.rows.indexOf(r) + 1}</div></div>
      <div class="fld"><span class="l">${esc(c('columns'))}</span><div class="seg">${[1, 2, 3, 4].map(n => `<button type="button" data-cols="${n}" aria-pressed="${r.cols === n}">${n}</button>`).join('')}</div></div>
      ${PRESETS[r.cols].length > 1 ? `<div class="fld"><span class="l">${esc(c('ratio'))}</span><div class="seg" style="height:auto;flex-wrap:wrap">${PRESETS[r.cols].map(x => `<button type="button" data-ratio="${x}" aria-pressed="${r.ratio === x}">${x.split('').join(' : ')}</button>`).join('')}</div></div>` : ''}
      ${ctl({k:'sel', p:'bg', l:W.rowBg, o:[['', W.none], ['paper', W.paper], ['soft', W.soft], ['navy', W.navy]]}, r, '')}
      ${ctl({k:'sel', p:'pad', l:W.rowPad, o:[['', W.none], ['s', W.sS], ['m', W.sM], ['l', W.sL]]}, r, '')}
      ${ctl({k:'seg', p:'al', l:W.rowAlign, o:[['start', W.top], ['stretch', W.stretch], ['center', W.middle]]}, r, '')}
      <div class="row-btns"><button type="button" class="btn small ghost" data-rowact="up" data-r="${esc(r.id)}">↑ ${esc(c('up'))}</button><button type="button" class="btn small ghost" data-rowact="down" data-r="${esc(r.id)}">↓ ${esc(c('down'))}</button><button type="button" class="btn small ghost" data-rowact="del" data-r="${esc(r.id)}">${esc(c('delRow'))}</button></div></div>`;
    return;
  }
  /* nothing selected: the page */
  const s = P.settings;
  const ver = B.page && B.page.version && !meta.fresh ? c('version', B.page.version, B.page.updatedOn || '', B.page.updatedBy || '') : c('notYet');
  const layout = `${ctl({k:'sel', p:'maxW', l:W.maxW, o:[['1000', ['1 000 px','1,000 px']], ['1200', ['1 200 px','1,200 px']], ['1440', ['1 440 px','1,440 px']], ['full', W.full]]}, s, 'settings.')}
    ${ctl({k:'sel', p:'gap', l:W.gapL, o:[['8', W.sS], ['14', W.sM], ['24', W.sL]]}, s, 'settings.')}
    ${ctl({k:'color', p:'bg', l:W.bgPage}, s, 'settings.')}
    ${ctl({k:'img', p:'bgImg', l:W.bgImg}, s, 'settings.')}
    ${ctl({k:'color', p:'accent', l:W.accent}, s, 'settings.')}`;
  if (KIND === 'personal'){
    box.innerHTML = `<div class="insp" data-target="page"><div class="empty-insp"><ol><li>${esc(c('help1'))}</li><li>${esc(c('help3'))}</li></ol></div><h3 class="hp-sec">${esc(c('pageSettings'))}</h3>${layout}</div>`;
    return;
  }
  box.innerHTML = `<div class="insp" data-target="page">
    <div class="empty-insp"><ol><li>${esc(c('help1'))}</li><li>${esc(c('help3'))}</li></ol></div>
    ${audHtml()}
    <div data-target="lay"><h3 class="hp-sec">${esc(c('annTitle'))}</h3><p class="hint">${esc(c('annHint', B.timeZone || ''))}</p>${ctl(ANN_LIST, LAY, '')}</div>
    <h3 class="hp-sec">${esc(c('pageSettings'))}${ALLV.length > 1 ? ' · ' + esc(vName(ALLV[vi])) : ''}</h3>
    <div class="fld"><label for="hp-meta-label">${esc(c('label'))}</label><input type="text" id="hp-meta-label" data-meta="label" value="${esc(meta.label)}" maxlength="200"></div>
    <div class="fld"><span class="l">${esc(c('code'))}</span><span class="hp-code">${esc(meta.code)}</span><p class="hint">${esc(c('codeHint', B.pageParam || 'hpPage', B.serviceKey || ''))}</p></div>
    ${B.canManage ? `<label class="chk"><input type="checkbox" data-meta="isDefault"${meta.isDefault ? ' checked' : ''}> ${esc(c('isDefault'))}</label>
    <div class="fld"><label for="hp-meta-ed">${esc(c('editors'))}</label><input type="text" id="hp-meta-ed" data-meta="editors" list="hp-rolelist" value="${esc(meta.editors)}" placeholder="role1, role2"><p class="hint">${esc(c('editorsHint'))}</p></div>` : ''}
    ${layout}
    <p class="hp-meta">${esc(ver)}</p>
    ${B.canManage && !meta.fresh ? `<div class="row-btns"><button type="button" class="btn small ghost" id="hp-del" style="border-color:#C73200;color:#C73200">${esc(c('delPage'))}</button></div>` : ''}
  </div>`;
}
/* the object the inspector's inputs write into */
function targetOf(el){ const t = el.closest('[data-target]'); if (!t) return null; const k = t.dataset.target;
  if (k === 'block') return sel && sel.k === 'block' ? P.blocks[sel.id] : null; if (k === 'row') return sel && sel.k === 'row' ? rowById(sel.id) : null; if (k === 'page') return P; if (k === 'lay') return LAY; return null; }

function renderStatus(){
  const st = $('#hp-status'); const body = JSON.stringify(toBody()); const big = body.length > 1800000;
  recheck(body);
  st.className = 'status ' + (dirty || big ? 'dirty' : 'saved');
  st.textContent = big ? c('tooBig', Math.round(body.length / 1024)) : meta.fresh ? c('unsaved') : dirty ? c('dirty') : c('saved');
  $('#hp-undo').disabled = !history.length;
  $('#hp-brand').textContent = meta.label; $('#hp-brand-code').textContent = meta.code;
  const vs = $('#hp-var'); if (vs) vs.innerHTML = ALLV.map((v, i) => `<option value="${i}"${i === vi ? ' selected' : ''}>${esc(vName(v))}${i > 0 && v.roles.length ? ' · ' + esc(v.roles.map(roleL).join(', ')) : ''}</option>`).join('') + `<option value="new">${esc(c('newVariantOpt'))}</option>`;
  $('#hp-m-design').setAttribute('aria-pressed', mode === 'design'); $('#hp-m-preview').setAttribute('aria-pressed', mode === 'preview');
  root.querySelectorAll('[data-w]').forEach(b => b.setAttribute('aria-pressed', b.dataset.w === width));
  const used = new Set(); (KIND === 'edit' ? ALLV.map(v => v.P) : [P]).forEach(p => Object.values(p.blocks).forEach(b => (b.roles || []).forEach(r => used.add(r))));
  ALLV.forEach(v => v.roles.forEach(r => used.add(r)));
  ((B.directory && B.directory.roles) || []).forEach(r => used.add(r.k));
  if ($('#hp-as')) $('#hp-as').innerHTML = `<option value="">${esc(c('asAll'))}</option>` + [...used].map(r => `<option value="${esc(r)}"${sameRole(r, asRole) ? ' selected' : ''}>${esc(roleL(r))}</option>`).join('');
  $('#hp-bin').hidden = mode !== 'design';
  const stale = Object.keys(P.blocks).some(id => { const b = P.blocks[id]; return (isData(b.type) || (b.items || []).some(it => it.kind === 'ebx' && it.count)) && DSIG[id] !== sigOf(b); });
  $('#hp-refresh').dataset.stale = stale ? '1' : '';
}
/* a redraw removes the focused input, whose blur fires "change" again: never redraw inside a redraw */
let busy = false;
function renderAll(){ if (busy) return; busy = true; try { renderPalette(); renderCanvas(); renderInspector(); renderStatus(); } finally { busy = false; } }
let rt = 0; function soon(){ clearTimeout(rt); rt = setTimeout(() => { renderCanvas(); renderStatus(); }, 120); }

/* ---------- adding, moving, removing ---------- */
function addFromPalette(type){
  snapshot(); const id = newBlock(P, type);
  const Lc = sel && sel.k === 'block' ? locate(sel.id) : null;
  if (Lc) Lc.r.c[Lc.ci].splice(Lc.k + 1, 0, id);
  else if (sel && sel.k === 'row' && rowById(sel.id)) rowById(sel.id).c[0].push(id);
  else P.rows.push(newRow(1, [[id]]));
  sel = {k:'block', id}; renderAll();
  const el = $(`#hp-canvas [data-id="${id}"]`); if (el) el.scrollIntoView({block:'nearest', behavior:'smooth'});
}
function blockAct(a){
  const id = sel && sel.id; const Lc = id && locate(id); if (!Lc) return; snapshot();
  const col = Lc.r.c[Lc.ci];
  if (a === 'del'){ removeRef(id); delete P.blocks[id]; sel = null; }
  if (a === 'dup'){ const nid2 = nid('b'); P.blocks[nid2] = JSON.parse(JSON.stringify(P.blocks[id])); col.splice(Lc.k + 1, 0, nid2); sel = {k:'block', id:nid2}; }
  if (a === 'up'){ if (Lc.k > 0){ col.splice(Lc.k, 1); col.splice(Lc.k - 1, 0, id); } else if (Lc.ri > 0){ col.splice(Lc.k, 1); const prev = P.rows[Lc.ri - 1]; prev.c[Math.min(Lc.ci, prev.cols - 1)].push(id); dropIfEmpty(Lc.r); } }
  if (a === 'down'){ if (Lc.k < col.length - 1){ col.splice(Lc.k, 1); col.splice(Lc.k + 1, 0, id); } else if (Lc.ri < P.rows.length - 1){ col.splice(Lc.k, 1); const next = P.rows[Lc.ri + 1]; next.c[Math.min(Lc.ci, next.cols - 1)].unshift(id); dropIfEmpty(Lc.r); } }
  renderAll();
}
function rowAct(a, rid){
  const ri = P.rows.findIndex(r => r.id === rid); if (ri < 0) return;
  if (a === 'sel'){ sel = {k:'row', id:rid}; return renderAll(); }
  snapshot();
  if (a === 'up' && ri > 0){ const [r] = P.rows.splice(ri, 1); P.rows.splice(ri - 1, 0, r); }
  if (a === 'down' && ri < P.rows.length - 1){ const [r] = P.rows.splice(ri, 1); P.rows.splice(ri + 1, 0, r); }
  if (a === 'del'){ P.rows[ri].c.flat().forEach(id => delete P.blocks[id]); P.rows.splice(ri, 1); sel = null; }
  renderAll();
}

/* ---------- drag and drop (the designer's drop line, tip and bin) ---------- */
let drag = null, target = null, line, tip;
function hideLine(){ line.style.display = 'none'; tip.style.display = 'none'; const bin = $('#hp-bin'); if (bin) bin.classList.remove('over'); target = null; }
function indexIn(col, y){ const kids = [...col.querySelectorAll(':scope > .hp-b')];
  for (let i = 0; i < kids.length; i++){ const r = kids[i].getBoundingClientRect(); if (y < r.top + r.height / 2) return {i, ref:kids[i], before:true}; }
  return {i:kids.length, ref:kids.length ? kids[kids.length - 1] : null, before:false}; }
function showLine(el, before, label, box){ const cr = box.getBoundingClientRect(); let y; if (el){ const r = el.getBoundingClientRect(); y = before ? r.top - 7 : r.bottom + 5; } else y = cr.top + 8;
  Object.assign(line.style, {display:'block', left:cr.left + 'px', width:cr.width + 'px', top:y + 'px'}); Object.assign(tip.style, {display:'block', left:cr.left + 'px', top:(y - 20) + 'px'}); tip.textContent = label; }
function endDrag(){ drag = null; hideLine(); const a = $('#hp-b'); if (a) a.classList.remove('dragging', 'drag-rm'); root.querySelectorAll('.dragsrc').forEach(e => e.classList.remove('dragsrc')); }

function bindBuilder(){
  line = document.getElementById('dropline') || Object.assign(document.createElement('div'), {id:'dropline'}); if (!line.parentNode) document.body.appendChild(line);
  tip = document.getElementById('droptip') || Object.assign(document.createElement('div'), {id:'droptip'}); if (!tip.parentNode) document.body.appendChild(tip);
  const app = $('#hp-b');
  app.addEventListener('dragstart', e => {
    const el = e.target.nodeType === 1 ? e.target : e.target.parentElement; const d = el && el.closest('[data-drag]'); if (!d || mode !== 'design' && d.dataset.drag === 'block') return;
    drag = {k:d.dataset.drag, id:d.dataset.id, type:d.dataset.type};
    e.dataTransfer.effectAllowed = 'move'; try { e.dataTransfer.setData('text/plain', drag.k); } catch (_){ /* some browsers */ }
    app.classList.add('dragging'); app.classList.toggle('drag-rm', drag.k === 'block'); if (drag.k === 'block') d.classList.add('dragsrc');
  });
  app.addEventListener('dragend', endDrag);
  app.addEventListener('dragover', e => {
    if (!drag) return; hideLine(); const t = e.target.nodeType === 1 ? e.target : e.target.parentElement;
    if (drag.k === 'block' && t.closest('[data-drop="palette"]')){ e.preventDefault(); if (t.closest('#hp-bin')) $('#hp-bin').classList.add('over'); target = {kind:'remove'}; return; }
    const ar = t.closest('[data-drop="addrow"]'); if (ar){ e.preventDefault(); target = {kind:'addrow', n:+ar.dataset.n}; showLine(null, true, c('newRow'), ar.parentElement); return; }
    const gap = t.closest('[data-drop="gap"]');
    if (gap){ e.preventDefault(); const r = gap.getBoundingClientRect(); Object.assign(line.style, {display:'block', left:r.left + 'px', width:r.width + 'px', top:(r.top + r.height / 2 - 1) + 'px'}); Object.assign(tip.style, {display:'block', left:r.left + 'px', top:(r.top - 14) + 'px'}); tip.textContent = c('newRow'); target = {kind:'gap', ri:+gap.dataset.ri}; return; }
    const col = t.closest('[data-drop="col"]');
    if (col){ e.preventDefault(); const ix = indexIn(col, e.clientY); showLine(ix.ref, ix.before, c('here'), col); target = {kind:'col', ri:+col.dataset.ri, ci:+col.dataset.ci, k:ix.i}; }
  });
  app.addEventListener('drop', e => {
    if (!drag || !target) return; e.preventDefault();
    const d = drag, tg = target; endDrag();
    snapshot();
    let id = d.k === 'new' ? newBlock(P, d.type) : d.id;
    if (tg.kind === 'remove'){ removeRef(id); delete P.blocks[id]; sel = null; return renderAll(); }
    let src = null;
    if (d.k === 'block'){
      const Lc = locate(id);
      if (tg.kind === 'col' && Lc && Lc.ri === tg.ri && Lc.ci === tg.ci && Lc.k < tg.k) tg.k--;
      src = removeRef(id, true);
    }
    if (tg.kind === 'gap') P.rows.splice(Math.min(tg.ri, P.rows.length), 0, newRow(1, [[id]]));
    if (tg.kind === 'addrow'){ const r = newRow(tg.n); r.c[0].push(id); P.rows.push(r); }
    if (tg.kind === 'col'){ const r = P.rows[tg.ri]; if (r) r.c[Math.min(tg.ci, r.cols - 1)].splice(tg.k, 0, id); else P.rows.push(newRow(1, [[id]])); }
    dropIfEmpty(src);
    sel = {k:'block', id}; renderAll();
  });

  /* clicks */
  app.addEventListener('click', e => {
    const t = e.target;
    if (t.closest('[data-refresh], #hp-refresh')){ e.preventDefault(); return refreshData(); }
    if ($('#hp-canvas').contains(t)){
      if (liveClick(e, mode === 'design')) return;
      if (mode === 'design'){ const a = t.closest('a'); if (a) e.preventDefault(); }
      const ra = t.closest('[data-rowact]'); if (ra){ e.preventDefault(); return rowAct(ra.dataset.rowact, ra.dataset.r); }
      const ad = t.closest('[data-addrow]'); if (ad){ snapshot(); const r = newRow(+ad.dataset.addrow); P.rows.push(r); sel = {k:'row', id:r.id}; return renderAll(); }
      if (mode !== 'design') return;
      const bk = t.closest('[data-drag="block"]'); if (bk){ sel = {k:'block', id:bk.dataset.id}; return renderAll(); }
      const rw = t.closest('[data-row]'); if (rw){ sel = {k:'row', id:rw.dataset.row}; return renderAll(); }
      sel = null; return renderAll();
    }
    const pi = t.closest('.pitem[data-type]'); if (pi) return addFromPalette(pi.dataset.type);
    const ba = t.closest('[data-bact]'); if (ba) return blockAct(ba.dataset.bact);
    const ra = t.closest('[data-rowact]'); if (ra) return rowAct(ra.dataset.rowact, ra.dataset.r);
    const co = t.closest('[data-cols]'); if (co){ snapshot(); setCols(rowById(sel.id), +co.dataset.cols); return renderAll(); }
    const rto = t.closest('[data-ratio]'); if (rto){ snapshot(); rowById(sel.id).ratio = rto.dataset.ratio; return renderAll(); }
    const sg = t.closest('[data-seg]'); if (sg){ const o = targetOf(sg); if (!o) return; snapshot(); setP(o, sg.dataset.seg, sg.dataset.v); return renderAll(); }
    const li = t.closest('[data-li]'); if (li){ const o = targetOf(li); if (!o) return; snapshot(); listAct(o, li.dataset.p, li.dataset.li, +li.dataset.i); return renderAll(); }
    const up = t.closest('[data-upload]'); if (up) return upload(up);
    const clr = t.closest('[data-clear]'); if (clr){ const o = targetOf(clr); if (!o) return; snapshot(); setP(o, clr.dataset.clear, ''); return renderAll(); }
    const rr = t.closest('[data-rmrole]'); if (rr){ const o = targetOf(rr); if (!o) return; snapshot(); const arr = getP(o, rr.dataset.rmrole) || []; arr.splice(+rr.dataset.i, 1); setP(o, rr.dataset.rmrole, arr); return renderAll(); }
    if (t.closest('#hp-insp-close')){ sel = null; return renderAll(); }
    if (t.closest('#hp-pset')){ sel = sel && sel.k === 'page' ? null : {k:'page'}; return renderAll(); }
    if (t.closest('#hp-m-design')){ mode = 'design'; return renderAll(); }
    if (t.closest('#hp-m-preview')){ mode = 'preview'; sel = null; return renderAll(); }
    const w = t.closest('[data-w]'); if (w){ width = w.dataset.w; return renderAll(); }
    if (t.closest('#hp-undo')) return undo();
    if (t.closest('#hp-save')) return save();
    if (t.closest('#hp-quit')){ if (dirty && !confirm(c('quitDirty'))) return; dirty = false; built = false; history = []; sel = null; return mountView(); }
    if (t.closest('#hp-new')) return openNew();
    if (t.closest('#hp-reset')){ if (confirm(c('backToRefQ'))) submit('resetPersonal', {target:meta.code}); return; }
    const va = t.closest('[data-vact]'); if (va) return variantAct(va.dataset.vact, +va.dataset.i);
    const vr = t.closest('[data-vrm]'); if (vr){ snapshot(); ALLV[vi].roles.splice(+vr.dataset.vrm, 1); return renderAll(); }
    if (t.closest('#hp-del')){ if (confirm(c('delConfirm', meta.label || meta.code))) submit('delete', {target:meta.code}); return; }
    if (t.closest('#hp-n-cancel')) return $('#hp-dlg').close();
    if (t.closest('#hp-n-ok')) return createPage();
  });

  /* typing in the inspector: the canvas follows, the inspector keeps the focus */
  app.addEventListener('focusin', e => { if (e.target.closest('#hp-insp')) pendingSnap = true; });
  app.addEventListener('input', e => {
    const t = e.target; if (busy) return;
    if (t.id === 'hp-psearch'){ palQ = t.value; return renderPalette(); }
    if (t.dataset.vname){ if (pendingSnap){ snapshot(); pendingSnap = false; } const v = ALLV[vi]; v.name = Object.assign({}, v.name || {}, {[lang]:t.value}); dirty = true; return renderStatus(); }
    if (t.dataset.meta){ if (pendingSnap){ snapshot(); pendingSnap = false; } meta[t.dataset.meta] = t.type === 'checkbox' ? t.checked : t.value; dirty = true; return renderStatus(); }
    if (!t.dataset.f) return; const o = targetOf(t); if (!o) return;
    if (t.dataset.t === 'chk' || t.dataset.t === 'src') return; /* on change */
    if (pendingSnap){ snapshot(); pendingSnap = false; }
    let v = t.value;
    if (t.dataset.t === 'num') v = t.value === '' ? '' : +t.value;
    if (t.dataset.t === 'list') v = t.value.split(/[,;\s]+/).map(x => x.trim()).filter(Boolean);
    if (t.dataset.t === 'loc'){ const cur = getP(o, t.dataset.f); const obj = cur && typeof cur === 'object' ? Object.assign({}, cur) : (cur ? {[DEF]:String(cur)} : {}); obj[lang] = v; v = obj; }
    setP(o, t.dataset.f, v); dirty = true;
    if (t.type === 'color'){ const twin = t.parentElement.querySelector('input[type=text]'); if (twin) twin.value = v; }
    if (t.closest('.hp-imgrow')){ const fld = t.closest('.fld'); let th = fld.querySelector('.hp-thumb'); const u = safeUrl(v, true);   /* the thumbnail follows, the focus stays */
      if (th && !u) th.remove(); else if (u && !fld.dataset.small){ if (!th){ th = document.createElement('img'); th.className = 'hp-thumb'; th.alt = ''; fld.insertBefore(th, t.closest('.hp-imgrow')); } th.src = u; } }
    soon();
  });
  app.addEventListener('change', e => {
    const t = e.target; if (busy) return;
    if (t.id === 'hp-lang'){ lang = t.value; return renderAll(); }
    if (t.id === 'hp-as'){ asRole = t.value; if (KIND === 'edit' && ALLV.length > 1) useVariant(asRole ? variantFor([asRole]) : 0); return renderAll(); }
    if (t.id === 'hp-var'){ if (t.value === 'new') return newVariant(); useVariant(+t.value); return renderAll(); }
    if (t.dataset.lay){ snapshot(); LAY[t.dataset.lay] = t.checked; return renderAll(); }
    if (t.dataset.vaddrole){ const v = t.value.trim(); if (!v) return; snapshot(); const r = ALLV[vi].roles; if (!r.some(x => sameRole(x, v))) r.push(v); t.value = ''; return renderAll(); }
    if (t.id === 'hp-pg'){ if (t.value === meta.code) return; if (dirty && !confirm(c('openDirty'))){ t.value = meta.code; return; } return submit('open', {target:t.value}); }
    if (t.dataset.meta && t.type === 'checkbox'){ snapshot(); meta[t.dataset.meta] = t.checked; return renderStatus(); }
    if (t.dataset.pick){ const o = targetOf(t); if (!o) return; snapshot(); const arr = (getP(o, t.dataset.pick) || []).filter(x => x !== t.value); if (t.checked) arr.push(t.value); setP(o, t.dataset.pick, arr); return renderAll(); }
    if (t.dataset.t === 'src'){ const o = targetOf(t); if (!o) return; snapshot(); const k = t.dataset.f.split('.').pop(); const pre = t.dataset.f.slice(0, -k.length);
      setP(o, t.dataset.f, t.value);
      if (k === 'ds') setP(o, pre + 'dataset', '');           /* a new dataspace: choose the dataset and the table again */
      if (k === 'ds' || k === 'dataset') setP(o, pre + 'table', '');
      if (o.type === 'records' || o.type === 'quality'){ o.view = ''; o.cols = []; o.cfields = []; o.sort = ''; o.group = ''; }
      if (['recent', 'due', 'chart', 'map'].includes(o.type)){ o.cols = []; o.field = ''; o.lat = ''; o.lng = ''; o.sub = ''; }
      if (o.type === 'search') o.explorer = '';
      return renderAll(); }
    if (t.dataset.addrole){ const v = t.value.trim(); if (!v) return; const o = targetOf(t); if (!o) return; snapshot(); const arr = (getP(o, t.dataset.addrole) || []).slice(); if (!arr.some(r => sameRole(r, v))) arr.push(v); t.value = ''; setP(o, t.dataset.addrole, arr); return renderAll(); }
    if (!t.dataset.f) return; const o = targetOf(t); if (!o) return;
    if (t.dataset.t === 'chk'){ snapshot(); setP(o, t.dataset.f, t.checked); return renderAll(); }
    if (t.tagName === 'SELECT' || t.type === 'color'){ renderAll(); }
    pendingSnap = true;
  });
  app.addEventListener('keydown', e => {
    if (e.key === 'Enter' && e.target.dataset && e.target.dataset.vaddrole){ e.preventDefault(); e.target.dispatchEvent(new Event('change', {bubbles:true})); return; }
    if (e.key === 'Enter' && e.target.dataset && e.target.dataset.addrole){ e.preventDefault(); e.target.dispatchEvent(new Event('change', {bubbles:true})); return; }
    if (e.key === 'Enter' && e.target.tagName === 'INPUT') e.preventDefault();  /* never submits EBX's form */
    const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(e.target.tagName);
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's'){ e.preventDefault(); return save(); }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z' && !typing){ e.preventDefault(); return undo(); }
    if ((e.key === 'Delete' || e.key === 'Backspace') && !typing && sel && sel.k === 'block'){ e.preventDefault(); blockAct('del'); }
    if (e.key === 'Escape' && !typing && sel){ sel = null; renderAll(); }
  });
  window.addEventListener('beforeunload', e => { if (dirty && document.body.classList.contains('hp-building')){ e.preventDefault(); e.returnValue = ''; } });
}
function variantAct(a, i){
  if (a === 'new') return newVariant();
  if (a === 'open'){ useVariant(i); sel = {k:'page'}; return renderAll(); }
  if (i < 1 || i >= ALLV.length) return;
  if (a === 'del'){ if (!confirm(c('delVariantQ', vName(ALLV[i])))) return; snapshot(); ALLV.splice(i, 1); useVariant(0); sel = {k:'page'}; return renderAll(); }
  snapshot();
  if (a === 'up' && i > 1){ const [v] = ALLV.splice(i, 1); ALLV.splice(i - 1, 0, v); if (vi === i) vi--; else if (vi === i - 1) vi++; }
  if (a === 'down' && i < ALLV.length - 1){ const [v] = ALLV.splice(i, 1); ALLV.splice(i + 1, 0, v); if (vi === i) vi++; else if (vi === i + 1) vi--; }
  P = ALLV[vi].P; renderAll();
}
function listAct(o, p, a, i){
  const arr = (getP(o, p) || []).slice(); const s = o === LAY ? (p === 'ann' ? ANN_LIST : null) : findSpec(p);
  if (a === 'add') arr.push(s && s.nw ? s.nw() : {});
  if (a === 'del') arr.splice(i, 1);
  if (a === 'dup') arr.splice(i + 1, 0, JSON.parse(JSON.stringify(arr[i])));
  if (a === 'up' && i > 0) arr.splice(i - 1, 0, arr.splice(i, 1)[0]);
  if (a === 'down' && i < arr.length - 1) arr.splice(i + 1, 0, arr.splice(i, 1)[0]);
  setP(o, p, arr);
}
function findSpec(p){ const b = sel && P.blocks[sel.id]; if (!b) return null; const parts = p.split('.').filter(x => !/^\d+$/.test(x)); let list = specOf(sel.id), s = null;
  for (const k of parts){ s = list.find(x => x.p === k); if (!s) return null; list = s.spec || []; } return s; }

/* an image file, kept in the page as a data URL, reduced to 1 280 px */
function upload(btn){
  const o = targetOf(btn); if (!o) return; const path = btn.dataset.upload;
  const inp = document.createElement('input'); inp.type = 'file'; inp.accept = 'image/*';
  inp.onchange = () => { const f = inp.files && inp.files[0]; if (!f) return;
    const rd = new FileReader();
    rd.onload = () => { const url = String(rd.result);
      if (/svg/.test(f.type) || f.size < 120 * 1024){ snapshot(); setP(o, path, url); return renderAll(); }
      const im = new Image(); im.onload = () => { const k = Math.min(1, 1280 / Math.max(im.width, im.height)); const cv = document.createElement('canvas'); cv.width = Math.round(im.width * k); cv.height = Math.round(im.height * k);
        const g = cv.getContext('2d'); g.drawImage(im, 0, 0, cv.width, cv.height); const png = /png|gif|webp/.test(f.type);
        let out = cv.toDataURL(png ? 'image/png' : 'image/jpeg', .85); if (png && out.length > 400 * 1024) out = cv.toDataURL('image/jpeg', .85);
        snapshot(); setP(o, path, out); renderAll(); };
      im.src = url; };
    rd.readAsDataURL(f); };
  inp.click();
}

/* ---------- posting through EBX's form ---------- */
/* the view has no builder: post the action with the page's code only */
function submitView(action){ meta = meta || {code:B.page && B.page.code}; submit(action, {target:B.page && B.page.code}); }
function submit(action, f){
  const set = (id, v) => { const el = document.getElementById(id); if (el) el.value = v == null ? '' : v; };
  set('hpAction', action); set('hpTarget', f.target); set('hpLabel', f.label); set('hpEditors', f.editors); set('hpDefault', f.isDefault); set('hpBody', f.body);
  const holder = document.getElementById('hpSubmit');
  const btn = holder && (/^(BUTTON|INPUT|A)$/.test(holder.tagName) ? holder : holder.querySelector('button,input[type=submit],a'));
  if (btn){ dirty = false; btn.click(); } else alert('hpSubmit?');
}
function save(){
  if (!B.installed) return;
  const body = JSON.stringify(toBody());
  if (body.length > 1800000){ alert(c('tooBig', Math.round(body.length / 1024))); return; }
  if (KIND === 'personal') return submit('savePersonal', {target:meta.code, body});
  submit('save', {target:meta.code, label:meta.label, editors:B.canManage ? meta.editors : '', isDefault:B.canManage ? (meta.isDefault ? 'true' : 'false') : '', body});
}
/* "Refresh the data": the server reads the EBX data for the page as it stands here, not saved */
function refreshData(){
  if (!B.installed) return;
  const body = JSON.stringify(toBody());
  if (body.length > 1800000){ alert(c('tooBig', Math.round(body.length / 1024))); return; }
  const wasDirty = dirty; submit(KIND === 'personal' ? 'previewPersonal' : 'preview', {target:meta.code, label:meta.label, body}); dirty = wasDirty;
}
function openNew(){
  const d = $('#hp-dlg'); $('#hp-n-code').value = ''; $('#hp-n-label').value = ''; $('#hp-n-err').hidden = true; $('#hp-n-from').value = 'tpl';
  if (d.showModal) d.showModal(); else d.setAttribute('open', '');
  $('#hp-n-label').focus();
  $('#hp-n-label').oninput = () => { const cd = $('#hp-n-code'); if (!cd.dataset.touched) cd.value = $('#hp-n-label').value.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/[^a-z0-9_.-]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 80); };
  $('#hp-n-code').oninput = () => { $('#hp-n-code').dataset.touched = '1'; };
}
function createPage(){
  const code = $('#hp-n-code').value.trim(), label = $('#hp-n-label').value.trim() || code, from = $('#hp-n-from').value, err = $('#hp-n-err');
  if (!/^[A-Za-z0-9_.-]{1,80}$/.test(code)){ err.textContent = c('badCode'); err.hidden = false; return; }
  if ((B.pages || []).some(p => p.code === code)){ err.textContent = c('codeUsed'); err.hidden = false; return; }
  const body = from === 'copy' ? toBody() : from === 'blank' ? normalize({settings:{maxW:'full'}, rows:[newRow(1)]}) : template();
  $('#hp-dlg').close();
  submit('create', {target:code, label, editors:'', isDefault:'', body:JSON.stringify(body)});
}

/* ======================= start ======================= */
if (B.installed && B.mode === 'personal' && B.personal) mountBuilder('personal');
else if (B.canEdit && B.installed && (B.mode === 'edit' || B.editing || !(B.page && B.page.code))) mountBuilder('edit');
else mountView();
})();
