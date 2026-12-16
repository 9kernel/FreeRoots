# FreeRoots contributor instructions

- Keep essential inventory and care operations offline and local. Never add production fixtures, automatic sharing of coordinates, destructive migrations, or a server requirement.
- Add messages to Android resources and preserve positional format arguments. Regenerate catalogs and run `scripts/validate-translations.sh`.
- Update Room schema exports and add a migration from every released schema when changing storage.
- Validate using `scripts/test.sh --connected` and `scripts/lint.sh`. Record the runtime, results, and any validation limits.
- Preserve provenance, UUIDs and correction history. Follow the format and privacy contracts.
