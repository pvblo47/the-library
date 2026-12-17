# Project Library: The Monolith

## Introduction

Project Library is a small library management system you run in your browser. It keeps track of the books in the
collection, the members who borrow them, and the loans and reservations that connect the two.

As a user you can:

- Browse the catalog of books and add new titles.
- Register members.
- Check out a book to a member and return it when they're done.
- Reserve a book and fulfill the reservation once a copy is available.
- See which loans are overdue and what late fees apply.

Everything runs in a single web app backed by a local SQLite database, so there is nothing else to install or configure:
start it and it's ready to use.

## Using the app

The browser UI is a single page with four tabs. Each tab has a small form at the top to create records, and a table
below that lists what already exists.

| Tab              | What you can do                                                                                                                                    |
|------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| **Books**        | Add a book (title, author, ISBN, number of copies) and see total vs. available copies.                                                             |
| **Members**      | Register a member (name, email).                                                                                                                   |
| **Loans**        | Check out a book to a member by their IDs; return a loan with its **Return** button. The table shows due date, return status, and any overdue fee. |
| **Reservations** | Reserve a book by member and book IDs; turn a reservation into a loan with **Fulfill**.                                                            |

The page is plain HTML + Bulma CSS + a single `app.js`. It calls the same REST endpoints documented below and re-renders
the tables after each action, so there is no build step for the frontend.

## Stack

- **Backend**: [Javalin](https://javalin.io) 7 (Jetty 12)
- **Database**: SQLite (via `org.xerial:sqlite-jdbc`)
- **ORM**: [ORMLite](https://ormlite.com) 6.1
- **JSON**: [Jackson](https://github.com/FasterXML/jackson-databind)
- **Frontend**: [Bulma](https://bulma.io) CSS (CDN) + vanilla JavaScript
- **Build**: Gradle (`application` plugin)

## Architecture

A classic **monolith** with a layered structure. Requests flow one-way down the stack:

```
controller ──▶ service ──▶ DAO interfaces ◀── ORMLite adapters ──▶ model
```

| Layer      | Package         | Responsibility                                         |
|------------|-----------------|--------------------------------------------------------|
| Controller | `...controller` | HTTP routes, JSON (de)serialization, status codes      |
| Service    | `...service`    | Business rules (checkout, returns, fees, reservations) |
| DAO        | `...dao`        | CRUD interfaces plus ORMLite adapter implementations                  |
| Model      | `...model`      | Domain entities mapped to SQLite tables                |
| Database   | `...db`         | Connection source, table creation, seed data           |

Wiring is done manually in `App.main`: DAOs → services → controllers, then each controller registers its own routes on a
shared `Javalin` instance. Static files in `src/main/resources/public` are served at `/`. A class diagram lives in
`docs/class-diagram.puml`.

## Project structure

```
src/main/java/cl/ucn/disc/arqsist/library/
├── App.java                      # entry point & manual DI wiring
├── controller/                   # Javalin route handlers
├── service/                      # business logic
├── dao/                          # DAO interfaces, BaseDao<T>, ORMLite adapters
├── db/Database.java              # connection, tables, seeding
└── model/                        # Book, Member, Loan, Reservation
src/main/resources/public/        # static frontend (index.html, app.js)
src/test/java/...                 # JUnit 6 tests
docs/class-diagram.puml           # PlantUML class diagram
```

## Domain

- **Book** — `title`, `author`, `isbn`, `totalCopies`, `availableCopies`.
- **Member** — `name`, `email`.
- **Loan** — links a member to a book with `loanDate`, `dueDate`, `returnDate`, `returned`, `overdueFee`.
- **Reservation** — links a member to a book with `reservedAt`, `fulfilled`.

### Business rules:

- Checkout decrements `availableCopies` and sets a due date.
- Returning a loan increments `availableCopies`; overdue returns accrue a fee of 1.0 per day past due.
- A reservation can later be *fulfilled*, turning it into a loan.

## Run

```bash
./gradlew run
```

Then open http://localhost:7070

The SQLite database file `database.db` is created in the project directory on first run and seeded with a few books
and members.

## REST API

| Method | Path                         | Description                                     |
|--------|------------------------------|-------------------------------------------------|
| GET    | `/books?page=1&size=20`      | List a page of books in ascending ID order       |
| POST   | `/books`                     | Add a book `{title, author, isbn, totalCopies}` |
| GET    | `/books/{id}`                | Get one book                                    |
| GET    | `/members`                   | List all members                                |
| POST   | `/members`                   | Register a member `{name, email}`               |
| GET    | `/loans`                     | List all loans                                  |
| POST   | `/loans`                     | Checkout `?memberId=&bookId=`                   |
| POST   | `/loans/{id}/return`         | Return a loan                                   |
| GET    | `/loans/overdue`             | List overdue loans                              |
| GET    | `/reservations`              | List all reservations                           |
| POST   | `/reservations`              | Reserve `?memberId=&bookId=`                    |
| POST   | `/reservations/{id}/fulfill` | Fulfill a reservation                           |

### Notes & examples

All responses are JSON. `POST` bodies are JSON; loan/reservation creation passes the IDs as query parameters instead of
a body.

Add a book:

```bash
curl -X POST http://localhost:7070/books \
  -H "Content-Type: application/json" \
  -d '{"title":"Clean Architecture","author":"Robert C. Martin","isbn":"9780134494166","totalCopies":2}'
```

Check out book `1` to member `1`:

```bash
curl -X POST "http://localhost:7070/loans?memberId=1&bookId=1"
```

Return loan `1`:

```bash
curl -X POST http://localhost:7070/loans/1/return
```

List overdue loans:

```bash
curl http://localhost:7070/loans/overdue
```

Reserve and then fulfill a reservation:

```bash
curl -X POST "http://localhost:7070/reservations?memberId=1&bookId=1"
curl -X POST http://localhost:7070/reservations/1/fulfill
```

## gRPC API

The member module is also a gRPC service. The contract is `src/main/proto/member.proto`. By default, the server binds to
`127.0.0.1:50051` at startup. The browser keeps using REST. `MemberClientApp` is an example gRPC client.

| RPC              | Request                 | Reply              |
|------------------|-------------------------|--------------------|
| `RegisterMember` | `RegisterMemberRequest` | `MemberMessage`    |
| `ListMembers`    | `ListMembersRequest`    | `ListMembersReply` |
| `GetMember`      | `GetMemberRequest`      | `MemberMessage`    |
| `SearchMembers`  | `SearchMembersRequest`  | `ListMembersReply` |

`SearchMembers` matches a literal name fragment, ignores ASCII letter case, and trims surrounding whitespace.
Results are ordered by member ID ascending. The characters `%` and `_` are literal characters.
A query with no matches returns an empty list. An empty or whitespace-only query returns `INVALID_ARGUMENT`.

A missing member gives the gRPC status `NOT_FOUND`. The server uses plaintext without TLS or authentication.
The default loopback address accepts connections from the local host only.

Start the app with `./gradlew run`. Then run the client in a second terminal:

```bash
./gradlew runClient
./gradlew runClient --args="1 2"
```

## Docker

### Start the application

From the project root, build the image and start the server in the background.

```bash
docker compose up -d --build
```

Open [http://localhost:7070](http://localhost:7070) in your browser.
To see the server logs, run this command.

```bash
docker compose logs library
```

### Run the gRPC client

The `member-client` service belongs to the `tools` profile.
It does not start automatically.
Run the client to list all members.

```bash
docker compose run --rm member-client
```

To list all members and then show members 1 and 2 again, supply their IDs.

```bash
docker compose run --rm member-client 1 2
```

### Stop the application and manage data

SQLite stores the database at `/data/database.db` in the server container.
Compose mounts the named volume `library-data` at `/data`.
Stop the application and keep the volume for the next start.

```bash
docker compose down
```

**Warning:** `docker compose down -v` deletes the volume and its database.
Use this command only to discard all stored data.

### Environment variables

| Variable | Application default | Docker Compose value |
| --- | --- | --- |
| `DB_PATH` | `database.db` | `/data/database.db` |
| `GRPC_BIND_HOST` | `127.0.0.1` | `0.0.0.0` |
| `GRPC_TARGET_HOST` | `127.0.0.1` | `library` |

For compatibility with Stage 4, the server reads the JDBC URL from `DB_URL` only when `DB_PATH` is unset.
The Docker image sets `DB_PATH`, so it takes precedence over `DB_URL`.

### Image size

During B2, `docker image ls library:stage5` reported 489 MB of disk usage on Docker Engine 29.4.3.
This total includes 142 MB of compressed content and approximately 347 MB of uncompressed layers.
The image exceeds the 400 MB limit, so acceptance case 12 remains unmet.

### gRPC security

The server listens on `0.0.0.0:50051` inside the container.
The client connects to `library:50051` on the Compose network.
The gRPC service has no TLS or authentication.
To prevent direct access from remote hosts, Compose publishes the port only on the host loopback address, `127.0.0.1:50051`.

## Performance

`GET /books` returns `items`, `page`, `size`, and `total`. The defaults are page 1 and 20 books per page.
Requests accept page sizes from 1 to 100. Invalid numbers or ranges return HTTP 400. A page past the end returns
an empty `items` array and the full catalog `total`. The browser displays the first 100 books and shows the full
catalog count.

The benchmark setup, workload, and baseline results are in the [REST API performance report](docs/benchmark-stage-4.md).

## Build & tests

```bash
./gradlew test
./gradlew check
```

`check` also runs JaCoCo verification. The classes introduced by DAO option 4 (`BaseDao` and the four `OrmLite*Dao` adapters) must keep **100% line coverage**. The HTML coverage report is generated under `build/reports/jacoco/test/html/`.

---
&copy; 2026 Diego Urrutia-Astorga, Arquitectura de Software, Universidad Católica del Norte.
