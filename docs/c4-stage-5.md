# Project Library — C4 architecture

## A1. Level 1 — System context

```plantuml
@startuml
!include <C4/C4_Context>
title Level 1 — Project Library system context

Person(librarian, "Librarian", "Manages the collection and helps members borrow books.")
System(library, "Project Library", "Tracks books, members, loans and reservations.")
System_Ext(jsdelivr, "jsDelivr", "Provides the visual styles for the library pages.")
System_Ext(cdnjs, "cdnjs", "Provides the icons used in the library pages.")

Rel(librarian, library, "Catalogs books, manages member records,\nand handles loans and reservations")
Rel(library, jsdelivr, "Loads page styles")
Rel(library, cdnjs, "Loads icons")

SHOW_LEGEND()
@enduml
```

The librarian registers members and handles borrowing on their behalf. Members appear as records in these workflows. `MemberClientApp` belongs to Project Library because it provides another way to look up the same member records. SQLite also belongs to the system because the application opens and manages its own database file. The browser fetches styles and icons from jsDelivr and cdnjs. Library operations require no external business system.

## A2. Level 2 — Container diagram

```plantuml
@startuml
!include <C4/C4_Container>
title Level 2 — Project Library containers today

Person(staff, "Librarian", "Manages loans and member records.")
System_Ext(styles, "jsDelivr", "Provides Bulma styles.")
System_Ext(icons, "cdnjs", "Provides Font Awesome icons.")

System_Boundary(library, "Project Library") {
    Container(ui, "Browser UI", "HTML, CSS, JavaScript", "Displays the catalog, members, loans and reservations.")
    Container(cli, "MemberClientApp", "Java 21, gRPC client", "Lists members and looks them up by ID.")
    Container_Boundary(jvm, "Shared server JVM · Java 21") {
        Container(web, "REST server", "Javalin", "Serves the browser files and handles library operations.")
        Container(rpc, "Member server", "gRPC Java, Netty", "Registers, lists, retrieves and searches members.")
    }
    ContainerDb(db, "Library database", "Embedded SQLite", "Stores books, members, loans and reservations in one file.")
}

Rel(staff, ui, "Manages library records", "Browser forms")
Rel(staff, cli, "Looks up members", "Terminal")
Rel_R(ui, styles, "Loads styles", "HTTPS :443")
Rel(ui, icons, "Loads icons", "HTTPS :443")
Rel(ui, web, "Fetches static files and exchanges records", "HTTP :7070 · Files and JSON")
Rel(cli, rpc, "Lists and retrieves members", "gRPC / Protocol Buffers · 127.0.0.1:50051")
Rel(web, db, "Reads and writes library records", "ORMLite / JDBC · local file")
Rel(rpc, db, "Reads and writes members", "ORMLite / JDBC · local file")

SHOW_LEGEND()
@enduml
```

Both servers share one JVM, one member service and one SQLite file. A member registered through either interface is immediately available to the other after commit, without synchronizing two databases. The shared JVM also ties their availability together. A process crash interrupts both interfaces.

### Planned Compose mapping (Part B)

| C4 container | Compose service |
| --- | --- |
| Browser UI | None. The browser runs the UI and loads its files from `library`. |
| REST server | `library` |
| Member server | `library` |
| Library database | The `library-data` volume stores `/data/database.db`. SQLite runs inside `library`. |
| MemberClientApp | `member-client` under the `tools` profile |

## A3. Level 3 — Server components

```plantuml
@startuml
!include <C4/C4_Component>
title Level 3 — Project Library · Shared server JVM
skinparam nodesep 48
skinparam ranksep 65

Container(ui, "Browser UI", "HTML, CSS, JavaScript", "Manages library records.")
Container(cli, "MemberClientApp", "Java 21", "Looks up members.")
Container_Boundary(server, "Project Library · Java 21 server") {
    Component(rest, "REST controllers", "Javalin handlers", "Route catalog, lending and member requests.")
    Component(grpc, "MemberGrpcService", "gRPC Java", "Adapts member requests and replies.")
    Component(loans, "LoanService", "Java", "Handles checkout, returns and fees.")
    Component(res, "ReservationService", "Java", "Places reservations and turns them into loans.")
    Component(books, "BookService", "Java", "Pages the catalog and guards inventory.")
    Component(members, "MemberService", "Java", "Registers and finds members.")
    Component(policy, "LoanPolicy", "Java", "Defines due dates and the daily fee.")
    Component(ld, "LoanDao", "OrmLiteLoanDao", "Stores and updates loans.")
    Component(rd, "ReservationDao", "OrmLiteReservationDao", "Persists reservation state.")
    Component(bd, "BookDao", "OrmLiteBookDao", "Pages books and stores copy counts.")
    Component(md, "MemberDao", "OrmLiteMemberDao", "Stores and searches member records.")
    Component(access, "Shared database access", "BaseDao, ORMLite, JDBC", "Runs CRUD and transactions using the connection source from Database.")
}
ContainerDb(db, "Library database", "Embedded SQLite", "Stores all four types of records.")

Rel(ui, rest, "Manages records", "HTTP / JSON :7070")
Rel(cli, grpc, "Lists and finds members", "gRPC / Protobuf :50051")
Rel(rest, loans, "Handles loans", "Java")
Rel(rest, res, "Handles reservations", "Java")
Rel(rest, books, "Accesses catalog", "Java")
Rel(rest, members, "Registers and lists", "Java")
Rel(grpc, members, "Delegates member calls", "Java")
Rel(loans, books, "Borrows and returns", "Java")
Rel(res, books, "Checks and borrows", "Java")
Rel(loans, policy, "Calculates dates and fees", "Java")
Rel(res, policy, "Gets due date", "Java")
Rel(loans, ld, "Manages loans", "Java")
Rel(res, rd, "Updates reservations", "Java")
Rel(res, ld, "Creates loans", "Java")
Rel(loans, md, "Checks borrower", "Java")
Rel(res, md, "Checks member", "Java")
Rel(members, md, "Saves and finds", "Java")
Rel(books, bd, "Reads and writes", "Java")
Rel(ld, access, "Persists loans", "Inherited Java methods")
Rel(rd, access, "Persists reservations", "Inherited Java methods")
Rel(bd, access, "Persists books", "Inherited Java methods")
Rel(md, access, "Persists members", "Inherited Java methods")
Rel(access, db, "Reads and writes records", "JDBC / local file")
SHOW_LEGEND()
@enduml
```

Each DAO box pairs a CrudDao-derived interface with its ORMLite adapter. Counting each incoming and outgoing arrow once per component, ReservationService has the most connections (6). One arrow comes from the REST controllers. Five go to BookService, LoanPolicy, ReservationDao, LoanDao and MemberDao. Both LoanService.checkout and ReservationService.reserve read member records directly through MemberDao.findById. ReservationService also creates a loan through LoanDao when fulfilling a reservation.
