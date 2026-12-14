# Krypto-Tagebuch

Ein quelloffenes persönliches Tagebuch für Menschen, die Dinge aufschreiben, die geheim bleiben sollen. Einträge, Übungen, Stimmungsnotizen, eigene Vorlagen und Schlagwörter werden alle verschlüsselt gespeichert. Schreiben können Sie jederzeit, auch wenn das Tagebuch verborgen ist; zum Lesen wird das geheime Passwort gebraucht.

## So funktioniert es

- Bei der ersten Anmeldung legen Sie ein **geheimes Passwort** fest. Standardmäßig schlägt das Tagebuch eine zufällige Phrase aus sechs Wörtern vor (≈77 Bit), die Sie aus dem Gedächtnis eintippen. Ein eigenes Passwort wird nur angenommen, wenn es mindestens ebenso stark ist (nbvcxz, ab 64 Bit). Das Anmeldepasswort und das geheime Passwort sind zwei verschiedene Dinge.
- Jeder Benutzer hat ein X25519-Schlüsselpaar.
  - **Der öffentliche Schlüssel** liegt im Klartext. Jedes Dokument wird damit versiegelt: X25519 + HKDF-SHA256 + AES-256-GCM, mit einem frischen Einmalschlüssel für jeden Speichervorgang. Deshalb braucht Schreiben kein Passwort.
  - **Der private Schlüssel** ist mit einem aus dem Passwort abgeleiteten Schlüssel umhüllt (Argon2id, 64 MiB, 3 Durchgänge). Er wird nur zum Lesen gebraucht und bleibt im Serverspeicher, solange das Tagebuch geöffnet ist.
- Alles Persönliche ist eine Zeile einer einzigen Tabelle, `SEALED_DOCUMENT`: Id, Eigentümer, Version und Geheimtext. Typ, Daten, Titel, Texte, Bewertungen und Schlagwörter stecken alle darin, und der Klartext wird auf ein Vielfaches von 512 Byte aufgefüllt.
- **„Alles verbergen"** ist ein roter Knopf auf jedem Bildschirm, ebenso `Strg+Umschalt+H`. Er löscht den privaten Schlüssel aus dem Speicher, und jeder offene Tab verliert, was er angezeigt hat.
- **Blind schreiben.** Solange das Tagebuch verborgen ist, können Sie Einträge anlegen, Übungen aus eingebauten oder geteilten Vorlagen beginnen und Ihre Stimmung festhalten. Lesen können Sie das erst nach „Öffnen".
- **Schrittweises Verbergen** (in den Einstellungen gesetzt, im Browser gespeichert):
  - der Fokusmodus verwischt alles außer dem Block, den Sie gerade schreiben;
  - der Vorhang verwischt alles nach 30 Sekunden Untätigkeit oder sobald Sie den Tab verlassen; eine Taste oder ein Klick hebt ihn auf;
  - „Alles verbergen" geschieht von selbst nach 5 Minuten ohne Aktivität, mit einer Rückfallsicherung von 15 Minuten auf dem Server.
- Der Browser bekommt nichts Überflüssiges:
  - das Feld für das geheime Passwort wird nicht als Passwort erkannt, also bieten Browser nicht an, es zu speichern (nicht garantiert);
  - Rechtschreibprüfung, Seitenübersetzung und Formularverlauf sind aus;
  - Seiten werden nicht zwischengespeichert;
  - Header verbieten der Seite selbst Kamera, Mikrofon, Standort und Bildschirmaufnahme (das hält Bildschirmrekorder des Betriebssystems nicht auf).

## Paranoia

- **Panikpasswort.** Wenn Sie gezwungen werden, das Tagebuch zu öffnen, geben Sie es statt des geheimen Passworts ein. Das Tagebuch wird stillschweigend zerstört, ein neues leeres öffnet sich, und das Panikpasswort wird dessen normales Passwort. Haken:
  - Datenbanksicherungen enthalten weiterhin das alte Tagebuch (verschlüsselt mit Ihrem echten Passwort);
  - Daten unter Druck zu vernichten kann rechtliche Folgen haben;
  - der Quellcode ist offen, wer Sie unter Druck setzt, kann die Funktion also kennen.
- **Totmannschalter.** Wählen Sie 7, 30 oder 90 Tage: so lange keine Anmeldung, und das Tagebuch löscht sich selbst. Jede Anmeldung und jedes „Öffnen" setzt die Frist zurück; die Einstellungen zeigen, wie viel bleibt. Der Zeitpunkt des letzten Besuchs wird im Klartext gespeichert.
- Panikpasswort und Totmannschalter sind nur bei geöffnetem Tagebuch sichtbar und änderbar, und sie zu entfernen oder zu ändern braucht das geheime Passwort. „Tagebuch löschen" braucht kein Passwort: es ist der Ausweg für alle, die es vergessen haben. Wer Ihr Anmeldepasswort hat, kann das Tagebuch also löschen, aber nicht lesen.
- **„Voll paranoid"** (in diesem Browser):
  - Text im Editor, in Listen und Diagrammen ist immer verwischt, auch während des Tippens; halten Sie die Maus auf einem Block oder Alt in einem Feld, um zu lesen;
  - das geheime Passwort wird nur über eine Bildschirmtastatur eingegeben, deren Tasten sich nach jedem Anschlag neu mischen, ein Keylogger bekommt also nichts;
  - Vorhang nach 10 Sekunden, „Alles verbergen" nach einer Minute.

  Ein Bildschirmrekorder sieht trotzdem, was Sie sich zu betrachten entscheiden, und die Klicks auf der Bildschirmtastatur. Gegen einen kompromittierten Rechner hilft wirklich nur ein anderer, sauberer Rechner.

## Starten

Java 21 und PostgreSQL 16 (oder Docker).

```bash
docker compose up -d diary-postgres      # Datenbank auf localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Anderer Port: `./gradlew bootRun --args='--server.port=8091'`. Datenbankeinstellungen: `main.datasource.*` oder Spring-Umgebungsvariablen. Nur PostgreSQL.

Standardanmeldung `admin` / `admin`. Der Administrator legt Benutzer an und vergibt `ui-minimal`, `diary-user` und `diary-own-rows`; `diary-user` kann ohne `diary-own-rows` nicht bestehen. Eine Selbstregistrierung gibt es nicht. Ein Benutzer mit nicht leerem Tagebuch kann nicht gelöscht werden: er löscht es zuerst in den Einstellungen.

Tests: `./gradlew test` (braucht Docker).

## Bevor Sie andere Menschen hereinlassen

- Ändern Sie das `admin`-Passwort und entfernen Sie `ui.login.defaultUsername` / `ui.login.defaultPassword`.
- `admin` hat vollen Zugriff. Das erlaubt nicht, irgendein Tagebuch zu lesen, das nur als Geheimtext vorliegt, aber wer den Server betreibt, könnte die Software austauschen. Vertrauen Sie dem Server so weit wie seinem Betreiber.
- Legen Sie für die Benutzerverwaltung ein eigenes Konto mit `user-admin` und `user-admin-rows` an: es vergibt nur Tagebuchrollen und kann privilegierte Benutzer nicht anfassen.
- Nur HTTPS (ein Reverse Proxy wie nginx oder Caddy). Hinter einem Proxy setzen Sie `server.forward-headers-strategy=native`, sonst sieht der Schutz gegen Anmeldeversuche jeden Client als eine IP.
- Sichern Sie die Datenbank; Sicherungen enthalten nur Geheimtext.

## Was geschützt ist und was nicht

**Die Kryptografie hatte keine unabhängige Prüfung.** Das Verfahren ist aus
üblichen Bausteinen gebaut (X25519, HKDF-SHA256, AES-256-GCM, Argon2id) und
erfindet nichts Eigenes, aber es wurde von einer Person zusammengesetzt und von
niemandem sonst geprüft. Bevor Sie diesem Tagebuch etwas anvertrauen, das Sie in
echte Gefahr bringen könnte, gehen Sie davon aus, dass ein Fehler im Zusammenbau
möglich ist. Prüfung und Kritik des Verfahrens sind willkommen.

**Geschützt:**
- gegen abgeflossene Datenbanken, Sicherungen und den Administrator der Installation: gespeichert wird nur Geheimtext;
- gegen einen flüchtigen Blick: Fokusmodus, Vorhang, „Alles verbergen";
- gegen Manipulation einzelner Dokumente: ein Geheimtext ist an seine Zeile und seinen Eigentümer gebunden, ein verschobenes oder verändertes Dokument öffnet sich nicht und wird als beschädigt gemeldet. Ein ausgetauschter öffentlicher Schlüssel fällt beim „Öffnen" auf, wird repariert und gemeldet.

**Nicht geschützt:**
- **der Server, solange das Tagebuch geöffnet ist.** Der private Schlüssel und entschlüsselter Text liegen im Serverspeicher; verschlüsselt wird auf dem Server, nicht im Browser; Java kann nicht garantieren, dass keine Kopien zurückbleiben;
- **ein kompromittierter Rechner.** Browser-Erweiterungen, Keylogger und Bildschirmrekorder sehen, was Sie sehen. Bei ernster Bedrohung nehmen Sie ein eigenes vertrauenswürdiges Gerät oder ein Live-System wie Tails und ein Browserprofil ohne Erweiterungen;
- **was mit der Datenbank unbemerkt geschehen kann, solange das Tagebuch verborgen ist:** ein gefälschtes Dokument hinzufügen (der öffentliche Schlüssel ist öffentlich), eine alte Fassung wiedereinspielen, ein Dokument löschen, den öffentlichen Schlüssel bis zum nächsten „Öffnen" austauschen; blind Geschriebenes kann währenddessen an jemand anderen versiegelt werden;
- **Metadaten:** wie viele Dokumente Sie haben, ihre ungefähre Größe (auf 512 Byte genau) und welche Zeilen sich zwischen zwei Sicherungen geändert haben;
- **geteilte Vorlagen** liegen im Klartext, sonst würde sie niemand sehen. Antworten darauf sind immer verschlüsselt;
- **die lesbare Kopie** aus den Einstellungen ist Markdown im Klartext auf Ihrem Rechner.

**Ein vergessenes geheimes Passwort lässt sich nicht wiederherstellen.** Es wird nirgends gespeichert. Wir raten davon ab, es aufzuschreiben: ein aufgeschriebenes Passwort macht aus einem Krypto-Tagebuch ein Papiertagebuch. „Tagebuch löschen" in den Einstellungen entfernt alles, damit Sie neu anfangen können.

## Export

- **Versiegelte Sicherung**, auch im verborgenen Zustand verfügbar: `keys.json` (Schlüssel und Argon2-Parameter), `documents.json` (Dokumente wie gespeichert) und `FORMAT.txt` (wie zu entschlüsseln ist). Sie öffnet sich nur mit dem geheimen Passwort und kann überall liegen.
- **Lesbare Kopie** (Markdown): nur bei geöffnetem Tagebuch, mit einer Warnung.

Einen Import gibt es noch nicht; das Format ist dafür vorbereitet.

## Lizenzen

- Englische Passphrasen-Wörter: EFF Large Wordlist, CC BY 3.0.
- Die russische Liste stammt aus FrequencyWords (Hermit Dave), CC BY-SA 4.0; siehe `src/main/resources/com/company/diary/passphrase/README.md`.
- Das Tagebuch selbst steht unter der Apache License 2.0, siehe `LICENSE`.

---

**Andere Sprachen:** [English](README.md) · [Русский](README.ru.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md)
