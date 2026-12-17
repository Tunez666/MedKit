# Local archive

SAF creates or opens a user-selected document. Choose a local provider to avoid external cloud storage. The app does not keep a key. Losing the password prevents recovery.

The envelope contains the eight ASCII bytes MEDKIT01, a 16-byte random salt, a 12-byte random IV and AES-256-GCM ciphertext including a 128-bit tag. The header is authenticated as additional data. PBKDF2-HMAC-SHA256 uses 600000 iterations. Password length is at least eight characters. No reusable private key needs Android Keystore storage.

The plaintext is UTF-8 JSON with a schema integer and an array per Room table, including appearance and reminder settings. Versions 1 and 2 have identical columns. The onboarding flag, Android permissions and channel configuration stay device-specific. Files are limited to 8 MiB and processed in memory.

Import authenticates before parsing. It replaces rows within a Room transaction using columns read from the local schema, checks foreign keys, basic field invariants and stock sums, and rolls back on failure. Alarm reconciliation follows commit. Export to a new document and verify a restore on another test installation before removing original data. Deleting local records leaves exported documents intact.
