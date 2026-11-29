# TV TCL 65C61K sans pub — Zen Home

Un accueil minimaliste et sans publicité pour les téléviseurs **TCL sous Google TV**, accompagné de
scripts ADB pour nettoyer la TV (pubs, suivi, micros) et tout remettre d'origine si besoin.

![Accueil Zen Home sur la TV TCL 65C61K : grande horloge derrière la montagne, météo, et cinq tuiles (SmartTube, NeoX, Free TV, Spotify, Google)](docs/zen-home.jpg)

*Capture réelle de l'écran de la TV : l'horloge passe derrière la montagne, la météo et la date sont en
haut à droite, avec les boutons Google Home et centre de contrôle.*

> Parti de **[Clean Your TV](https://github.com/Gathin23/cleanyourtv)**, puis adapté à la TCL 65C61K.
> Merci à Gathin et aux contributeurs de Clean Your TV. Ce projet est listé dans leur page
> [SHOWCASE](https://github.com/Gathin23/cleanyourtv/blob/main/SHOWCASE.md) des projets de la communauté.

## Modèle de TV

| | |
|---|---|
| **Modèle testé** | **TCL 65C61K** (65 pouces, gamme C61K) |
| Système | Google TV, Android 14 |
| Processeur | ARM 32 bits (armeabi-v7a) |
| Mémoire | 2,4 Go de RAM |

Les autres TCL sous Google TV (gammes C6xK, C7xK, P7xK…) devraient fonctionner, mais seule la 65C61K
a été testée. Les noms de certaines applis TCL peuvent varier d'un modèle à l'autre.

> Projet personnel, non affilié à TCL ni à Google. Les modifications passent par ADB et sont
> **réversibles** (`scripts/restaurer-tv.ps1`), mais vous les faites à vos risques.

## Zen Home, l'accueil

Zen Home (`zen-home/`, paquet `tv.zen.home`) remplace l'accueil Google, chargé de recommandations
et de pubs, par un écran épuré :

- **5 tuiles** : YouTube (SmartTube si installé), NeoX, Free TV (OQEE), Spotify, et un navigateur intégré ;
- **grande horloge « derrière la montagne »** : l'heure passe sous un calque détouré du fond d'écran ;
- **date et météo** (Open-Meteo, sans clé d'API ni géolocalisation de l'appareil) ;
- **bouton Google Home** et **centre de contrôle** (⚙) : réseau, Bluetooth, entrées HDMI, image, son,
  Ambilight, Google Home et paramètres ;
- **écran de veille noir** (`BlackDream`) ;
- **Ambilight → WLED** : capture les couleurs des bords de l'écran et les envoie à un ruban LED
  [WLED](https://kno.wled.ge/) (UDP DNRGB, port 21324, découverte automatique par mDNS) ;
- **service d'accessibilité « touches télécommande »** : garde Zen Home comme accueil (touche Accueil)
  et redirige YouTube officiel vers SmartTube.

Le tout en Java pur, **compilé sans Gradle ni Android Studio** (aapt2 + javac + d8 + apksigner).

## Permissions et réseau

Zen Home ne collecte aucune donnée et n'envoie rien à un serveur à lui. Ce qu'il utilise :

| Permission / accès | Pourquoi |
|---|---|
| `INTERNET` | Météo [Open-Meteo](https://open-meteo.com/) (coordonnées fixes dans le code, pas de géolocalisation), et le navigateur intégré (Google, Google Home) |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Ambilight : capture de l'écran, **uniquement si vous l'activez** ; les couleurs partent en UDP vers votre contrôleur WLED sur le réseau local |
| `CHANGE_WIFI_MULTICAST_STATE` | Découverte mDNS du contrôleur WLED sur le réseau local |
| `ACCESS_NETWORK_STATE` | Afficher l'état du réseau dans le centre de contrôle |
| Service d'accessibilité (`RemoteKeyService`) | Garder Zen Home comme accueil (touche Accueil) et rediriger YouTube vers SmartTube ; à activer vous-même dans les paramètres |

## Nettoyage de la TV (scripts ADB)

- **Applis désactivées** (réversible) : pubs et suivi TCL (`messagebox`, `tclhome_passive`,
  `waterfall.overseas`, `interactive`, `partnercustomizer`, `channelplus`, `esticker`, `exhibit`, `eva`),
  installations automatiques (`gtvpai`), retours Google (`feedback`, `feedbackconsent`).
- **Micros bloqués** pour les applis listées dans `scripts/micapps-user.txt` (`scripts/micoff2.sh`).
- Témoin d'alimentation éteint, écran de veille noir.

| Script | Rôle |
|---|---|
| `scripts/tv.ps1` | Trouve la TV sur le réseau (mDNS), **aucune adresse IP en dur** |
| `scripts/restaurer-tv.ps1` | Remet la TV dans son état d'origine |
| `scripts/micoff2.sh` | Bloque l'accès au micro (`RECORD_AUDIO`) |
| `scripts/netaudit.ps1` | Liste les serveurs Internet contactés par la TV |
| `scripts/boottime.ps1` | Mesure le temps de démarrage |
| `scripts/castcheck.ps1` | Vérifie le Chromecast intégré (service, port 8009, annonce mDNS) |
| `scripts/fakewled.ps1` | Faux récepteur WLED pour tester l'Ambilight sans ruban LED |
| `scripts/ui.ps1` | Liste les textes à l'écran ou touche un élément par son texte |

## Procédure complète

Il faut un **PC Windows** (PowerShell) sur le **même réseau** que la TV. Comptez 30 minutes environ.
Toutes les commandes se lancent dans PowerShell, depuis le dossier du projet.

### Étape 1 — Activer le mode développeur sur la TV

1. Sur la TV : **Paramètres > Système > À propos**.
2. Descendez sur **« Build du système d'exploitation Android TV »** et cliquez dessus **7 fois**
   jusqu'au message « Vous êtes désormais développeur ».
3. Revenez dans **Paramètres > Système > Options pour les développeurs** et activez
   **« Débogage USB »**. Sur la 65C61K, ADB est alors accessible par le réseau (port 5555).

### Étape 2 — Installer les outils sur le PC

```powershell
cd zen-home
powershell -File setup-tools.ps1     # une seule fois : JDK, SDK Android et adb dans ..\.tools
$env:Path = "$(Resolve-Path ..\.tools)\pt\platform-tools;$env:Path"
cd ..
```

### Étape 3 — Connecter le PC à la TV

```powershell
. .\scripts\tv.ps1                   # trouve la TV par mDNS, aucune IP à saisir
adb -s $tvAddr shell getprop ro.product.model
```

Si la TV n'est pas trouvée, indiquez son adresse (Paramètres > Réseau et Internet) :
`$env:TV = "192.168.x.y:5555"`, puis relancez `. .\scripts\tv.ps1`.
À la première connexion, la TV affiche **« Autoriser le débogage USB ? »** : cochez
**« Toujours autoriser depuis cet ordinateur »** et validez.

### Étape 4 — Désactiver les pubs et le suivi

Les applis sont **désactivées, pas supprimées** : `scripts/restaurer-tv.ps1` les réactive.

```powershell
$pubs = 'com.tcl.messagebox', 'com.tcl.tv.tclhome_passive', 'com.tcl.waterfall.overseas',
        'com.tcl.interactive', 'com.tcl.partnercustomizer', 'com.tcl.channelplus', 'com.tcl.esticker',
        'com.tcl.exhibit', 'com.tcl.eva', 'android.autoinstalls.config.google.gtvpai',
        'com.google.android.feedback', 'com.android.tv.feedbackconsent',
        'com.google.android.tungsten.setupwraith'
foreach ($p in $pubs) { adb -s $tvAddr shell pm disable-user --user 0 $p }
```

Ne désactivez **pas** `com.google.android.apps.tv.launcherx` (l'accueil Google) : le panneau
Google Home en a besoin.

### Étape 5 — Installer SmartTube (YouTube sans pub, facultatif)

Téléchargez l'APK depuis la page officielle du projet
[SmartTube](https://github.com/yuliskov/SmartTube/releases), puis :

```powershell
adb -s $tvAddr install -r chemin\vers\SmartTube.apk
```

Zen Home redirige alors automatiquement YouTube officiel vers SmartTube.

### Étape 6 — Compiler et installer Zen Home

```powershell
cd zen-home
$env:ZEN_KS_PASS = "<mot de passe de votre choix>"   # clé de signature créée au premier build, jamais versionnée
.\build.ps1 -Tools ..\.tools
adb -s $tvAddr install -r ZenHome.apk
adb -s $tvAddr shell cmd package set-home-activity --user 0 tv.zen.home/.HomeActivity
adb -s $tvAddr shell appops set tv.zen.home AUTO_START allow
adb -s $tvAddr shell appops write-settings
cd ..
```

Gardez le mot de passe : sans la même clé, les mises à jour obligent à désinstaller Zen Home.

### Étape 7 — Activer le service « touches télécommande »

Sur la TV : **Paramètres > Système > Accessibilité > Zen Home – touches télécommande > Activer**.
C'est lui qui garde Zen Home comme accueil quand on appuie sur la touche Accueil. Android impose de
l'activer à la main (réglage de sécurité).

### Étape 8 — Bloquer les micros (facultatif)

Liste des applis concernées : `scripts/micapps-user.txt` (adaptez-la à vos applis).

```powershell
adb -s $tvAddr push scripts\micapps-user.txt /data/local/tmp/
adb -s $tvAddr push scripts\micoff2.sh /data/local/tmp/
adb -s $tvAddr shell sh /data/local/tmp/micoff2.sh
```

### Étape 9 — Écran de veille noir (facultatif)

```powershell
adb -s $tvAddr shell settings put secure screensaver_components tv.zen.home/.BlackDream
```

### Tout remettre d'origine

```powershell
powershell -File scripts\restaurer-tv.ps1
```

Le script réactive les applis désactivées, remet l'accueil et l'écran de veille Google, redonne
l'accès aux micros et désinstalle Zen Home et SmartTube.

### Mettre son propre fond d'écran

```powershell
.\zen-home\tools\make-wallpaper.ps1 -Src ma-photo.jpg -Out zen-home\res\drawable-nodpi
```

Le script recadre la photo en 1920×1080 et détoure automatiquement le relief (montagne, arbres)
pour créer le calque qui passe devant l'horloge.

### Changer la ville de la météo

Modifiez `latitude` et `longitude` dans `WEATHER_URL`
(`zen-home/src/tv/zen/home/HomeActivity.java`). Par défaut : Évry-Courcouronnes (Essonne).

## Pièges connus

1. **À chaque mise à jour de Zen Home**, TCL remet `AUTO_START` à `ignore`, ce qui bloque le service
   d'accessibilité. Refaites les deux commandes `appops` ci-dessus, puis réactivez le service
   dans Paramètres > Accessibilité.
2. Les app ops ne sont écrites sur disque qu'après ~30 min : lancez toujours `appops write-settings`.
3. Ne désactivez pas `launcherx` (l'accueil Google) : le panneau Google Home en dépend.
   C'est le service d'accessibilité qui garde Zen Home au premier plan.
4. Les touches YouTube et ⚙ de la télécommande sont globales et invisibles pour l'accessibilité.
5. La LED orange indique l'interrupteur matériel du micro sur OFF : elle est imposée par Android.
6. Si la clé de signature change (nouveau PC), désinstallez Zen Home de la TV avant de réinstaller.

## Arborescence

```
zen-home/              code de l'accueil (Java, sans Gradle)
  build.ps1            compilation et signature de l'APK
  setup-tools.ps1      téléchargement des outils (JDK, SDK, adb)
  tools/               préparation du fond d'écran
  src/tv/zen/home/     sources Java
scripts/               outils ADB et restauration
```
## Licence

MIT, voir [LICENSE](LICENSE).
