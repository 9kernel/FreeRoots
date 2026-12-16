# ADR 0003 — Durable interchange

Expose versioned JSON and an optional media archive through SAF. Preserve UUIDs, keep existing rows on conflicts, and validate photos before committing the merge. Phone installation and app-store signing are independent from the format. The app can export inventory to GIS tools without depending on its internal SQLite layout.
