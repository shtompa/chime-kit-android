# Security Policy

## Supported Versions

Only the latest minor release line receives security updates and fixes.

| Version | Supported |
| ------- | --------- |
| 1.2.x   | Yes       |
| < 1.2   | No        |

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub issues, discussions, or pull requests.**

Instead, report vulnerabilities privately using **GitHub Private Vulnerability Reporting**:

1. Go to the **Security** tab of this repository.
2. Click **Report a vulnerability**.
3. Provide:
   - A clear description of the vulnerability and potential impact.
   - Steps to reproduce or a minimal proof of concept.
   - Affected module(s) and version(s).
   - Any suggested remediation, if known.

## Response Timeline

- **Acknowledgement:** within 3 business days.
- **Initial triage & severity assessment:** within 7 business days.
- **Fix & coordinated disclosure:** as soon as a verified patch is available, with credit to the reporter if desired.

## Scope & Best Practices for Consumers

This library encapsulates the Amazon Chime SDK for Android. Host applications are responsible for:

- Obtaining meeting credentials and join tokens exclusively from a trusted backend over HTTPS.
- Never hardcoding AWS credentials, Chime meeting tokens, or signing keys in client code or source control.
- Keeping `chime-kit-android` and transitive dependencies up to date.
