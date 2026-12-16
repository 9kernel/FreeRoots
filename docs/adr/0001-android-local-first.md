# ADR 0001 — Android local-first

Use an Android application module with Android Views and a Kotlin/JVM domain module. Use Room for the durable inventory, transactional changes, private media, and SAF for interoperable documents. The app targets API 36 with a minimum API of 26. Use UUIDs as external identifiers and store metric values and ISO calendar dates internally. Acquire location only after user interaction. Start disconnected. Preserve local workflows when optional providers are unavailable.

Validate the inventory, care history, location, routing and backup as vertical workflows on a real Android runtime. Add providers and distribution metadata after validating their terms. The provisional application ID is org.freeroots.app.
