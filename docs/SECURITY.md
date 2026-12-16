# Security

The application requests Internet, fine/coarse location, microphone and notifications. Location is acquired in the foreground on demand through the native GPS provider. Other merged permissions support AndroidX WorkManager's wake locks and reboot scheduling. Media capture is delegated through a one-time writable content URI. Sharing exports grants the receiving app read access to only the selected file. Android's cleartext HTTP is disabled for the app.

Room uses SQLite foreign keys and transactions. Archive restore accepts an allowlist of paths, checks digests and identifier syntax, bounds entry sizes and total data, and rejects invalid image headers. XML imports disable document type declarations and accept only point records. Encrypted backups use authenticated JCA primitives. Plain exports and backups should be handled as sensitive files. Local storage uses the Android app sandbox and OS device encryption when available.

File-backed records, photos and preferences are excluded from Android cloud backup and device transfer. No credentials belong in source or release artifacts. Report a security issue privately to the owner when available and omit sensitive field data from reproducible examples.
