# Terminaler

Ein einfacher SSH-Client für **Windows 11**, mit dem du dich mit deinem Linux-Server im Heimnetz verbindest (z. B. Linux Mint).
Ohne Vorkenntnisse nutzbar: Server einmal eintragen und danach mit einem Klick verbinden.

Fürs Handy gibt es **[Terminaler Mobile](#terminaler-mobile-android)**, die Android-Version mit Verlauf, Favoriten und denselben Designs.

![Terminal mit Verlauf](docs/terminal.png)

## Funktionen

- **Server mit einem Klick verbinden:** Adresse, Benutzername und Passwort werden einmal gespeichert. Das Passwort wird mit deinem Windows-Konto verschlüsselt.
- **Server im Netzwerk suchen:** Wenn du die IP-Adresse nicht kennst, klicke im Dialog auf „Im Netzwerk suchen“.
- **Vollwertiges Terminal:** Auch Programme wie `nano`, `htop` oder `top` funktionieren.
- **Grafischer Desktop:** Der Knopf „Desktop“ zeigt eine eigene Cinnamon-Sitzung des Servers im Fenster: Ordner öffnen, Programme starten, Dokumente bearbeiten. Kopieren und Einfügen klappt zwischen Windows und Linux. Der Desktop läuft weiter, wenn du trennst; er endet, wenn du dich darin abmeldest. Alles läuft durch die SSH-Verbindung, es wird kein Port geöffnet. Für mehr Tempo ist der Hintergrund dort schwarz; dein Bild am echten Monitor bleibt. Einmalig nötig auf dem Server: `sudo apt install tigervnc-standalone-server` (Terminaler bietet das von selbst an).
- **Alles direkt im Terminal:** Du tippst wie gewohnt direkt ins Terminal. Wie in einem Texteditor setzt ein Mausklick den Cursor an die Stelle im Befehl, und markierter Text lässt sich löschen, überschreiben oder ausschneiden.
- **Befehlsverlauf:**
  - Die Seitenleiste zeigt alle bisherigen Befehle. Ein Klick schreibt den Befehl ins Terminal (zum Anpassen, dann Enter), ein Doppelklick (oder ▶) führt ihn sofort aus.
  - Mit ★ heftest du häufige Befehle als Favoriten an.
  - Die Breite der Seitenleiste verstellst du durch Ziehen der Trennlinie. Ein Doppelklick auf die Linie stellt die Standardbreite wieder her.
  - Passwörter landen nie im Verlauf.
- **Farbvarianten:** 4 App-Designs (Nachtblau, Polarlicht, Schwarz/AMOLED, Tag) mit Farbverläufen und bunten Server-Karten, dazu passende Terminal-Farben oder AMOLED, Klassisch, Neon und Retro-Grün. Auswahl mit Vorschau in den Einstellungen.
- **Automatische Updates:** Beim Start prüft Terminaler, ob es auf GitHub eine neue Version gibt, und installiert sie auf Knopfdruck.
- **Verständliche Fehlermeldungen,** z. B. „Auf dem Server läuft kein SSH-Dienst“ mit dem passenden Befehl zum Beheben.
- **Sicherheit:** Beim ersten Verbinden merkt sich Terminaler den Fingerabdruck des Servers und warnt, falls er sich ändert.

## Einrichtung

### 1. SSH auf dem Linux-Mint-Server einschalten

Öffne auf dem Server ein Terminal und gib ein:

```bash
sudo apt install openssh-server
```

Die IP-Adresse des Servers zeigt dir:

```bash
hostname -I
```

### 2. Terminaler installieren

1. Öffne die [Releases-Seite](https://github.com/irondrax/Terminaler/releases/latest).
2. Lade `Terminaler-Setup-x.y.z.exe` herunter und starte die Datei.
3. Windows zeigt eventuell „Der Computer wurde durch Windows geschützt“, weil der Installer nicht signiert ist.
   Klicke dann auf **Weitere Informationen** und danach auf **Trotzdem ausführen**.

Terminaler legt eine Verknüpfung auf dem Desktop und im Startmenü an.

### 3. Server hinzufügen

„Ersten Server hinzufügen“ anklicken, Adresse, Benutzername und Passwort eintragen und auf **Speichern & verbinden** klicken.

## Bedienung

| Aktion | So geht's |
| --- | --- |
| Text kopieren | Text markieren, dann `Strg+C` oder Rechtsklick → Kopieren |
| Einfügen | `Strg+V` oder Rechtsklick → Einfügen |
| Laufenden Befehl abbrechen | `Strg+C` (wenn nichts markiert ist) oder Rechtsklick → Befehl abbrechen |
| Schrift größer/kleiner | `Strg` + Mausrad, `Strg +` / `Strg -` oder in den Einstellungen |
| Früheren Befehl wiederholen | Im Terminal `↑`/`↓` · Seitenleiste: Klick (einfügen) oder Doppelklick (ausführen) |
| Farben ändern | Zahnrad oben rechts → App-Design / Terminal-Farben |
| Cursor im Befehl versetzen | Mit der Maus an die gewünschte Stelle im getippten Befehl klicken |
| Text im Befehl löschen/ersetzen | Mit der Maus markieren (Doppelklick = ein Wort), dann `Entf`/`Rücktaste` oder einfach lostippen |
| Ausschneiden | Markieren, dann `Strg+X` (Einfügen mit `Strg+V`) |

Deine Daten (Server, Verlauf, Einstellungen) liegen unter `%APPDATA%\Terminaler\terminaler-data.json`.

## Terminaler Mobile (Android)

<p>
  <img src="docs/android/home.png" width="24%" alt="Serverliste">
  <img src="docs/android/terminal.png" width="24%" alt="Terminal mit Befehlszeile">
  <img src="docs/android/verlauf.png" width="24%" alt="Verlauf">
  <img src="docs/android/einstellungen.png" width="24%" alt="Einstellungen">
</p>
<p>
  <img src="docs/android/desktop.png" width="98%" alt="Grafischer Desktop des Servers im Querformat">
</p>
<p>
  <img src="docs/android/widgets.png" width="98%" alt="Widgets Schnellstart und Meine Befehle in verschiedenen Größen">
</p>

Die Android-Version funktioniert wie am PC und ist für die Bedienung mit dem Finger gemacht.

- **Server mit einem Tipp verbinden:** Adresse, Benutzername und Passwort einmal eintragen. Das Passwort wird verschlüsselt im Android-Schlüsselspeicher abgelegt.
- **Im WLAN suchen:** „Adresse unbekannt? Im WLAN suchen“ findet Server im selben Netz.
- **Befehlszeile statt Fummelei:** Befehle tippst du unten in ein normales Eingabefeld und schickst sie mit ➤ ab. Darüber stehen passende **Vorschläge aus dem Verlauf**, ein Tipp übernimmt sie.
- **Tastenleiste:** `Esc`, `Tab`, `Strg`, Pfeiltasten, `/ - | ~` und ein roter **Stopp**-Knopf (bricht den laufenden Befehl ab, wie `Strg+C`).
- **Verlauf** (Uhr-Symbol oben): alle bisherigen Befehle mit Suche. Antippen übernimmt den Befehl in die Befehlszeile, ▶ führt ihn sofort aus, ★ macht ihn zum Favoriten. Passwörter landen nie im Verlauf.
- **Grafischer Desktop** (Bildschirm-Symbol oben): zeigt die Cinnamon-Oberfläche deines Servers im Querformat auf dem ganzen Bildschirm. Es ist derselbe Desktop wie in der Windows-Version: am PC anfangen, am Handy weitermachen. Alles läuft durch die SSH-Verbindung, es wird kein Port geöffnet. Fehlt TigerVNC auf dem Server, führt die App durch die Installation. Hintergrundbild und Animationen gibt es dort nicht, das spart Daten, Akku und Serverlast; am echten Monitor des Servers bleibt alles, wie es ist. Ist die App im Hintergrund, pausiert die Übertragung.
- **Programme wie `nano`, `htop` oder `less`** funktionieren: Die App schaltet dafür automatisch auf **Direkteingabe** um (jede Taste geht sofort an den Server). Mit dem Knopf links neben dem Eingabefeld schaltest du auch selbst um.
- **Passwortabfragen** (z. B. bei `sudo`) erkennt die App: Das Eingabefeld wird gelb, die Eingabe ist verdeckt und wird nicht gespeichert.
  Ist das Passwort des Servers gespeichert, erscheint darüber **„Passwort per Fingerabdruck einfügen“**: Nach Fingerabdruck, Gesichtserkennung oder Geräte-PIN schickt die App das Passwort direkt ans Terminal. Sie tut das nur, solange das Terminal gerade nach einem Passwort fragt. Bei Abfragen für andere Rechner oder Dienste (z. B. `git push` zu GitHub) erscheint der Knopf nicht.
- **Gesten:** Wischen scrollt durch die Ausgabe, zwei Finger ändern die Schriftgröße, langes Drücken öffnet „Text kopieren“.
- **Verbindung bleibt offen,** wenn du kurz in eine andere App wechselst (mit Benachrichtigung und „Trennen“-Knopf). Ab Android 13 fragt die App dafür beim ersten Verbinden einmal nach der Erlaubnis für Benachrichtigungen.
- **Widgets für den Startbildschirm:**
  - **Schnellstart:** ein Server mit zwei großen Knöpfen, „Desktop“ und „Terminal“.
  - **Meine Befehle:** deine Favoriten (★) aus dem Verlauf. Zieh das Widget größer oder kleiner, dann passen sich Spalten und Zeilen an. Ein Tipp setzt den Befehl nur in die Befehlszeile, gestartet wird er erst mit ➤.
  - Beide übernehmen das Design der App und verbrauchen im Hintergrund keinen Akku.
- **Designs:** Nachtblau, Polarlicht, Schwarz (AMOLED) und Tag, dazu die Terminal-Farben AMOLED, Klassisch, Neon und Retro-Grün, wie am PC.
- **Automatische Updates:** Beim Start schaut die App auf GitHub nach einer neuen Version und installiert sie auf Knopfdruck.

### Installation

1. Öffne auf dem Handy die [Releases-Seite](https://github.com/irondrax/Terminaler/releases) und lade bei **Terminaler Mobile** die Datei `Terminaler-Mobile-x.y.z.apk` herunter.
2. Öffne die Datei. Android fragt beim ersten Mal, ob der Browser Apps installieren darf: **Zulassen**, dann **Installieren**.
3. Server hinzufügen (wie oben bei „SSH auf dem Linux-Mint-Server einschalten“ beschrieben) und lostippen.

Voraussetzung: Android 8 oder neuer. Handy und Server müssen im selben WLAN sein.

### Bedienung

| Aktion | So geht's |
| --- | --- |
| Befehl ausführen | Unten eintippen, dann ➤ oder die Enter-Taste der Tastatur |
| Früheren Befehl wiederholen | Vorschlag über der Befehlszeile antippen, `↑` in der Tastenleiste oder Verlauf (Uhr-Symbol) → ▶ |
| Laufenden Befehl abbrechen | **Stopp** in der Tastenleiste |
| Namen vervollständigen | Anfang tippen, dann **Tab** |
| Passwort bei `sudo` eingeben | **Passwort per Fingerabdruck einfügen** antippen (wenn das Passwort gespeichert ist) oder ins gelbe Feld tippen |
| Strg-Kombination (z. B. `Strg+X` in nano) | **Strg** antippen, dann die Taste |
| Text kopieren | Lange aufs Terminal drücken oder ⋮ → Text kopieren |
| Einfügen | Lange ins Eingabefeld drücken oder ⋮ → Einfügen |
| Schrift größer/kleiner | Mit zwei Fingern ziehen oder ⋮ → Schrift größer/kleiner |
| Verbindung trennen | Pfeil oben links oder ⋮ → Trennen |
| Widget hinzufügen | Lange auf eine freie Stelle des Startbildschirms drücken → Widgets → Terminaler Mobile |
| Widget-Größe ändern | Widget lange drücken, loslassen, dann am Rand ziehen |

**Im grafischen Desktop:**

| Geste | Wirkung |
| --- | --- |
| Tippen (zweimal) | Klick (Doppelklick) |
| Halten | Rechtsklick |
| Halten und ziehen | Fenster und Dateien verschieben, Text markieren (losziehen, sobald der Ring erscheint) |
| Runder Knopf → Ziehen | Wischen verschiebt sofort, ohne Halten; noch einmal tippen: Wischen scrollt wieder |
| Mit einem Finger wischen | Scrollen |
| Mit zwei Fingern ziehen | Vergrößern und Ausschnitt verschieben |
| Runder Knopf | Menü: zurück zum Terminal, Tastatur, Einfügen, Darstellung größer/kleiner, Hilfe. Ziehe ihn dorthin, wo er nicht stört. |

Mit der Tastatur erscheinen auch Esc, Tab, Strg, Alt, Pfeile und Entf. Im Desktop kopierter Text landet automatisch auf dem Handy.

## Neue Version veröffentlichen (für Entwickler)

Updates kommen aus den GitHub-Releases dieses Repositorys. So veröffentlichst du eine neue Version:

1. Öffne auf GitHub den Reiter **Actions** → **Neue Version veröffentlichen** → **Run workflow**.
2. Trage eine höhere Versionsnummer ein (z. B. `1.0.1`) und starte den Workflow.

Der Workflow erhöht die Version in `package.json`, baut den Installer unter Windows und veröffentlicht ihn als Release.
Lässt du das Feld leer, wird die aktuelle Version neu gebaut und ersetzt.
Alle installierten Terminaler-Apps bieten das Update dann beim nächsten Start an.

Alternativ: Version in `package.json` erhöhen, committen und ein passendes Tag pushen (`git tag v1.0.1 && git push origin v1.0.1`).

> Die Update-Funktion setzt voraus, dass das Repository **öffentlich** ist, damit die App die Releases ohne Anmeldung lesen kann.

### Android-Version veröffentlichen

1. Einmalig zwei Secrets anlegen (GitHub → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**):
   - `ANDROID_KEYSTORE_BASE64`: der Signaturschlüssel, Base64-kodiert
   - `ANDROID_KEYSTORE_PASSWORD`: sein Passwort

   Einen neuen Schlüssel erzeugst du mit
   `keytool -genkeypair -keystore terminaler.keystore -storetype PKCS12 -alias terminaler -keyalg RSA -keysize 4096 -validity 36500`
   und kodierst ihn mit `base64 -w0 terminaler.keystore`. **Den Schlüssel gut aufheben:** Updates lassen sich nur mit demselben Schlüssel installieren.
2. **Actions** → **Android-Version veröffentlichen** → **Run workflow** → Versionsnummer eintragen (z. B. `1.0.1`).

Der Workflow setzt die Version in `android/gradle.properties`, testet, baut die APK und veröffentlicht sie als Release `android-v1.0.1`.
Dieses Release wird nicht als „neuestes“ markiert, damit die Windows-Version weiterhin ihre eigenen Updates findet.
Jeder Push mit Änderungen an der App baut außerdem eine Test-APK (Workflow **Android**, unter „Artifacts“).

### Lokal entwickeln

```bash
npm install
npm start          # App starten
npm test           # Tests (inkl. echter SSH-Verbindung gegen einen Test-Server)
npm run dist       # Installer bauen (unter Windows)
```

Aufbau:

- `src/main/`: Hauptprozess (SSH-Verbindung, Datenablage, Netzwerksuche, Updates)
- `src/preload.js`: sichere Brücke zur Oberfläche
- `src/renderer/`: Oberfläche (HTML/CSS/JS, Terminal mit xterm.js)
- `android/`: Terminaler Mobile (Kotlin, Jetpack Compose; Terminal mit xterm.js und Desktop mit noVNC in einer WebView, SSH mit JSch).
  Befehlserkennung (`history-capture.js`), Farbdesigns (`themes.js`) und das Startskript für den grafischen Desktop (`desktop-start.sh`) teilt sie sich mit der Desktop-Version.

```bash
cd android
./gradlew testDebugUnitTest   # Tests (inkl. echter SSH-Verbindung gegen einen Test-Server)
./gradlew assembleDebug       # Test-APK: app/build/outputs/apk/debug/
./gradlew recordRoborazziDebug --tests '*ScreenshotTest*'   # Bildschirmfotos für docs/android/
```
