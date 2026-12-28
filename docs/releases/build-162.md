# Build 162 · 0.13.22

Base: Build 161, de21e5e5ab60df2e72244d6d371473e57a26bd6d.

- ASR recognition cache moves from Android reclaimable cache into bounded private files; old hashed windows and media markers migrate without changing account/model/language/CID/timeline keys. Existing 16 MiB quota and seven-day TTL remain; explicit ASR clear removes both locations. An already deleted cache cannot be recovered.
- Thumbnail badges project actual validated CC cache, original CC availability, ASR cache and translations independently. A missing CC catalogue record is not proof of absence. Both cached sources may be visible even though the player selects only one source.
- History refresh rebinds badges on CID/aid changes and tab activation. Remote rows missing identifiers retain known IDs only for compatible timelines; changed CID or duration does not inherit previous evidence.
- Tests: ASR file migration, repeated migration, conflicting copies, explicit clear, history metadata and static wiring. Local JVM migration test, Java 17 syntax parse (13 files), and Python audit syntax passed. Signed CI and device verification required.
- Rollback: revert code; existing moved ASR data remains in private files, so a rollback to 161 would need to move it back to cache to read it. Package, signer, runtime and model compatibility unchanged.
