# FutBot

**Un chatbot de fútbol que enseña de dónde salieron sus números.** Es un widget que se agrega a cualquier página con dos etiquetas de script. Pregúntale por resultados, tablas, goleadores o alineaciones, en español o en inglés. El modelo decide qué datos consultar, el backend los trae y cada respuesta muestra las consultas que hay detrás.

[English](README.md)

![La demo: la respuesta del bot junto a los datos que recibió](docs/capturas/demo.jpg)

- **Demo**, con respuestas grabadas del bot real: [jeffg025.github.io/futbot](https://jeffg025.github.io/futbot/?lang=es)

---

## El problema

Pregúntale a un modelo de lenguaje quién ganó el fin de semana y te dará un marcador. Hasta puede acertar. En el fútbol, donde la gente se sabe los resultados, basta un marcador inventado para perder su confianza.

FutBot le indica al modelo que no conteste de memoria. Le da 15 herramientas (tablas, jornadas, goles, alineaciones, fichajes, etc.) y el resultado real le llega antes de escribir. Si el dato no está disponible, lo dice.

## Cómo funciona

```
tu sitio                      backend (Spring Boot)                        afuera
┌──────────────┐  pregunta   ┌───────────────────────────┐ herramientas ┌──────────────────┐
│ widget       │ ──────────> │ ciclo del chat (máx. 5    │ <──────────> │ Gemini           │
│ (Shadow DOM) │ <────────── │ vueltas y 8 consultas)    │              ├──────────────────┤
└──────────────┘ respuesta + │ topes de uso y caché      │ <──────────> │ football-data.org│
                 consultas   └───────────────────────────┘    datos     │ API-Football     │
                                                                        └──────────────────┘
```

- **Backend:** Java 21 y Spring Boot 4. Sin framework de IA: el ciclo de herramientas son unas 100 líneas que se pueden leer.
- **Dos fuentes de datos detrás de una interfaz.** football-data.org tiene la temporada actual; API-Football tiene Liga MX, MLS y el detalle de partidos de 2022 a 2024. Un proveedor combinado elige según la pregunta.
- **Widget:** escrito en React y empaquetado con Preact, 12 KB comprimido. Vive en un Shadow DOM: el CSS del sitio y el suyo no se mezclan.

<p align="center"><img src="docs/capturas/movil.jpg" width="280" alt="El widget en un celular"></p>

## Lo que rompieron los datos reales

La primera versión funcionaba en las demostraciones y fallaba con preguntas reales. Estas son las que más me enseñaron:

| Qué pasaba | Arreglo |
|---|---|
| "La jornada 10 de la Liga MX" mezclaba dos torneos, porque el Apertura y el Clausura tienen los mismos números de jornada | Un código para cada torneo, y el bot pregunta si hay dos partidos posibles |
| "Round of 16" (octavos) contaba como la jornada 16 | Solo es jornada una ronda que termina en " - N" |
| Los penales fallados y las tandas salían como goles | Se filtran por tipo de evento |
| "Manchester City" podía dar Manchester United | Comparación de nombres que conoce apodos y acentos, y que avisa de los empates en vez de adivinar |
| A preguntas en inglés contestaba en español, y el primer arreglo volteó el problema | La regla de idioma está escrita en los dos idiomas, y la comprobé con 10 preguntas reales |
| Una petición fallida dejaba la conversación rota para siempre | Cada turno trabaja en una copia del historial y solo la guarda si termina |

## Seguridad y costo

Las claves se quedan en el servidor. El endpoint es público por naturaleza, así que está hecho pensando en el abuso:

- Topes por IP (minuto y día) y un total diario, para que tampoco muchas IP juntas se acaben la cuota.
- `X-Forwarded-For` se ignora si no indicas cuántos proxies tienes; de otro modo cualquiera podría fingir una IP nueva en cada petición.
- Solo los sitios que indiques pueden usar el widget desde un navegador (CORS).
- Mensajes de hasta 500 caracteres, hasta 8 consultas por pregunta y conversaciones que caducan a los 30 minutos.
- El widget crea nodos de texto con la respuesta del modelo y nunca inserta HTML.
- Los errores de los proveedores se registran, y el visitante recibe un mensaje sencillo sin detalles internos.

## Probarlo

Necesitas Java 21 y Node 24. Con una [clave gratuita de Gemini](https://aistudio.google.com/apikey) basta para empezar: sin claves de fútbol usa datos de muestra de La Liga.

```bash
cd widget
npm ci
npm run demo          # compila el widget y lo copia al backend

cd ../backend
mkdir config          # pon tus claves en config/application-local.properties
./mvnw spring-boot:run
```

`backend/config/application-local.properties` (ignorado por git y nunca empaquetado en el jar):

```properties
gemini.api.key=...

# Opcional, para datos reales (los dos tienen plan gratuito)
futbol.provider=combinado
futbol.api.key=...
futbol.apifootball.key=...
```

Abre `http://localhost:8086/demo.html`. Todas las opciones, comentadas, están en [`application.properties`](backend/src/main/resources/application.properties).

### Agregarlo a un sitio

```html
<script src="https://tu-servidor.example/futbot.js"></script>
<script>
  FutBot.init({ color: '#0b7a3b', sugerencias: ['¿Quién va líder en La Liga?'] })
</script>
```

Agrega la dirección del sitio en `futbot.cors.origins`. El color del texto se adapta al que elijas.

## Pruebas

```bash
cd backend && ./mvnw verify     # 65 pruebas, sin claves ni internet
cd widget && npm test           # incluye: cada número de las respuestas grabadas está en los datos
```

Las pruebas de los proveedores usan un servidor HTTP falso con respuestas de la misma forma que las reales, incluidos los casos raros de la tabla de arriba.

## Límites

- El plan gratuito de API-Football cubre de 2022 a 2024 y permite 100 peticiones al día, 10 por minuto. Los goles, alineaciones y estadísticas de la temporada actual requieren un plan de pago.
- Las conversaciones y los topes se guardan en memoria: se pierden al reiniciar y no se comparten entre varios servidores.
- El bot todavía puede redactar algo mal. Por eso las consultas están a la vista.

## Datos

Football data provided by the Football-Data.org API. Detalle de partidos de API-Football. Es un proyecto personal, sin relación con ninguna liga o club.
