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
