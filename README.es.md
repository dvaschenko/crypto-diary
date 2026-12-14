# Diario cifrado

Un diario personal de código abierto para quienes escriben cosas destinadas a permanecer en secreto. Las entradas, las prácticas, las notas de estado de ánimo, las plantillas propias y las etiquetas se guardan cifradas. Puede escribir en cualquier momento, incluso con el diario oculto; para leer hace falta la contraseña secreta.

## Cómo funciona

- En el primer inicio de sesión usted fija una **contraseña secreta**. Por omisión el diario propone una frase aleatoria de seis palabras (≈77 bits) que usted teclea de memoria. Una contraseña propia se acepta solo si no es más débil (nbvcxz, desde 64 bits). La contraseña de acceso y la contraseña secreta son cosas distintas.
- Cada usuario tiene un par de claves X25519.
  - **La clave pública** se guarda en claro. Cada documento se sella con ella: X25519 + HKDF-SHA256 + AES-256-GCM, con una clave de un solo uso nueva en cada guardado. Por eso escribir no necesita contraseña.
  - **La clave privada** está envuelta por una clave derivada de la contraseña (Argon2id, 64 MiB, 3 pasadas). Solo hace falta para leer y permanece en la memoria del servidor mientras el diario está abierto.
- Todo lo personal es una fila de una única tabla, `SEALED_DOCUMENT`: id, propietario, versión y texto cifrado. El tipo, las fechas, los títulos, los textos, las puntuaciones y las etiquetas van todos dentro, y el texto en claro se rellena hasta un múltiplo de 512 bytes.
- **«Ocultar todo»** es un botón rojo en cada pantalla, también `Ctrl+Mayús+H`. Borra la clave privada de la memoria, y toda pestaña abierta pierde lo que mostraba.
- **Escritura a ciegas.** Con el diario oculto puede crear entradas, empezar prácticas desde plantillas propias o compartidas y anotar su estado de ánimo. Leerlo solo será posible tras «Abrir».
- **Ocultación gradual** (se ajusta en Configuración, se guarda en el navegador):
  - el modo foco difumina todo salvo el bloque que está escribiendo;
  - la cortina difumina todo tras 30 segundos de inactividad o en cuanto usted deja la pestaña; una tecla o un clic la levanta;
  - «Ocultar todo» ocurre por sí solo tras 5 minutos sin actividad, con un respaldo de 15 minutos en el servidor.
- Al navegador no se le da nada de más:
  - el campo de la contraseña secreta no se reconoce como contraseña, así que los navegadores no ofrecen guardarla (sin garantía);
  - la corrección ortográfica, la traducción de la página y el historial de formularios están desactivados;
  - las páginas no se almacenan en caché;
  - las cabeceras prohíben a la propia página la cámara, el micrófono, la ubicación y la captura de pantalla (esto no detiene a los grabadores de pantalla del sistema operativo).

## Paranoia

- **Contraseña de pánico.** Si le obligan a abrir el diario, introdúzcala en lugar de la secreta. El diario se destruye en silencio, se abre uno nuevo vacío, y la contraseña de pánico pasa a ser su contraseña normal. Advertencias:
  - las copias de seguridad de la base de datos siguen conteniendo el diario viejo (cifrado con su contraseña real);
  - destruir datos bajo presión puede tener consecuencias legales;
  - el código es abierto, así que quien le presiona puede conocer la función.
- **Interruptor de hombre muerto.** Elija 7, 30 o 90 días: sin iniciar sesión durante ese tiempo, el diario se borra solo. Cada inicio de sesión y cada «Abrir» reinicia la cuenta atrás; Configuración muestra cuánto queda. La hora de la última visita se guarda en claro.
- La contraseña de pánico y el interruptor de hombre muerto solo son visibles y modificables con el diario abierto, y quitarlos o cambiarlos exige la contraseña secreta. «Borrar diario» no pide contraseña: es la salida para quien la ha olvidado. Así que quien tenga su contraseña de acceso puede borrar el diario, pero no leerlo.
- **«Paranoia total»** (en este navegador):
  - el texto en el editor, las listas y los gráficos está siempre difuminado, incluso mientras escribe; mantenga el ratón sobre un bloque o Alt en un campo para leer;
  - la contraseña secreta se introduce solo con un teclado en pantalla cuyas teclas se rebarajan tras cada pulsación, de modo que un registrador de teclas no obtiene nada;
  - cortina a los 10 segundos, «Ocultar todo» al minuto.

  Un grabador de pantalla sigue viendo lo que usted decide mirar y los clics en el teclado en pantalla. Contra un ordenador comprometido solo protege de verdad otro ordenador limpio.

## Puesta en marcha

Java 21 y PostgreSQL 16 (o Docker).

```bash
docker compose up -d diary-postgres      # base de datos en localhost:5434, diary/diary
./gradlew bootRun                        # http://localhost:8080
```

Otro puerto: `./gradlew bootRun --args='--server.port=8091'`. Ajustes de la base de datos: `main.datasource.*` o variables de entorno de Spring. Solo PostgreSQL.

Acceso por omisión `admin` / `admin`. El administrador crea usuarios y concede `ui-minimal`, `diary-user` y `diary-own-rows`; `diary-user` no puede existir sin `diary-own-rows`. No hay registro propio. Un usuario con el diario no vacío no se puede borrar: primero lo borra él en Configuración.

Pruebas: `./gradlew test` (necesita Docker).

## Antes de dejar entrar a otras personas

- Cambie la contraseña de `admin` y quite `ui.login.defaultUsername` / `ui.login.defaultPassword`.
- `admin` tiene acceso total. Eso no le permite leer el diario de nadie, que es solo texto cifrado, pero quien opera el servidor podría sustituir el software. Confíe en el servidor tanto como en su operador.
- Para la gestión de usuarios cree una cuenta aparte con `user-admin` y `user-admin-rows`: concede solo roles del diario y no puede tocar usuarios privilegiados.
- Solo HTTPS (un proxy inverso como nginx o Caddy). Tras un proxy ponga `server.forward-headers-strategy=native`, si no la protección contra intentos de acceso ve a todos los clientes como una sola IP.
- Haga copias de seguridad de la base de datos; las copias contienen solo texto cifrado.

## Qué está protegido y qué no

**La criptografía no ha pasado ninguna auditoría independiente.** El esquema está
construido con primitivas estándar (X25519, HKDF-SHA256, AES-256-GCM, Argon2id) y
no inventa nada propio, pero lo ha montado una sola persona y nadie más lo ha
revisado. Antes de confiar a este diario algo que pueda ponerle en peligro real,
dé por supuesto que es posible un error de montaje. La revisión y la crítica del
esquema son bienvenidas.

**Protegido:**
- frente a filtraciones de la base de datos, de las copias de seguridad y frente al administrador de la instalación: solo se guarda texto cifrado;
- frente a una mirada casual: modo foco, cortina, «Ocultar todo»;
- frente a la manipulación de documentos sueltos: un texto cifrado está ligado a su fila y a su propietario, de modo que un documento movido o alterado no se abre y se informa como dañado. Una clave pública sustituida se detecta al «Abrir», se repara y se informa.

**No protegido:**
- **el servidor mientras el diario está abierto.** La clave privada y el texto descifrado están en la memoria del servidor; el cifrado ocurre en el servidor, no en el navegador; Java no puede garantizar que no queden copias;
- **un ordenador comprometido.** Las extensiones del navegador, los registradores de teclas y los grabadores de pantalla ven lo que usted ve. Ante una amenaza seria use un dispositivo aparte de confianza o un sistema en vivo como Tails, y un perfil de navegador sin extensiones;
- **lo que se puede hacer a la base de datos sin que se note mientras el diario está oculto:** añadir un documento falsificado (la clave pública es pública), reinyectar una versión antigua, borrar un documento, cambiar la clave pública hasta el siguiente «Abrir»; lo escrito a ciegas entretanto puede quedar sellado para otra persona;
- **los metadatos:** cuántos documentos tiene, su tamaño aproximado (con precisión de 512 bytes) y qué filas han cambiado entre dos copias de seguridad;
- **las plantillas compartidas** están en claro, de lo contrario nadie las vería. Las respuestas a ellas van siempre cifradas;
- **la copia legible** de Configuración es Markdown en claro en su ordenador.

**Una contraseña secreta olvidada no se puede recuperar.** No se guarda en ningún sitio. Recomendamos no anotarla: una contraseña escrita convierte un diario cifrado en uno de papel. «Borrar diario», en Configuración, elimina todo para que pueda empezar de nuevo.

## Exportación

- **Copia sellada**, disponible incluso con el diario oculto: `keys.json` (claves y parámetros de Argon2), `documents.json` (documentos tal como se guardan) y `FORMAT.txt` (cómo descifrarlos). Se abre solo con la contraseña secreta y puede guardarse en cualquier parte.
- **Copia legible** (Markdown): solo con el diario abierto, y con una advertencia.

Todavía no hay importación; el formato ya está preparado para ella.

## Licencias

- Palabras inglesas para las frases de contraseña: EFF Large Wordlist, CC BY 3.0.
- La lista rusa deriva de FrequencyWords (Hermit Dave), CC BY-SA 4.0; véase `src/main/resources/com/company/diary/passphrase/README.md`.
- El diario mismo se distribuye bajo la Apache License 2.0, véase `LICENSE`.

---

**Otros idiomas:** [English](README.md) · [Русский](README.ru.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Italiano](README.it.md)
