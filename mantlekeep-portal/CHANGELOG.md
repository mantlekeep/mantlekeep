# Changelog — mantlekeep-portal

<!-- purpose -->
**mantlekeep-portal — the Java portal framework: one sign-in, one shell, many teams' apps inside it.**

Three Maven artifacts released together under one version: `mantlekeep-portal-shell` (the shell's browser files),
`mantlekeep-portal-bff` (sign-in, sessions, sealed login tokens, the proxy to each child app with its own token) and
`mantlekeep-portal-ui` (serves the shell and the portal's pages, forwards the API to the BFF).
<!-- /purpose -->

Versions here are this MODULE's own: it is tagged `mantlekeep-portal/vX.Y.Z` and released independently of everything
else in the repository. Format: [Keep a Changelog](https://keepachangelog.com); versioning: [SemVer](https://semver.org).

## [Unreleased]

### Added — the first version, 0.1.0

- `mantlekeep-portal-shell`: the shell's files packed at `META-INF/resources/shell/` with a content-hash version at
  `META-INF/mantle/shell-version`; Lit, the Carbon web components and the IBM Plex fonts prebuilt in `vendor/`.
- `mantlekeep-portal-bff`: OpenID Connect sign-in, Spring Session JDBC sessions, login tokens and session attributes
  sealed at rest (AES-256-GCM, a key ring from a file), secrets from mounted files only, the `/apps/<id>/` proxy with a
  per-child token (`portal`-signed or `keycloak-exchange`), the nav filtered on the server, SSE over Postgres
  LISTEN/NOTIFY, an identity-provider outage handled as not-ready rather than a crash.
- `mantlekeep-portal-ui`: the shell, the portal's page and screens under a strict page policy with Trusted Types, and
  the forward of `/api/**` and `/apps/**` to the BFF.
