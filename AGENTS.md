# Working on MedKit

Keep source and documentation in English and Russian UI copy in resources. Preserve offline operation and the absence of INTERNET in the merged application. Never log medical data or credentials. Keep secrets, SDK paths, exports and signing material out of Git.

Use JDK 17. Run the tests and builds described in docs/testing.md and report only actual results. Keep transactional writes behind Repository. Protect event identity, history snapshots, fixed point units and compensations. For database changes commit exported schemas, explicit migrations and upgrade tests. Update the backup reader when columns change. Do not publish or merge without authorization.
