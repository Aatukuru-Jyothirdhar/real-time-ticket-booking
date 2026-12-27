# Cadence · Real-time ticket booking

Pick seats for a fictional jazz concert in one window and watch them become unavailable in another. This starter shows how **Java 21, Spring Boot, React and TypeScript** handle the hardest moment in a ticket sale — two people trying to hold the same seat.

**[Follow the step-by-step roadmap](ROADMAP.md)** · [Run the race test](scripts/race.mjs) · [Explore the future PostgreSQL schema](docs/seat-inventory.sql)

![The Cadence demo showing the concert seat map and order summary](docs/seat-picker.png)

## Run locally

Install a [JDK 21](https://adoptium.net/temurin/releases/?version=21), [Node.js 24 LTS](https://nodejs.org/en/download) or a compatible newer Node.js version, and [Git](https://git-scm.com/downloads). The Maven Wrapper is included. The first build downloads dependencies. No database, Docker account or API keys are needed.

```sh
git clone https://github.com/Aatukuru-Jyothirdhar/real-time-ticket-booking.git
cd real-time-ticket-booking
```

Open **two terminals in the repository root**. Keep both running.

| Terminal | Windows PowerShell | macOS or Linux |
| --- | --- | --- |
| 1. API | `cd backend` then `.\mvnw.cmd spring-boot:run` | `cd backend` then `./mvnw spring-boot:run` |
| 2. React | `cd frontend` then `npm.cmd ci` then `npm.cmd run dev` | `cd frontend` then `npm ci` then `npm run dev` |

Open **[http://127.0.0.1:5173](http://127.0.0.1:5173)**. The backend listens on port 8080. Use Ctrl+C in each terminal to stop.

## Try it in two minutes

1. Open the app in one regular window and one private window. Two ordinary tabs share a session.
2. Select **A1** and **A2** in the first window. The total is **$170**. The second window still shows both seats as available.
3. Click **Hold seats**. The first window displays a countdown. The second shows locks on those seats without a reload.
4. Refresh the first window. The hold survives. Click **Release seats** or wait five minutes. Both maps return to 41 available seats.
5. With A1 free, run `node scripts/race.mjs` from the repository root. Two new sessions compete for A1. Expect one `201` and one `409`, followed by a successful release.

## How it works

The browser asks Spring for a personalized snapshot. It sends the chosen IDs when the user clicks **Hold seats**. The server checks the entire group under one lock. Server-sent events (SSE) notify every open browser to refresh its own snapshot.

| API under `/api/shows/1` | Behavior |
| --- | --- |
| `GET /seats` | Returns 50 seats, prices in US cents, server time and session-specific ownership. |
| `POST /hold` | Send `{"seatIds":["A1","A2"]}` as JSON. Expect `201`, `400` for an invalid group or `409` for a conflict. |
| `DELETE /hold` | Releases the current session's group. Repeating the request is safe. |
| `GET /events` | Streams `ready` and `seats-changed` events containing only the show ID. |

**Scope.** This is a local learning project. One running Java process owns all temporary state. Restarting it resets the map, including the nine example bookings. There are no accounts, permanent reservations, charges or real tickets. Keep the starter on loopback. The [roadmap](ROADMAP.md) covers persistent booking, sign-in, test checkout and deployment.

## Verify changes

Run the following from the indicated folders. [GitHub Actions](.github/workflows/check.yml) runs these checks for pushes to `main` and pull requests.

| Folder | Command | What it checks |
| --- | --- | --- |
| `backend` | `.\mvnw.cmd verify` on Windows or `./mvnw verify` on macOS/Linux | Service rules, concurrency, time boundaries, HTTP responses and event format |
| `frontend` | `npm run build` after `npm ci` | TypeScript and production bundle |
| Repository root | `node scripts/race.mjs` with Spring running | Two real HTTP sessions competing for the same seat |

## Troubleshooting

- **Blank map or Offline.** Visit [the JSON endpoint](http://127.0.0.1:8080/api/shows/1/seats). If that fails, check terminal 1 for a port conflict or a missing JDK. Look for `Started TicketingApplication`.
- **Port 5173 already in use.** Stop your previous Vite process before starting again. If you change port 8080, update [Vite's proxy](frontend/vite.config.ts) and the race script together.
- **PowerShell blocks npm scripts.** Run `npm.cmd` instead of `npm`. No execution-policy changes are needed.
- **Both windows claim the same seats.** Use a normal and a private browser profile, and use `127.0.0.1` consistently. Avoid opening both windows in the same private session.
- **Events look delayed.** Check the `events` request in the browser's Network panel. It stays open. A 15-second refresh also repairs a missed notification.
