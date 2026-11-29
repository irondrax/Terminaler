# Terminaler

Ein einfacher SSH-Client für **Windows 11**, mit dem du dich mit deinem Linux-Server im Heimnetz verbindest (z. B. Linux Mint).
Ohne Vorkenntnisse nutzbar: Server einmal eintragen und danach mit einem Klick verbinden.

![Terminal mit Verlauf](docs/terminal.png)

## Funktionen

- **Server mit einem Klick verbinden:** Adresse, Benutzername und Passwort werden einmal gespeichert. Das Passwort wird mit deinem Windows-Konto verschlüsselt.
- **Server im Netzwerk suchen:** Wenn du die IP-Adresse nicht kennst, klicke im Dialog auf „Im Netzwerk suchen“.
- **Vollwertiges Terminal:** Auch Programme wie `nano`, `htop` oder `top` funktionieren.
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

## Neue Version veröffentlichen (für Entwickler)

Updates kommen aus den GitHub-Releases dieses Repositorys. So veröffentlichst du eine neue Version:

1. Öffne auf GitHub den Reiter **Actions** → **Neue Version veröffentlichen** → **Run workflow**.
2. Trage eine höhere Versionsnummer ein (z. B. `1.0.1`) und starte den Workflow.

Der Workflow erhöht die Version in `package.json`, baut den Installer unter Windows und veröffentlicht ihn als Release.
Lässt du das Feld leer, wird die aktuelle Version neu gebaut und ersetzt.
Alle installierten Terminaler-Apps bieten das Update dann beim nächsten Start an.

Alternativ: Version in `package.json` erhöhen, committen und ein passendes Tag pushen (`git tag v1.0.1 && git push origin v1.0.1`).

> Die Update-Funktion setzt voraus, dass das Repository **öffentlich** ist, damit die App die Releases ohne Anmeldung lesen kann.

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
