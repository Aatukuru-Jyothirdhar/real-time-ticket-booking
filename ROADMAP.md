# Build a real-time ticket booking system from scratch

**Your first goal is to prove that two people cannot both hold A1.** Your final goal is to turn that temporary hold into one durable booking, even when a request is retried or a browser goes offline.

This plan assumes roughly **6–8 hours a week for eight weeks**. Use the checkpoints to choose your pace. The [runnable starter](README.md) implements weeks 1–3 for one concert. Weeks 4–8 are exercises to build yourself. The payment sandbox is optional.

| Week | What you build | How you know it works |
| --- | --- | --- |
| [1](#week-1) | Java API and React map | The browser shows 50 seats and an accurate total. |
| [2](#week-2) | Five-minute holds | Two simultaneous requests produce one winner. |
| [3](#week-3) | Live updates | Another browser sees a hold and release without refreshing. |
| [4](#week-4) | PostgreSQL inventory | The server can restart without losing a hold. |
| [5](#week-5) | Accounts and multiple shows | The same seat can be sold independently for two shows. |
| [6](#week-6) | Booking, history and cancellation | Retrying a confirmation returns the same ticket. |
| [7](#week-7) | Failure handling and test payments | A delayed payment cannot take a reassigned seat. |
| [8](#week-8) | Deployment, tests and portfolio | A reviewer can run the project and reproduce your results. |

## Start here

**If you have one hour today**, run the [setup instructions](README.md#run-locally), try [the two-window demo](README.md#try-it-in-two-minutes), then open [SeatService.java](backend/src/main/java/dev/ticketing/SeatService.java). Find the line that rejects an unavailable seat. Predict what happens when A1 is available and A4 is already booked. Prove your answer with the request in week 2.

**If you want to write every line**, keep the cloned repository open as a reference. Create a separate empty folder for the rebuild, follow each numbered step and compare your implementation with the linked files only after attempting it. Do not generate a new project over the working starter.

**If you want to extend the starter**, finish the week 3 checks, then start at week 4 on a new branch. Keep the working demo on `main` while you experiment.

### Follow one request

```mermaid
sequenceDiagram
    participant A as Browser A
    participant API as Spring Boot
    participant S as Seat service
    participant B as Browser B
    B->>API: Open event stream
    A->>API: POST /hold for A1 and A2
    API->>S: Check group and record one expiry
    S-->>API: Updated snapshot
    API-->>A: 201 with mine=true
    API-->>B: seats-changed for show 1
    B->>API: GET /seats
    API-->>B: A1 and A2 held, mine=false
```

Three distinctions matter throughout this project.

- **Selected** belongs to one React screen. Other people can still request that seat.
- **Held** belongs to one server-side buyer for up to five minutes. Release and expiry return the seat to inventory.
- **Booked** means the server confirmed a purchase. The starter has nine fixed examples. You will implement the transition from held to booked in week 6.

<a id="week-1"></a>
## Week 1 · Build the first screen

### 1. Check your tools

Install a JDK 21, Node.js 24 LTS, Git and an editor. On Windows, open PowerShell in your development folder and check the following.

```powershell
java -version
javac -version
node --version
npm.cmd --version
git --version
```

Both Java commands should report 21. If `java` works but `javac` fails, install the development kit and check your PATH. On macOS or Linux use `npm` and `./mvnw` in place of `npm.cmd` and `.\mvnw.cmd`.

### 2. Generate the backend in the empty rebuild folder

1. Open [Spring Initializr](https://start.spring.io/). Choose Maven, Java, Spring Boot 4.2.x stable, JAR packaging and Java 21. This starter pins [its versions in pom.xml](backend/pom.xml).
2. Set group to `dev`, artifact to `ticketing` and package to `dev.ticketing`. Add **Spring Web** and **Validation**. Generate the ZIP.
3. Extract the project so `backend/pom.xml`, `backend/mvnw.cmd` and `backend/.mvn/` sit together. Open the Maven project in your editor.
4. Add `server.address=127.0.0.1` to `backend/src/main/resources/application.properties`. Put every Java class below in `backend/src/main/java/dev/ticketing/`.
5. Start with a tiny `SeatController.java` to verify the HTTP path.

```java
package dev.ticketing;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SeatController {
    @GetMapping("/api/shows/1/seats")
    Map<String, Object> seats() {
        return Map.of("showId", 1, "serverTime", System.currentTimeMillis(),
                      "seats", java.util.List.of());
    }
}
```

Run `.\mvnw.cmd spring-boot:run` from `backend`. In a second terminal, run `Invoke-RestMethod http://127.0.0.1:8080/api/shows/1/seats`. You should see show 1 and an empty list. Restart Spring after Java edits. [Spring's REST guide](https://spring.io/guides/gs/rest-service/) explains the controller annotations.

### 3. Return a complete seat map

Create `SeatService.java` with `@Service` and inject it into the controller through its constructor. Replace the temporary map with Java records for `Seat` and `Snapshot`. Use an enum for `AVAILABLE`, `HELD` and `BOOKED`.

1. Loop through rows A–E and seat numbers 1–10. Use a `LinkedHashMap` to preserve insertion order so A10 follows A9.
2. Store prices as integer cents. Use 8500 for A/B, 6500 for C/D and 4500 for E. Set A4, A5, B2, B8, C6, C7, C8, D3 and E9 to booked.
3. Return the server’s current time and a list of 50 seats. Each seat has the shape below. Set `Cache-Control: no-store` because ownership will vary by browser session.
4. Verify the API before starting React. See [the service](backend/src/main/java/dev/ticketing/SeatService.java) and [the controller](backend/src/main/java/dev/ticketing/SeatController.java) when you need a reference.

```json
{"id":"A1","priceCents":8500,"status":"AVAILABLE","mine":false,"expiresAt":null}
```

```powershell
$map = Invoke-RestMethod http://127.0.0.1:8080/api/shows/1/seats
$map.seats.Count
$map.seats | Group-Object status | Select-Object Name, Count
```

**Expected** — 50 total, 41 available and 9 booked.

### 4. Create the React client

In the empty rebuild project's root, alongside `backend`, run the following. For an existing clone, use `npm.cmd ci` in `frontend` and skip scaffolding.

```powershell
npm.cmd create vite@latest frontend -- --template react-ts
cd frontend
npm.cmd install
npm.cmd install lucide-react @fontsource-variable/dm-sans @fontsource-variable/fraunces
```

1. Configure the `server` block in [vite.config.ts](frontend/vite.config.ts) with host `127.0.0.1`, port `5173` and `proxy: { '/api': 'http://127.0.0.1:8080' }`. The browser can now use relative paths for both HTTP and the event stream.
2. Define `Seat` and `Snapshot` types in [useShow.ts](frontend/src/useShow.ts). Fetch `/api/shows/1/seats` on mount, check `response.ok` and show a retry button on failure.
3. In [App.tsx](frontend/src/App.tsx), render one button per seat. Use its ID as the React key. Disable booked or held seats. Include seat ID, price and state in its accessible label. Use icons as well as color.
4. Store selected IDs in an array. Clicking an available seat toggles its ID. Limit selection to six, leave deselection enabled and derive the total from the current seat data. Divide by 100 only for display.
5. Run `npm.cmd run dev`. Compare the result with the [starter screenshot](docs/seat-picker.png). [React's guide](https://react.dev/learn/build-a-react-app-from-scratch) explains the Vite setup.

**Checkpoint** — A1 + C1 + E1 costs $195. Deselecting C1 leaves $130. A4 is disabled. Keyboard navigation reaches each available seat. Toggling seats sends no POST requests.

**First independent change** — Add a **Clear selection** button that resets local choices. Hide it while a hold is active. Confirm that clearing selections in one browser has no effect on the other.

<a id="week-2"></a>
## Week 2 · Stop double booking

### 5. Give each browser a temporary identity

Accept an `HttpSession` in each seat controller method and use `session.getId()` inside the backend. The client sends the session cookie automatically through the Vite proxy. Keep the session ID out of JSON, URLs and events. Copy the cookie settings from [application.properties](backend/src/main/resources/application.properties).

Add a `Clock.systemUTC()` bean and `@EnableScheduling` to [TicketingApplication.java](backend/src/main/java/dev/ticketing/TicketingApplication.java). Pass the clock to the service so tests can advance time without waiting five minutes.

### 6. Implement one atomic group hold

A race occurs when two requests both read “available” before either writes. In the starter, one Spring service instance owns the inventory. Protect **every read and write** of its mutable holds map with the same monitor, including expiry. The `synchronized` methods in [SeatService](backend/src/main/java/dev/ticketing/SeatService.java) demonstrate this for a single process.

For `POST /api/shows/1/hold`, accept a list of IDs in JSON. Inside the protected method, perform these steps in order.

1. Reject null, missing, empty, duplicate, unknown or more than six IDs with `400`.
2. Read the clock once and remove holds where `expiresAt <= now`.
3. If the session already owns a group, return `409`. If **any** requested seat is booked or held, return `409` before writing anything.
4. Create one hold with owner and `now + 300_000` milliseconds. Assign it to every requested seat.
5. Signal a change. Return `201` with a new snapshot. Set `mine` relative to the requesting session. Use a generic error message and keep other buyers' identities private.

For `DELETE /api/shows/1/hold`, clear only this session's holds and return a fresh snapshot. Repeated calls are safe. Run a scheduled sweep every second to refresh idle screens. Keep the expiry check inside the hold method too, so a delayed sweep cannot block a valid request.

**Exercise** — Inspect a rejected group in PowerShell with Spring running. Start from a fresh map.

```powershell
$api = 'http://127.0.0.1:8080/api/shows/1'
$before = Invoke-RestMethod "$api/seats" -SessionVariable buyer
try {
  Invoke-RestMethod "$api/hold" -Method Post -WebSession $buyer -ContentType 'application/json' -Body '{"seatIds":["A1","A4"]}'
} catch {
  [int]$_.Exception.Response.StatusCode
}
$after = Invoke-RestMethod "$api/seats" -WebSession $buyer
$after.seats | Where-Object id -eq A1
```

Expect `409` and `A1 = AVAILABLE`. If A1 is held, the implementation wrote part of the group too early.

### 7. Connect the hold button and prove the rule

1. Post only the selected seat IDs. Never accept a client-calculated price or a buyer ID as authoritative.
2. Disable the action while a request is pending. After a success, clear the local selection and render the seats with `mine=true`. A refresh should restore the hold.
3. Show the remaining duration from `expiresAt - serverTime`. Recalculate against a local deadline on each tick. At zero, fetch fresh state. The server decides whether a hold is valid.
4. On `409`, explain that availability changed and fetch the map again. On a network timeout, check the server before letting the buyer retry.
5. Read [SeatServiceTest](backend/src/test/java/dev/ticketing/SeatServiceTest.java). The barrier starts two threads together. The fake clock checks 299,999 ms and 300,000 ms precisely.
6. Run `.\mvnw.cmd test` in `backend` and `node scripts/race.mjs` from the root with Spring running. The [race script](scripts/race.mjs) uses two independent session cookies and releases its test holds afterward.

**Checkpoint** — The race prints `201 409` or `409 201`. A second buyer cannot release the winner's seats. A concurrent request for A1 and A2 leaves A2 free if A1 has already gone.

<a id="week-3"></a>
## Week 3 · Keep browsers in sync

### 8. Broadcast changes from Spring

HTTP already handles commands from the browser. [Server-sent events](https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events/Using_server-sent_events) provide the return channel for notifications. Start with one stream per open map.

1. In [SeatEvents.java](backend/src/main/java/dev/ticketing/SeatEvents.java), keep a thread-safe set of Spring `SseEmitter` objects. Return a new emitter from `GET /api/shows/1/events` with `text/event-stream`.
2. Send a `ready` event immediately. Remove the emitter on timeout, completion, send failure or error. Send a comment heartbeat every 15 seconds.
3. On hold, release or expiry, flag a pending change. The starter groups changes in a 150 ms interval and sends a `seats-changed` event with the show ID. Keep network calls outside the seat lock.
4. Run `curl.exe -N http://127.0.0.1:8080/api/shows/1/events` on Windows, or `curl -N` with the same URL on macOS/Linux. Hold a seat from React. You should see `ready` and then `seats-changed`. Stop the stream with Ctrl+C.

### 9. Reconcile the client

In a React effect, open `new EventSource('/api/shows/1/events')`. Fetch a current snapshot on connection, reconnection and each named change. The minimal structure is below. Compare with [useShow.ts](frontend/src/useShow.ts) for error handling, request ordering and retry behavior.

```tsx
useEffect(() => {
  const stream = new EventSource('/api/shows/1/events')
  stream.onopen = refresh
  stream.addEventListener('seats-changed', refresh)
  const fallback = window.setInterval(refresh, 15_000)
  return () => {
    stream.close()
    window.clearInterval(fallback)
  }
}, [refresh])
```

Keep `refresh` stable with `useCallback`. Ignore responses that arrive after a newer read or write. Remove selected IDs that became unavailable and explain the change. Close the old stream when leaving the page or switching shows.

**Checkpoint** — Select A1 in both windows. Hold it in the first. The second window removes the selection and shows a lock. Disconnect the second browser with its developer tools, release from the first, then reconnect. The second window must recover without a manual reload.

**Starter complete.** You now have the behavior in this repository. The remaining steps change its architecture. Work on a separate branch.

```sh
git switch -c feature/postgres-inventory
```

<a id="week-4"></a>
## Week 4 · Move seat ownership into PostgreSQL

### 10. Create a database and migrate the schema

Two Java processes each have their own lock. If both accept requests, the database must coordinate them. Keep React and the public API stable during this change.

1. Install [PostgreSQL](https://www.postgresql.org/download/) locally. Create a development role `ticket_app` with a password and a new database `ticketing_dev` owned by that role. Use pgAdmin or run `createuser --pwprompt ticket_app` and `createdb --owner=ticket_app ticketing_dev` as a local database administrator.
2. In `backend/pom.xml`, add these dependencies inside `<dependencies>`. The Spring Boot parent supplies compatible versions.

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-jdbc</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-flyway</artifactId>
</dependency>
<dependency>
  <groupId>org.flywaydb</groupId>
  <artifactId>flyway-database-postgresql</artifactId>
</dependency>
<dependency>
  <groupId>org.postgresql</groupId>
  <artifactId>postgresql</artifactId>
  <scope>runtime</scope>
</dependency>
```

3. Set these environment variables in the terminal where you start the backend. In PowerShell 7 the last line prompts for your local database password. Keep these values out of Git.

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/ticketing_dev'
$env:SPRING_DATASOURCE_USERNAME = 'ticket_app'
$env:SPRING_DATASOURCE_PASSWORD = Read-Host 'Development database password' -MaskInput
```

4. Open [seat-inventory.sql](docs/seat-inventory.sql). Copy the part above `-- SAMPLE DATA` to `backend/src/main/resources/db/migration/V1__inventory.sql`. For this local exercise, copy the sample data section to `V2__demo_show.sql` beside it. Use a separate demo migration location before deploying to any environment that should have an empty catalog.
5. Start Spring and look for successful [Flyway migrations](https://docs.spring.io/spring-boot/how-to/data-initialization.html). Let Flyway apply both files to a new database. If you ran the example SQL manually, use a fresh database for Flyway. Add new migrations for later changes instead of editing applied ones.
6. In pgAdmin's query tool for `ticketing_dev` run the following. Expect **50, 9, 41** on a fresh seed.

```sql
SELECT count(*) AS total,
       count(booking_id) AS booked,
       count(*) FILTER (WHERE booking_id IS NULL AND hold_id IS NULL) AS free
FROM show_seats
WHERE show_id = 1;
```

### 11. Replace the maps with a repository

Create `SeatRepository.java` with `@Repository` and inject Spring's `NamedParameterJdbcTemplate`. Keep transaction boundaries in `SeatService`. Read the schema one table at a time.

| Table | Responsibility |
| --- | --- |
| `shows` | Title, venue, start instant, local time zone and currency |
| `buyers` | Stable, server-assigned identity. Store a guest UUID in the session until week 5. |
| `show_seats` | One current inventory row per `(show_id, seat_id)`, including its price |
| `holds` | Buyer, show and one expiration instant for an entire group |
| `hold_items` | Original group membership and quoted prices, retained after release |
| `bookings` | One confirmation per hold, plus cancellation history |

First replace the map read. Join `show_seats` to `holds` with a left join. A booking wins. Otherwise a linked, unexpired hold means `HELD`. All other rows are available. Calculate `mine` for the current buyer only. Order by the letter and **numeric** seat number. Keep Java's response in epoch milliseconds to preserve the existing TypeScript contract.

### 12. Make a hold safe across processes

Implement `public hold(...)` on a Spring-managed service with `@Transactional`, called through the controller. Use a runtime exception for a conflict so the transaction rolls back.

1. Validate one to six distinct IDs for a single show. Obtain the buyer from the server session. Create their buyer row if necessary.
2. Lock the buyer row first with `SELECT id FROM buyers WHERE id = :buyer FOR UPDATE`. This serializes simultaneous attempts by the same person to create two separate groups. Lock the requested inventory rows next. Bind parameters through the JDBC template.

```sql
SELECT seat_id, price_cents, hold_id, booking_id
FROM show_seats
WHERE show_id = :showId AND seat_id IN (:ids)
ORDER BY seat_id
FOR UPDATE;
```

3. Verify the row count. Read `SELECT clock_timestamp()` **after** waiting for locks and use that instant throughout the decision. Look up the referenced hold expiries. Check whether the buyer already owns a live group on this show by joining current inventory to holds.
4. Reject the whole group if a row is booked, missing or held by a live group. An expired hold can be replaced immediately. For success, generate a UUID, insert one hold with a five-minute expiry, insert its quoted items and update all target seats. Verify the affected count.
5. Commit promptly. Keep countdowns and external calls outside the transaction. Use [Spring's after-commit listener](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html) to trigger the existing SSE notification after a successful write.
6. Apply the same buyer-first, sorted-seat lock order to release and confirmation. A cleanup job must check that the **current hold ID still matches** the expired group before clearing a row. A delayed cleanup must leave a replacement hold intact.

Read [PostgreSQL's row-lock guide](https://www.postgresql.org/docs/current/explicit-locking.html) and [clock functions](https://www.postgresql.org/docs/current/functions-datetime.html). A transaction's start time can be stale after waiting for another buyer.

**Checkpoint** — Run integration tests against real PostgreSQL with independent connections. Request A1+A2 and A2+A3 together. Exactly one group succeeds and the losing group's extra seat is free. Restart Spring while a hold is active. Another buyer still sees it as held. A guest may lose access after a restart if the HTTP session lived only in memory. Week 5 addresses ownership through sign-in.

**CI change** — Add a PostgreSQL service container to the workflow or use Testcontainers for integration tests. Supply isolated test settings for the CI server too. Keep the original in-memory tests for fast feedback while migrating the service.

<a id="week-5"></a>
## Week 5 · Add sign-in and multiple shows

### 13. Attach holds to an account

1. Add `spring-boot-starter-security` and its test starter. For your first iteration create two local demo users from environment configuration. Use a Spring `PasswordEncoder`. Later add an `accounts` table with unique email, password hash and a unique foreign key to `buyers.id`.
2. Allow public show listings and seat maps. Require a signed-in buyer for holds, checkout, history and cancellation. Use the authenticated principal to find the buyer on the server. Require a staff role for show administration.
3. Start with Spring's session login. Keep [CSRF protection](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) enabled for browser writes. Expose a same-origin `GET /api/csrf` that returns the current token and header name. Send that header on POST and DELETE. Refresh the token after login and logout. Proxy the login routes in Vite too.
4. Update the race script to sign in two separate test accounts and fetch each one's CSRF token. Use CI-only test credentials. Test unauthenticated, wrong-owner and successful requests separately.

**Checkpoint** — Sign in as the same account from a second browser and restore its hold. A different signed-in account cannot release it or read the first person's history.

### 14. Add a show catalog

Create `GET /api/shows`, `GET /api/shows/{id}` and a staff-only show creation form. Save each show and its complete set of inventory rows in one transaction. Replace the hardcoded `1` in the controller, client hook and event registry with a validated show ID. Return `404` for an unknown show.

In React, add a show list, detail page and seat map. Display the stored instant using the venue's time zone. On navigation, clear selections, unsubscribe from the old show and ignore late responses. Add a second performance with the same A1 label.

**Checkpoint** — Hold A1 at the first performance. The second performance's A1 remains available. A buyer cannot call the staff endpoint by manually changing the URL.

<a id="week-6"></a>
## Week 6 · Turn a hold into a booking

### 15. Build simulated checkout first

Keep the first checkout entirely local. Give the buyer a review page that shows the show, seats, expiry and amount. Add **Confirm demo booking** and **Simulate decline**. Never ask for real card information.

Return the active hold UUID only to its owner, for example as `myHoldId` in the snapshot. Send that ID to the server on confirmation. A UUID identifies a record. Every operation still checks its owner.

| Proposed route | Expected result |
| --- | --- |
| `POST /api/holds/{holdId}/confirm` | `201` for a new demo booking, `200` and the same booking on retry |
| `GET /api/me/bookings` | Only the signed-in buyer's bookings, newest first |
| `GET /api/bookings/{bookingId}` | A receipt with seats, show and paid total, visible to its owner |
| `POST /api/bookings/{bookingId}/cancel` | The owner's cancellation result, safe to repeat |

Implement `BookingService.confirm` within one short database transaction.

1. Lock the authenticated buyer and verify that the requested hold belongs to them. If a booking for this hold already exists, return that record, including any cancelled state. This prevents duplicate tickets after a lost response.
2. Read the original group from `hold_items`. Lock **all** of its `show_seats` rows in the established order. Verify count, show, matching hold ID, absence of a booking, expiry against current database time and a future show start.
3. Sum the quoted item prices on the server. Simulated decline creates no booking. On success insert one `bookings` row. The unique constraint on `hold_id` is a final defense against duplicate confirmation.
4. Update each matching seat in one statement to set `hold_id = NULL` and `booking_id = :bookingId`. Roll back if the affected count differs from the original group size. Notify browsers after commit.
5. Return a receipt. If the hold expired, return `409`, refresh availability and let the person select again.

### 16. Support cancellation and booking history

Define a simple rule for the demo, such as cancellation allowed until the show starts. Explain it on the receipt. In a transaction, check ownership and the deadline, lock the original seat group, mark `cancelled_at` once, and free only seats still pointing at this booking ID. Keep the original item prices and receipt in history.

**Checkpoint** — Submit a confirmation twice, cancel it, then book those seats as another buyer. Replay the first cancellation. There must be one original receipt and the second buyer's booking must survive. Add this as an automated integration test.

<a id="week-7"></a>
## Week 7 · Test failure cases and optionally add a payment sandbox

### 17. Simulate failures before connecting a provider

Use a fake payment adapter that can report success, decline, timeout and late success. Add integration tests for the table below. A payment sandbox is optional for a portfolio demo.

| Scenario | Required behavior |
| --- | --- |
| The browser loses the confirmation response | Retrying returns the existing receipt. |
| A seat expires during checkout | Recheck the entire group before confirmation. |
| A scheduled expiry runs late | A newer hold survives. |
| A transaction rolls back | No success notification is emitted. |
| The same success event arrives twice | One booking and one payment record exist. |
| Payment succeeds after reassignment | The current buyer keeps the seat. Record a refund or review task. |
| The event stream goes offline | Reconnecting restores the authoritative map. |

### 18. Optional Stripe test-mode extension

1. Put a `PaymentGateway` interface between checkout and the provider. Keep the fake implementation for tests. In sandbox mode, replace direct demo confirmation with a server-created checkout attempt. Disable the demo success route in that mode.
2. Store the buyer, hold ID, quoted amount, currency, provider reference and payment state. Use a stable idempotency key when creating or retrying an attempt. Create the provider session **outside** the inventory transaction. Keep secret keys on the server.
3. Use a hosted test checkout page. Let the browser return to a **Checking payment** screen that reads the booking status. A redirect alone cannot confirm a ticket.
4. In the [webhook handler](https://docs.stripe.com/webhooks), verify the provider signature against the raw request body, record the unique event ID and process it idempotently. Match the provider's paid state, amount, currency and stored reference. Limit any CSRF exception to this verified provider endpoint.
5. Call the same transactional confirmation logic from week 6. Handle provider retries and delayed success. If the seat has gone, record a durable refund or review task and perform external calls after commit. Reconcile failed refunds separately. Read [Stripe's checkout fulfillment guide](https://docs.stripe.com/checkout/fulfillment).
6. Test duplicate callbacks, mismatched amounts, an expired group and a simulated cancellation refund. Keep the demo in test mode.

**Checkpoint** — Manually opening a success URL produces no ticket. Replaying a valid test event produces exactly one receipt. A late success never overwrites another booking.

<a id="week-8"></a>
## Week 8 · Prepare a portfolio demo

### 19. Automate checks and measure behavior

- **Java** — Keep the [service tests](backend/src/test/java/dev/ticketing/SeatServiceTest.java) and [controller tests](backend/src/test/java/dev/ticketing/SeatControllerTest.java). Add PostgreSQL integration tests for overlapping groups, exactly-at-expiry requests, retries and cancellation.
- **React** — Add Vitest and React Testing Library. Test keyboard selection, the six-seat limit, totals, pending buttons, a stale selection and cleanup after switching shows.
- **Browser** — Use two independent Playwright contexts for two buyers. Verify map updates, refresh, sign-in and checkout. Repeat at a phone width.
- **Performance** — Against your own local test instance, release 20 independent sessions to request one free seat. Capture successful holds, conflicts, errors and the 95th percentile response time. Use a clean fixture for each run. Report the environment and actual measurements.
- **CI** — Extend [the included workflow](.github/workflows/check.yml) with the new test commands. Require the workflow to pass before merging your feature branches.

### 20. Package and deploy a demo

1. Build `frontend/dist` with `npm ci` and `npm run build`. Build the backend with `./mvnw verify` or `.\mvnw.cmd verify`. Use separate build stages if you create a Docker image.
2. Serve the React bundle and reverse-proxy `/api` through the same HTTPS origin. Forward login routes and support browser refreshes on client routes. Disable buffering for SSE and set the proxy read timeout above the heartbeat interval.
3. Start with one Spring instance and PostgreSQL. Keep the local starter bound to loopback. For a container, set `SERVER_ADDRESS=0.0.0.0` only in the deployment environment behind the proxy. Supply database credentials and test secrets via the hosting platform. Use secure session cookies and a restricted database role.
4. Run migrations once per deployment and take a database backup before changing existing data. Monitor error counts, conflicts, active streams and confirmation failures. Avoid personal data and session IDs in logs.
5. Repeat the two-browser demo over HTTPS. Test a backend restart and confirm that a signed-in buyer can retrieve their receipt after signing in again.
6. **Optional scaling exercise** — When running a second API instance, share session state and relay committed change notifications to both instances through a broker such as Redis Pub/Sub. Keep inventory decisions in PostgreSQL. A missed notification should recover on the next snapshot.

### 21. Publish your evidence

Make each milestone a small pull request with a reproduction case, implementation summary and test result. For example, from the repository root on the week 4 branch, review the changes before committing.

```sh
git status
git add backend/src backend/pom.xml
git diff --cached
git commit -m "Persist seat holds and serialize competing buyers in PostgreSQL"
git push -u origin feature/postgres-inventory
```

Record a 60–90 second video showing two buyers racing, an expiry or release, and one confirmed receipt. Link the video, diagram, setup steps, test results and limitations from the README. Document one bug you found and the test you added to keep it fixed.

**What to explain in an interview**

1. Why can both browsers select A1 while only one can hold it?
2. What could happen if you perform the availability check outside the lock?
3. Why does a Java lock stop working across two server instances?
4. How do you distinguish a retried confirmation from a new purchase?
5. What happens when a payment succeeds after the seat changes hands?

**Finish line** — A reviewer can clone the project, run the tests, reproduce the seat race and see one durable booking after a retry. Describe only the features you have implemented and can demonstrate. Keep the starter's limitations visible until each one is resolved.
