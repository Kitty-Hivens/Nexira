# Security Policy

## Supported versions

| Version        | Supported |
|----------------|-----------|
| Latest release | ✓          |
| Older versions | ✗          |

## Reporting a vulnerability

Open a [GitHub Security Advisory](https://github.com/Kitty-Hivens/Nexira/security/advisories/new) or email the maintainer directly.

Please include:
- Affected version
- Steps to reproduce
- Potential impact

## Known design decisions

A few things that look like vulnerabilities but are intentional:

**AES-256-GCM credential encryption** — Credentials are encrypted with a key derived from machine-specific properties (username, home dir, OS name) via PBKDF2. This is not OS Keyring/TPM-backed and does not protect against local-privilege-escalation attacks on the same machine. It prevents casual file-copy credential theft.

