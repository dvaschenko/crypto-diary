# Crypto diary

An open-source personal diary for people who write things meant to stay secret. Entries, practices, mood check-ins, own templates and tags are all stored encrypted. You can write at any time, even while the diary is hidden; reading needs the secret password.

## How it works

- At first login you set a **secret password**. By default the diary offers a six-word random phrase (≈77 bits) that you type back from memory. An own password is accepted only if it is at least as strong (nbvcxz, 64 bits or more). The login password and the secret password are different things.
- Every user has an X25519 key pair.
  - **The public key** is stored in clear. Every document is sealed to it with X25519 + HKDF-SHA256 + AES-256-GCM, using a fresh one-time key for each save, so writing needs no password.
  - **The private key** is wrapped by a key derived from the password (Argon2id, 64 MiB, 3 passes). It is needed only for reading and stays in server memory while the diary is open.
- Everything personal is a row of one table, `SEALED_DOCUMENT`: id, owner, version and ciphertext. Type, dates, titles, texts, scores and tags are all inside, and the plaintext is padded to a multiple of 512 bytes.
- **"Hide all"** is a red button on every screen, also `Ctrl+Shift+H`. It wipes the private key from memory, and every open tab drops what it showed.
- **Blind writing.** While hidden you can create entries, start practices from built-in or shared templates and log mood. You can read them only after "Open".
- **Gradual hiding** (set in Settings, stored in the browser):
  - focus mode blurs everything but the block being written;
  - the shutter blurs everything after 30 s idle or as soon as you leave the tab; a key or a click lifts it;
  - "Hide all" happens by itself after 5 minutes without activity, with a 15-minute backstop on the server.
- The browser gets nothing extra:
  - the secret password field is not recognized as a password, so browsers do not offer to save it (not guaranteed);
  - spell check, page translation and form history are off;
  - pages are not cached;
  - headers forbid the page itself camera, microphone, location and screen capture (this does not stop screen recorders of the operating system).

## Paranoia

- **Panic password.** If you are forced to open the diary, enter it instead of the secret password. The diary is silently destroyed, a new empty one opens, and the panic password becomes its normal password. Caveats:
  - database backups still hold the old diary (encrypted with your real password);
  - destroying data under pressure may have legal consequences;
  - the code is open, so whoever pressures you may know about the feature.
- **Dead man's switch.** Choose 7, 30 or 90 days: no login for that long and the diary erases itself. Every login and "Open" restarts the countdown; Settings shows how much is left. The time of the last visit is stored in clear.
- The panic password and the dead man's switch are visible and changeable only while the diary is open, and removing or changing them needs the secret password. "Erase diary" needs no password: it is the way out for those who forgot it. So whoever has your login password can erase the diary, but not read it.
- **"Full paranoid"** (in this browser):
  - text in the editor, lists and charts is always blurred, even while typing; hold the mouse on a block or Alt in a field to read;
  - the secret password is entered only with an on-screen keyboard whose keys reshuffle after each press, so a keylogger gets nothing;
  - shutter after 10 seconds, "Hide all" after a minute.

  A screen recorder still sees what you choose to peek at and the clicks on the on-screen keyboard. Only a different, clean computer really protects against a compromised one.

## Running

Java 21 and PostgreSQL 16 (or Docker).

```bash
docker compose up -d diary-postgres      # database on localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Other port: `./gradlew bootRun --args='--server.port=8091'`. Database settings: `main.datasource.*` or Spring environment variables. PostgreSQL only.

Default login `admin` / `admin`. The administrator creates users and grants `ui-minimal`, `diary-user` and `diary-own-rows`; `diary-user` cannot exist without `diary-own-rows`. There is no self sign-up. A user with a non-empty diary cannot be deleted: they erase it in Settings first.

Tests: `./gradlew test` (needs Docker).

## Before letting other people in

- Change the `admin` password and remove `ui.login.defaultUsername` / `ui.login.defaultPassword`.
- `admin` has full access. That does not let it read anyone's diary, which is ciphertext only, but whoever runs the server could replace the software. Trust the server as much as its operator.
- For user management create a separate account with `user-admin` and `user-admin-rows`: it grants only diary roles and cannot touch privileged users.
- HTTPS only (a reverse proxy such as nginx or Caddy). Behind a proxy set `server.forward-headers-strategy=native`, otherwise login brute-force protection sees every client as one IP.
- Back up the database; backups hold ciphertext only.

## What is protected and what is not

**The cryptography has had no independent audit.** The scheme is built from
standard primitives (X25519, HKDF-SHA256, AES-256-GCM, Argon2id) and invents
nothing of its own, but it was assembled by one person and reviewed by nobody
else. Before trusting this diary with something that could put you in real
danger, assume an assembly mistake is possible. Review and criticism of the
scheme are welcome.

**Protected:**
- against leaked databases, backups and the installation's administrator: only ciphertext is stored;
- against a casual glance: focus mode, shutter, "Hide all";
- against tampering with single documents: a ciphertext is bound to its row and owner, so a moved or altered document does not open and is reported as damaged. A replaced public key is noticed at "Open", fixed, and reported.

**Not protected:**
- **the server while the diary is open.** The private key and decrypted text are in server memory; encryption happens on the server, not in the browser; Java cannot guarantee no copies remain;
- **a compromised computer.** Browser extensions, keyloggers and screen recorders see what you see. For a serious threat use a separate trusted device or a live system such as Tails, and a browser profile without extensions;
- **what can be done to the database unnoticed while the diary is hidden:** adding a forged document (the public key is public), replaying an old version, deleting a document, swapping the public key until the next "Open" — blind writing meanwhile may be sealed to someone else;
- **metadata:** how many documents you have, their approximate size (to 512 bytes), and which rows changed between two backups;
- **shared templates** are in clear text, otherwise nobody would see them. Answers to them are always encrypted;
- **the readable copy** from Settings is clear-text Markdown on your computer.

**A forgotten secret password cannot be recovered.** It is stored nowhere. We advise not to write it down: a written password turns a crypto diary into a paper one. "Erase diary" in Settings deletes everything so you can start over.

## Export

- **Sealed backup**, available even while hidden: `keys.json` (keys and Argon2 parameters), `documents.json` (documents as stored) and `FORMAT.txt` (how to decrypt). It opens only with the secret password and can be kept anywhere.
- **Readable copy** (Markdown): only while the diary is open, with a warning.

No import yet; the format is ready for it.

## Licenses

- English passphrase words: EFF Large Wordlist, CC BY 3.0.
- The Russian list is derived from FrequencyWords (Hermit Dave), CC BY-SA 4.0; see `src/main/resources/com/company/diary/passphrase/README.md`.
- The diary itself is distributed under the Apache License 2.0, see `LICENSE`.

---

**Other languages:** [Русский](README.ru.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md)
