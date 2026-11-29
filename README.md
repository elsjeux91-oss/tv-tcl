# TV TCL sans pub — Zen Home

Un accueil minimaliste et sans publicité pour les téléviseurs **TCL sous Google TV**, accompagné de
scripts ADB pour nettoyer la TV (pubs, suivi, micros) et tout remettre d'origine si besoin.

Testé sur une **TCL 65C61K** (Google TV, Android 14, 32 bits armeabi-v7a, 2,4 Go de RAM).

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

## Installation

Prérequis : Windows avec PowerShell, et le **débogage ADB réseau activé** sur la TV
(Paramètres > Système > À propos > cliquer 7 fois sur « Build Android TV OS », puis
Options pour les développeurs > Débogage USB/réseau).

```powershell
cd zen-home
powershell -File setup-tools.ps1                 # une seule fois : JDK, SDK Android, adb dans ..\.tools
$env:ZEN_KS_PASS = "<mot de passe de votre clé>"  # la clé de signature est créée au premier build
.\build.ps1 -Tools ..\.tools
. ..\scripts\tv.ps1                              # trouve la TV ; à défaut : $env:TV = "IP:5555"
adb -s $tvAddr install -r ZenHome.apk
adb -s $tvAddr shell appops set tv.zen.home AUTO_START allow
adb -s $tvAddr shell appops write-settings
```

Au premier branchement, la TV demande d'autoriser le PC : choisissez « Toujours autoriser ».
Activez ensuite **« Zen Home – touches télécommande »** dans Paramètres > Accessibilité de la TV.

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
