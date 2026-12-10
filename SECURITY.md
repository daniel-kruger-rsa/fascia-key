# Security

This module holds the key that proves a member is who their passport says. Please report anything
that could let a key be used without the member, copied out of the hardware, or confused with
another app's key.

## Reporting

Report privately through GitHub: on this repository, open **Security**, then **Report a
vulnerability**. Only the maintainers see the report. Please do not open a public issue.

We acknowledge a report within 3 working days and tell you what we will do about it.

## Advisories

Each fix that concerns security is published as a GitHub security advisory on this repository. The
advisory names:

- the versions affected and the version that fixes it;
- whether the fix needs a new store release (it changes native code) or only a JavaScript update.

**Three ways to be told,** so that nobody has to remember to look:

- **Poll the advisories.** `GET https://api.github.com/repos/daniel-kruger-rsa/fascia-key/security-advisories`
  lists the published advisories as JSON. It needs no sign-in.
- **Watch the releases feed.** Every fix ships as a release:
  <https://github.com/daniel-kruger-rsa/fascia-key/releases.atom>.
- **Hosts who use the module** are also told directly, through the channel they already use with
  Fascia, when the advisory is published.

`npm audit` and dependency bots do not see this package, because it installs from a git tag.

## Supported versions

- The latest release of the current major version, for each Expo SDK in the
  [README table](README.md#which-version-for-which-expo-sdk), receives security fixes.
- When a new major version is released, the previous one keeps receiving security fixes for
  **6 months** from that release's date. The advisory says the date it ends.
