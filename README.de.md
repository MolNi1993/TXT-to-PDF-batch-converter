# TXT to PDF batch converter

[English](README.md) · [Français](README.fr.md) · **Deutsch** · [Русский](README.ru.md) · [中文](README.zh.md) · [हिन्दी](README.hi.md)

**TXT → PDF** ist eine Android-App, die reine Textdateien (`.txt`) in PDF umwandelt – eine Datei, mehrere Dateien oder einen ganzen Ordner auf einmal. Alles geschieht auf dem Gerät: Die App hat keine Internet-Berechtigung und nutzt keine externen Bibliotheken.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 8.0 oder neuer.

<p>
<img src="docs/screenshots/de/1-language-selection.png" width="200" alt="Sprachwahl beim ersten Start">
<img src="docs/screenshots/de/2-progress.png" width="200" alt="Umwandlung läuft">
<img src="docs/screenshots/de/3-result.png" width="200" alt="Ergebnis">
<img src="docs/screenshots/de/4-settings.png" width="200" alt="Einstellungen">
</p>

## Funktionen

- **Stapelumwandlung:** eine oder mehrere `.txt`-Dateien auswählen oder einen ganzen Ordner – jede `.txt`-Datei darin wird umgewandelt.
- **Ausgabeordner frei wählbar.** Im Ordner-Modus können die PDFs auch neben den Quelldateien gespeichert werden.
- **Sauberes A4-Layout:** Monospace-Schrift, automatischer Zeilen- und Seitenumbruch, UTF-8 (eine Byte-Order-Markierung wird entfernt), Tabulatoren werden zu vier Leerzeichen, überlange Wörter werden getrennt.
- **Fortschritt** in Prozent mit vergangener Zeit und geschätzter Restzeit – in der App und in der Benachrichtigung.
- **Hintergrundarbeit:** Die Umwandlung läuft weiter, wenn du die App verlässt (Vordergrunddienst mit Abbrechen-Knopf, innerhalb der Grenze von 6 Stunden pro Tag, die Android für diese Art von Dienst setzt).
- **11 Sprachen:** Englisch, Deutsch, Mandarin-Chinesisch, Hindi, Spanisch, Französisch, Arabisch (von rechts nach links), Bengali, Portugiesisch, Russisch und Urdu. Beim ersten Start öffnet sich die App auf Englisch und fragt nach deiner Sprache; ändern lässt sie sich später in den Einstellungen.
- Knopf **Zurücksetzen** für alle Eingaben und Knopf **Beenden**.
- **Debug-Protokoll** als `.txt`-Datei, die du in der App anzeigen, teilen, speichern oder löschen kannst (Einzelheiten unten).

## Bedienung

1. **Einzelne Dateien** oder **Ganzer Ordner** wählen.
2. **Textdateien auswählen** bzw. **Ordner auswählen** antippen.
3. **Ausgabeordner wählen** antippen (im Ordner-Modus kannst du das überspringen; die PDFs landen dann im Quellordner).
4. **In PDF umwandeln** antippen. Aus jeder `beispiel.txt` wird `beispiel.pdf`. Ein vorhandenes PDF mit gleichem Namen wird ersetzt.

## Datenschutz

- Keine Internet-Berechtigung, keine Statistik, keine Werbung, kein Konto.
- Dateien werden über die Dateiauswahl von Android geöffnet (Storage Access Framework); die App verlangt keinen Zugriff auf den gesamten Speicher.
- Das Debug-Protokoll bleibt im privaten Speicher der App. Es verlässt das Gerät nur, wenn du es selbst teilst oder speicherst.

## Debug-Protokoll

Das Protokoll hilft, Fehler zu finden. Es wird in den ersten 24 Stunden nach der Installation automatisch geschrieben, danach nur noch in der ersten Minute nach jedem App-Start. Unter **Einstellungen → Debug-Protokoll** kannst du

- die Minuten nach jedem Start einstellen oder dauerhaft protokollieren,
- die Protokollierung sofort einschalten (bis die App beendet wird),
- die Protokolle öffnen und teilen, speichern oder löschen.

## Berechtigungen

| Berechtigung | Wofür |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Weiter umwandeln, während die App im Hintergrund ist |
| `POST_NOTIFICATIONS` | Fortschritt und Abbrechen-Knopf in der Benachrichtigung zeigen (optional) |
| `WAKE_LOCK` | Prozessor während einer Umwandlung wach halten |

## Download prüfen

Die Datei `SHA256SUMS.txt` auf der Releases-Seite enthält die SHA-256-Prüfsumme der APK. Die APK ist mit diesem Zertifikat signiert (SHA-256-Fingerabdruck):

```
7E:FE:CB:01:BB:B2:BC:27:68:59:31:BE:C6:EA:A0:91:E6:DF:EF:32:6C:14:F3:DF:1E:AE:B5:AA:81:4D:15:DA
```

## Aus dem Quellcode bauen

1. Den Ordner in Android Studio öffnen (**File → Open**). Gradle synchronisiert automatisch (Wrapper 8.11.1, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17).
2. Die Build-Variante `githubDebug` wählen und **Run ▶** drücken, oder im Terminal:
   ```
   ./gradlew assembleGithubDebug
   ```
3. Für einen signierten Release-Build im Projektordner eine Datei `github-signing.properties` anlegen (wird von Git ignoriert) mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword`, dann `./gradlew assembleGithubRelease` ausführen.

Technik: Kotlin, Jetpack Compose, `android.graphics.pdf.PdfDocument`; `minSdk 26`, `targetSdk 35`.

## Lizenz

Apache-Lizenz 2.0 – siehe [LICENSE](LICENSE).

---

*Die Übersetzungen dieser Seite wurden mit Hilfe von KI erstellt.*
