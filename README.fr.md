# TXT to PDF batch converter

[English](README.md) · **Français** · [Deutsch](README.de.md) · [Русский](README.ru.md) · [中文](README.zh.md) · [हिन्दी](README.hi.md)

**TXT → PDF** est une application Android qui convertit des fichiers texte brut (`.txt`) en PDF – un fichier, plusieurs fichiers ou un dossier entier d'un coup. Tout se passe sur l'appareil : l'application n'a pas d'autorisation d'accès à Internet et n'utilise aucune bibliothèque externe.

**Téléchargement :** l'APK se trouve sur la [page des versions](../../releases/latest). Android 8.0 ou plus récent requis.

<p>
<img src="docs/screenshots/fr/1-language-selection.png" width="200" alt="Choix de la langue au premier démarrage">
<img src="docs/screenshots/fr/2-progress.png" width="200" alt="Conversion en cours">
<img src="docs/screenshots/fr/3-result.png" width="200" alt="Résultat">
<img src="docs/screenshots/fr/4-settings.png" width="200" alt="Paramètres">
</p>

## Fonctionnalités

- **Conversion par lots :** choisissez un ou plusieurs fichiers `.txt`, ou un dossier entier – chaque fichier `.txt` qu'il contient est converti.
- **Dossier de destination au choix.** En mode dossier, les PDF peuvent aussi être enregistrés à côté des fichiers source.
- **Mise en page A4 soignée :** police à chasse fixe, retours à la ligne et sauts de page automatiques, UTF-8 (une marque d'ordre des octets est supprimée), les tabulations deviennent quatre espaces, les mots trop longs sont coupés.
- **Progression** en pourcentage avec temps écoulé et temps restant estimé – dans l'application et dans la notification.
- **Travail en arrière-plan :** la conversion continue quand vous quittez l'application (service de premier plan avec bouton d'annulation, dans la limite de 6 heures par jour fixée par Android pour ce type de service).
- **11 langues :** anglais, allemand, chinois mandarin, hindi, espagnol, français, arabe (de droite à gauche), bengali, portugais, russe et ourdou. Au premier démarrage, l'application s'ouvre en anglais et demande votre langue ; vous pouvez la changer plus tard dans les paramètres.
- Bouton **Réinitialiser** pour toutes les saisies et bouton **Quitter**.
- **Journal de débogage** sous forme de fichier `.txt` que vous pouvez afficher, partager, enregistrer ou supprimer dans l'application (détails ci-dessous).

## Utilisation

1. Choisissez **Fichiers individuels** ou **Dossier entier**.
2. Touchez **Choisir des fichiers texte** ou **Choisir un dossier**.
3. Touchez **Choisir le dossier de destination** (en mode dossier, cette étape est facultative ; les PDF sont alors enregistrés dans le dossier source).
4. Touchez **Convertir en PDF**. Chaque `exemple.txt` devient `exemple.pdf`. Un PDF existant portant le même nom est remplacé.

## Confidentialité

- Pas d'autorisation Internet, pas de statistiques, pas de publicité, pas de compte.
- Les fichiers sont ouverts via le sélecteur de fichiers d'Android (Storage Access Framework) ; l'application ne demande pas l'accès à tout votre stockage.
- Le journal de débogage reste dans la mémoire privée de l'application. Il ne quitte l'appareil que si vous le partagez ou l'enregistrez vous-même.

## Journal de débogage

Le journal aide à trouver les erreurs. Il est écrit automatiquement pendant les 24 heures qui suivent l'installation, puis seulement pendant la première minute après chaque démarrage de l'application. Dans **Paramètres → Journal de débogage**, vous pouvez

- régler le nombre de minutes après chaque démarrage, ou journaliser en permanence,
- activer la journalisation immédiatement (jusqu'à la fermeture de l'application),
- ouvrir les journaux et les partager, les enregistrer ou les supprimer.

## Autorisations

| Autorisation | Pourquoi |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Continuer la conversion quand l'application est en arrière-plan |
| `POST_NOTIFICATIONS` | Afficher la progression et le bouton d'annulation dans la notification (facultatif) |
| `WAKE_LOCK` | Garder le processeur actif pendant une conversion |

## Vérifier le téléchargement

Le fichier `SHA256SUMS.txt` sur la page des versions contient la somme de contrôle SHA-256 de l'APK. L'APK est signé avec ce certificat (empreinte SHA-256) :

```
7E:FE:CB:01:BB:B2:BC:27:68:59:31:BE:C6:EA:A0:91:E6:DF:EF:32:6C:14:F3:DF:1E:AE:B5:AA:81:4D:15:DA
```

## Compiler à partir du code source

1. Ouvrez le dossier dans Android Studio (**File → Open**). Gradle se synchronise automatiquement (wrapper 8.11.1, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17).
2. Choisissez la variante `githubDebug` et appuyez sur **Run ▶**, ou dans un terminal :
   ```
   ./gradlew assembleGithubDebug
   ```
3. Pour une version de publication signée, créez dans le dossier du projet un fichier `github-signing.properties` (ignoré par Git) avec `storeFile`, `storePassword`, `keyAlias` et `keyPassword`, puis lancez `./gradlew assembleGithubRelease`.

Détails techniques : Kotlin, Jetpack Compose, `android.graphics.pdf.PdfDocument` ; `minSdk 26`, `targetSdk 35`.

## Licence

Licence Apache 2.0 – voir [LICENSE](LICENSE).

---

*Les traductions de cette page ont été réalisées avec l'aide de l'IA.*
