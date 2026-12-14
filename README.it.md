# Diario cifrato

Un diario personale a codice aperto per chi scrive cose destinate a restare segrete. Voci, pratiche, annotazioni sull'umore, modelli propri ed etichette sono tutti conservati cifrati. Si può scrivere in qualsiasi momento, anche a diario nascosto; per leggere serve la password segreta.

## Come funziona

- Al primo accesso si imposta una **password segreta**. Per impostazione predefinita il diario propone una frase casuale di sei parole (≈77 bit) da ridigitare a memoria. Una password propria viene accettata solo se non è più debole (nbvcxz, da 64 bit). La password di accesso e la password segreta sono due cose diverse.
- Ogni utente ha una coppia di chiavi X25519.
  - **La chiave pubblica** è conservata in chiaro. Ogni documento viene sigillato con essa: X25519 + HKDF-SHA256 + AES-256-GCM, con una chiave monouso nuova a ogni salvataggio. Per questo scrivere non richiede alcuna password.
  - **La chiave privata** è avvolta da una chiave derivata dalla password (Argon2id, 64 MiB, 3 passaggi). Serve solo per leggere e resta nella memoria del server finché il diario è aperto.
- Tutto ciò che è personale è una riga di un'unica tabella, `SEALED_DOCUMENT`: id, proprietario, versione e testo cifrato. Tipo, date, titoli, testi, punteggi ed etichette stanno tutti all'interno, e il testo in chiaro viene riempito fino a un multiplo di 512 byte.
- **«Nascondi tutto»** è un pulsante rosso su ogni schermata, oltre a `Ctrl+Maiusc+H`. Cancella la chiave privata dalla memoria, e ogni scheda aperta perde ciò che mostrava.
- **Scrivere alla cieca.** A diario nascosto si possono creare voci, avviare pratiche da modelli integrati o condivisi e annotare l'umore. Leggerle sarà possibile solo dopo «Apri».
- **Occultamento graduale** (si imposta nelle Impostazioni, resta nel browser):
  - la modalità focus sfoca tutto tranne il blocco che si sta scrivendo;
  - la tendina sfoca tutto dopo 30 secondi di inattività o appena si lascia la scheda; un tasto o un clic la solleva;
  - «Nascondi tutto» scatta da solo dopo 5 minuti senza attività, con una rete di sicurezza di 15 minuti sul server.
- Al browser non si dà nulla di superfluo:
  - il campo della password segreta non viene riconosciuto come password, quindi i browser non propongono di salvarla (senza garanzia);
  - correttore ortografico, traduzione della pagina e cronologia dei moduli sono disattivati;
  - le pagine non vengono messe in cache;
  - le intestazioni vietano alla pagina stessa fotocamera, microfono, posizione e cattura dello schermo (questo non ferma i registratori di schermo del sistema operativo).

## Paranoia

- **Password di panico.** Se vi costringono ad aprire il diario, digitatela al posto di quella segreta. Il diario viene distrutto in silenzio, se ne apre uno nuovo vuoto, e la password di panico ne diventa la password normale. Avvertenze:
  - i backup della base di dati contengono ancora il vecchio diario (cifrato con la vostra password vera);
  - distruggere dati sotto costrizione può avere conseguenze legali;
  - il codice è aperto, quindi chi vi costringe può conoscere la funzione.
- **Interruttore dell'uomo morto.** Scegliete 7, 30 o 90 giorni: senza accessi per quel periodo, il diario si cancella da solo. Ogni accesso e ogni «Apri» fa ripartire il conto alla rovescia; le Impostazioni mostrano quanto resta. L'ora dell'ultima visita è conservata in chiaro.
- La password di panico e l'interruttore dell'uomo morto sono visibili e modificabili solo a diario aperto, e rimuoverli o cambiarli richiede la password segreta. «Cancella diario» non chiede password: è la via d'uscita per chi l'ha dimenticata. Dunque chi ha la vostra password di accesso può cancellare il diario, ma non leggerlo.
- **«Paranoia totale»** (in questo browser):
  - il testo nell'editor, negli elenchi e nei grafici è sempre sfocato, anche mentre si scrive; tenete il mouse su un blocco o Alt in un campo per leggere;
  - la password segreta si digita solo con una tastiera a schermo i cui tasti si rimescolano dopo ogni pressione, così un keylogger non ottiene nulla;
  - tendina dopo 10 secondi, «Nascondi tutto» dopo un minuto.

  Un registratore di schermo vede comunque ciò che scegliete di guardare e i clic sulla tastiera a schermo. Contro un computer compromesso protegge davvero solo un altro computer pulito.

## Avvio

Java 21 e PostgreSQL 16 (o Docker).

```bash
docker compose up -d diary-postgres      # base di dati su localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Altra porta: `./gradlew bootRun --args='--server.port=8091'`. Impostazioni della base di dati: `main.datasource.*` o variabili d'ambiente Spring. Solo PostgreSQL.

Accesso predefinito `admin` / `admin`. L'amministratore crea gli utenti e assegna `ui-minimal`, `diary-user` e `diary-own-rows`; `diary-user` non può esistere senza `diary-own-rows`. Non esiste la registrazione autonoma. Un utente con il diario non vuoto non può essere eliminato: prima lo cancella lui nelle Impostazioni.

Test: `./gradlew test` (richiede Docker).

## Prima di far entrare altre persone

- Cambiate la password di `admin` e togliete `ui.login.defaultUsername` / `ui.login.defaultPassword`.
- `admin` ha accesso completo. Questo non gli permette di leggere il diario di nessuno, che è solo testo cifrato, ma chi gestisce il server potrebbe sostituire il software. Fidatevi del server quanto del suo gestore.
- Per la gestione degli utenti create un account separato con `user-admin` e `user-admin-rows`: assegna solo i ruoli del diario e non può toccare gli utenti privilegiati.
- Solo HTTPS (un proxy inverso come nginx o Caddy). Dietro un proxy impostate `server.forward-headers-strategy=native`, altrimenti la protezione contro i tentativi di accesso vede tutti i client come un solo IP.
- Fate il backup della base di dati; i backup contengono solo testo cifrato.

## Che cosa è protetto e che cosa no

**La crittografia non ha avuto alcun audit indipendente.** Lo schema è costruito
con primitive standard (X25519, HKDF-SHA256, AES-256-GCM, Argon2id) e non
inventa nulla di proprio, ma è stato montato da una sola persona e nessun altro
lo ha riletto. Prima di affidare a questo diario qualcosa che potrebbe mettervi
in pericolo reale, date per scontato che un errore di montaggio sia possibile.
Revisione e critica dello schema sono benvenute.

**Protetto:**
- contro la fuga della base di dati, dei backup e contro l'amministratore dell'installazione: viene conservato solo testo cifrato;
- contro uno sguardo di sfuggita: modalità focus, tendina, «Nascondi tutto»;
- contro la manomissione di singoli documenti: un testo cifrato è legato alla propria riga e al proprio proprietario, quindi un documento spostato o alterato non si apre e viene segnalato come danneggiato. Una chiave pubblica sostituita viene notata all'«Apri», riparata e segnalata.

**Non protetto:**
- **il server finché il diario è aperto.** La chiave privata e il testo decifrato stanno nella memoria del server; la cifratura avviene sul server, non nel browser; Java non può garantire che non restino copie;
- **un computer compromesso.** Estensioni del browser, keylogger e registratori di schermo vedono ciò che vedete voi. Di fronte a una minaccia seria usate un dispositivo separato e affidabile oppure un sistema live come Tails, e un profilo del browser senza estensioni;
- **ciò che si può fare alla base di dati senza che si noti mentre il diario è nascosto:** aggiungere un documento falsificato (la chiave pubblica è pubblica), rigiocare una vecchia versione, cancellare un documento, sostituire la chiave pubblica fino al successivo «Apri»; quanto scritto alla cieca nel frattempo può risultare sigillato per qualcun altro;
- **i metadati:** quanti documenti avete, la loro dimensione approssimativa (a 512 byte) e quali righe sono cambiate fra due backup;
- **i modelli condivisi** sono in chiaro, altrimenti nessuno li vedrebbe. Le risposte a essi sono sempre cifrate;
- **la copia leggibile** dalle Impostazioni è Markdown in chiaro sul vostro computer.

**Una password segreta dimenticata non si può recuperare.** Non è conservata da nessuna parte. Consigliamo di non annotarla: una password scritta trasforma un diario cifrato in uno di carta. «Cancella diario», nelle Impostazioni, elimina tutto per poter ricominciare.

## Esportazione

- **Backup sigillato**, disponibile anche a diario nascosto: `keys.json` (chiavi e parametri Argon2), `documents.json` (documenti così come sono conservati) e `FORMAT.txt` (come decifrarli). Si apre solo con la password segreta e può essere tenuto ovunque.
- **Copia leggibile** (Markdown): solo a diario aperto, con un avviso.

L'importazione non c'è ancora; il formato è pronto per essa.

## Licenze

- Parole inglesi per le passphrase: EFF Large Wordlist, CC BY 3.0.
- L'elenco russo deriva da FrequencyWords (Hermit Dave), CC BY-SA 4.0; vedi `src/main/resources/com/company/diary/passphrase/README.md`.
- Il diario stesso è distribuito con licenza Apache 2.0, vedi `LICENSE`.

---

**Altre lingue:** [English](README.md) · [Русский](README.ru.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md)
