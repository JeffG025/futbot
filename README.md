# FutBot

**A football chatbot that shows where its numbers came from.** It's a widget you add to any website with two script tags. Ask it about results, tables, scorers or line-ups, in English or Spanish. The model decides which data to look up, the backend fetches it, and every answer lists the lookups behind it.

[Español](README.es.md)

![The demo: the bot's answer next to the data it received](docs/capturas/demo.jpg)

- **Demo**, with answers recorded from the real bot: [jeffg025.github.io/futbot](https://jeffg025.github.io/futbot/)

---

## The problem

Ask a language model who won last weekend and it will give you a score. It may even be right. In football, where people know the results, one invented score is enough to lose their trust.

FutBot tells the model not to answer from memory. It gets 15 tools (tables, matchdays, goals, line-ups, transfers and so on), and the real result comes back to it before it writes. If the data isn't available, it says so.

## How it works

```
your site                     backend (Spring Boot)                        outside
┌──────────────┐  question   ┌───────────────────────────┐   tools   ┌──────────────────┐
│ widget       │ ──────────> │ chat loop (max. 5 turns,  │ <───────> │ Gemini           │
│ (Shadow DOM) │ <────────── │ 8 lookups per question)   │           ├──────────────────┤
└──────────────┘  answer +   │ rate limits, cache        │ <───────> │ football-data.org│
                  lookups    └───────────────────────────┘   data    │ API-Football     │
                                                                     └──────────────────┘
```

- **Backend:** Java 21, Spring Boot 4. No AI framework: the tool loop is about 100 lines you can read.
- **Two data sources behind one interface.** football-data.org has the current season; API-Football has Liga MX, MLS and match details for 2022 to 2024. A combined provider picks one per question.
- **Widget:** written in React and bundled with Preact, 12 KB gzipped. It lives in a Shadow DOM, so the site's CSS and its own don't mix.

<p align="center"><img src="docs/capturas/movil.jpg" width="280" alt="The widget on a phone"></p>

## What real data broke

The first version worked in demos and failed on real questions. These are the ones that taught me the most:

| What happened | Fix |
|---|---|
| "Matchday 10 of Liga MX" mixed two tournaments, because Mexico plays an Apertura and a Clausura each season with the same matchday numbers | Separate codes for each, and the bot asks when two matches fit |
| "Round of 16" counted as matchday 16 | Only a round ending in " - N" is a matchday |
| Missed penalties and shoot-outs were listed as goals | Filtered by event type |
| "Manchester City" could match Manchester United | Name matching that knows nicknames and accents, and reports ties instead of guessing |
| English questions got Spanish answers, and the first fix flipped the problem | The language rule is written in both languages, and I checked it with 10 real questions |
| One failed request left the conversation broken for good | Each turn works on a copy of the history and saves it only if it finishes |

## Security and cost

The keys stay on the server. The endpoint is public by nature, so it's built to be abused:

- Limits per IP (minute and day) and a daily total, so many IPs can't drain the quota either.
- `X-Forwarded-For` is ignored unless you say how many proxies you have; otherwise anyone could fake a new IP on each request.
- Only the sites you list can use the widget from a browser (CORS).
- Messages up to 500 characters, up to 8 lookups per question, and conversations that expire after 30 minutes.
- The widget builds text nodes from the model's answer and never inserts HTML.
- Provider errors are logged, and the visitor gets a plain message with no internal details.

## Try it

You need Java 21 and Node 24. A free [Gemini key](https://aistudio.google.com/apikey) is enough to start: without football keys it uses sample data for La Liga.

```bash
cd widget
npm ci
npm run demo          # builds the widget and copies it to the backend

cd ../backend
mkdir config          # put your keys in config/application-local.properties
./mvnw spring-boot:run
```

`backend/config/application-local.properties` (ignored by git, and never packed into the jar):

```properties
gemini.api.key=...

# Optional, for real data (both have free plans)
futbol.provider=combinado
futbol.api.key=...
futbol.apifootball.key=...
```

Open `http://localhost:8086/demo.html`. All the settings, with comments, are in [`application.properties`](backend/src/main/resources/application.properties).

### Adding it to a site

```html
<script src="https://your-server.example/futbot.js"></script>
<script>
  FutBot.init({ idioma: 'en', color: '#0b7a3b', sugerencias: ['Who is leading La Liga?'] })
</script>
```

Add the site's address to `futbot.cors.origins`. The text color adapts to the color you choose.

## Tests

```bash
cd backend && ./mvnw verify     # 65 tests, no keys or network needed
cd widget && npm test           # includes: every number in the recorded answers is in the data
```

The provider tests use a fake HTTP server with responses shaped like the real ones, including the odd cases in the table above.

## Limits

- API-Football's free plan covers 2022 to 2024 and allows 100 requests a day, 10 per minute. Goals, line-ups and stats for the current season need a paid plan.
- Conversations and limits are kept in memory: they reset on restart and don't work across several servers.
- The bot can still phrase something badly. That's why the lookups are visible.

## Data

Football data provided by the Football-Data.org API. Match details from API-Football. This is a personal project, not affiliated with any league or club.
