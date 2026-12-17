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
