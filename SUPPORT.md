# Support & Community Help

Welcome to OpenCult support. Here is where to find answers or ask questions depending on your issue.

---

## Self-Help Resources

- **[OpenCult Wiki](docs/wiki/Home.md):** Detailed guides covering scale pairing, `0xCF` / `0xBE` / `0xDF` BLE frames, dual-frequency BIA math, encrypted backups, and BYOD architecture.
- **[BYOD Architecture Guide](docs/BYOD_ARCHITECTURE.md):** Setup notes for future self-hosted Supabase Postgres or Cloudflare Worker + D1 backends.
- **[Repository Invariants](INVARIANTS.md):** Architectural guarantees enforced across tests and CI.

---

## Where to Ask Questions

1. **General setup, scale compatibility questions, or feature ideas:** Open a thread in [GitHub Discussions](https://github.com/imsovikde/OpenCult/discussions) (if enabled) or file a [Feature Request](https://github.com/imsovikde/OpenCult/issues/new?template=feature_request.yml).
2. **Found a bug or measurement discrepancy:** File a structured [Bug Report](https://github.com/imsovikde/OpenCult/issues/new?template=bug_report.yml).
3. **Want to add support for another Cult/OEM scale revision:** File a [Scale Hardware Support Request](https://github.com/imsovikde/OpenCult/issues/new?template=scale_hardware_support.yml).
4. **Security or privacy vulnerability:** Use [GitHub Private Vulnerability Reporting](https://github.com/imsovikde/OpenCult/security/advisories/new) instead of public issues.

---

## Privacy Reminder Before Sharing Logs

Before attaching screenshots, database exports, or `btsnoop_hci.log` captures to public issues:

- Strip real Bluetooth MAC addresses and personal weight values.
- Never share `.opencult` passphrases or unencrypted JSON exports containing personal health history.
