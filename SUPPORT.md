# Support for OpenCult

OpenCult is an offline Android companion app for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) scales. You can read technical guides in the Wiki, ask setup questions in GitHub Discussions, or submit anonymized hardware logs through GitHub Issues.

## Where can I read OpenCult documentation?

The [OpenCult GitHub Wiki](https://github.com/imsovikde/OpenCult/wiki) documents scale pairing, `0xCF` / `0xBE` / `0xDF` BLE frames, body composition calculations, Health Connect isolation, and encrypted backups. You can also inspect dormant build boundaries and self-hosted templates in [`docs/BYOD_ARCHITECTURE.md`](docs/BYOD_ARCHITECTURE.md), review automated contract rules in [`INVARIANTS.md`](INVARIANTS.md), or read the plain-text index in [`llms.txt`](llms.txt).

## Where should I ask questions or report issues?

Ask setup, pairing, and troubleshooting questions in [GitHub Discussions Q&A](https://github.com/imsovikde/OpenCult/discussions/categories/q-a). Propose new tools or UI changes in [GitHub Discussions Ideas](https://github.com/imsovikde/OpenCult/discussions/categories/ideas) or via a [Feature Request](https://github.com/imsovikde/OpenCult/issues/new?template=feature_request.yml). File confirmed app bugs in a [Bug Report](https://github.com/imsovikde/OpenCult/issues/new?template=bug_report.yml), request support for additional BLE scale revisions in a [Scale Hardware Support Request](https://github.com/imsovikde/OpenCult/issues/new?template=scale_hardware_support.yml), and report security bugs privately through [GitHub Private Vulnerability Reporting](https://github.com/imsovikde/OpenCult/security/advisories/new).

## What personal data should I remove before sharing logs?

Public issue threads and attachments are visible to anyone on GitHub, so redact private data before uploading screenshots, database exports, or `btsnoop_hci.log` traces. Always strip real Bluetooth MAC addresses and personal weight values, and never share `.opencult` backup passphrases or unencrypted JSON exports containing personal health history.
