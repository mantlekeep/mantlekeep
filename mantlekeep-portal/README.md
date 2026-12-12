# mantlekeep-portal

A Java portal framework on Spring Boot: one sign-in, one shell around every page, and the apps of many teams opened
inside it as children. Java 25, Spring Boot 4.2, Spring Cloud 2026.0 (Gateway Server MVC), Spring Security, Spring
Session JDBC, virtual threads.

A portal is two small apps you write, each a `main` and its settings, on two libraries from here:

| module | what it is |
| --- | --- |
| `mantlekeep-portal-shell` | the shell: the browser files every page sits in (a top bar, a rail with the portal's tree, one card, a status line), with Lit and the IBM Carbon web components prebuilt in `vendor/`. Packed into its jar at `META-INF/resources/shell/` with a content-hash version, so the browser keeps it a year and a new release is a new path. No npm at build time. |
| `mantlekeep-portal-bff` | the BFF library, the API only: sign-in (OpenID Connect, one client), sessions in Postgres, the person's login tokens sealed at rest, the proxy to each child app at `/apps/<id>/` with a token for that child alone, the nav filtered on the server, live updates over SSE. It holds no UI file, and its build fails if one appears. |
| `mantlekeep-portal-ui` | the UI host library: serves the shell, the portal's page and its screens under a strict page policy (no inline code, Trusted Types), and forwards `/api/**` and `/apps/**` to the BFF so the browser sees one origin. It holds no access rule: the BFF decides. |

## What the BFF guarantees

- The browser holds one opaque, HttpOnly session cookie, never a token.
- Sessions live in Postgres, so any replica serves any request; a request reads its session once and writes only what
  changed.
- Login tokens are sealed at rest with AES-256-GCM (a random nonce, the registration and principal as associated data,
  the key id in each value), and so are session attributes. The key ring is a file: the first line seals, every line
  opens, so a key rotates without a migration.
- Secrets come from mounted files only. A database password or client secret found in an environment variable, a system
  property, an argument, the portal's yaml or a JDBC URL refuses the start, naming where it was found.
- A child never sees the person's cookie, the browser's `Authorization` header or a claimed identity. It gets a token
  meant for it alone, chosen per child: `portal` (the default: the BFF signs a short RS256 token, its audience that
  child, its keys published at `/internal/child-tokens/jwks.json`) or `keycloak-exchange` (the person's token exchanged
  under RFC 8693 for the child's audience). A child configured without a `token` section receives no token.
- The identity provider being down is a state, not a crash: the BFF starts, reports not ready (with the reason) and
  refuses what needs a person, then recovers by itself when the provider answers.
- Each child may answer what the person may open of it; the portal then shows and serves only that. A child that does
  not answer keeps its pages, marked unknown, never quietly empty.

## Using it

The BFF app depends on `dev.mantlekeep:mantlekeep-portal-bff`, imports the library's defaults and names its portal:

```yaml
# application.yaml of the BFF app
spring:
  config:
    import: classpath:mantlekeep-portal-bff.yaml,classpath:portal.yaml
```

```yaml
# portal.yaml: which portal this is, its components and its children
mantlekeep:
  portal:
    manifest:
      id: alpha
      label: Alpha
      roles: [Users]          # any-of, matched against the person's groups; empty is refused at start
    apps:
      - id: reports
        label: Reports
        upstream: http://reports.internal:8080
        token:
          issuer: portal      # a token this portal signs, for this child alone
```

The UI app depends on `dev.mantlekeep:mantlekeep-portal-ui` (which brings the shell) and routes `/api/**` and
`/apps/**` to the BFF with Spring Cloud Gateway Server MVC. Its look comes from `mantlekeep.portal.ui` (`label`,
`home-path`, `sign-out-origin`) and `mantlekeep.portal.shell` (`brand`, `brand-css`, `environment.name` / `tone`,
`layout`).

The BFF's tables are in `schema/portal-bff.sql` (plus Spring Session's). With `MANTLEKEEP_BFF_SCHEMA_INIT=always` the BFF
creates them at start; with `never` a DBA creates them first, the BFF connects as a role without DDL, and a start whose
tables are missing is refused, naming them.

## Settings

The library reads `MANTLEKEEP_<NAME>` environment names and nothing else, apart from the platform's (`PORT`,
`SPRING_*`). Every default is in `mantlekeep-portal-bff.yaml`.

| setting | what |
| --- | --- |
| `MANTLEKEEP_BFF_OIDC_ISSUER`, `MANTLEKEEP_BFF_OIDC_CLIENT_ID` | the identity provider's issuer (required) and the BFF's client id (`portal-bff`) |
| `MANTLEKEEP_BFF_SECRETS_DIR` | the mounted folder holding `oidc-client-secret` and `db-password` (`/etc/portal-bff/secrets`) |
| `MANTLEKEEP_BFF_TOKEN_KEY_FILE` | the key ring that seals login tokens: `<key-id> <base64 32-byte key>` per line, the first seals |
| `MANTLEKEEP_BFF_DB_URL`, `MANTLEKEEP_BFF_DB_USER`, `MANTLEKEEP_BFF_DB_POOL` | Postgres (required), its user (`portal_bff`), the pool size (`20`) |
| `MANTLEKEEP_BFF_DB_LISTEN_URL` | a direct connection for LISTEN/NOTIFY, when the pool goes through a transaction pooler |
| `MANTLEKEEP_BFF_SCHEMA_INIT` | `always` (the BFF creates its tables) or `never` (a DBA did) |
| `MANTLEKEEP_BFF_PORTAL_ID`, `MANTLEKEEP_BFF_PORTAL_LABEL`, `MANTLEKEEP_BFF_PORTAL_ROLES` | which portal this is, its name, who may open it (`Users`) |
| `MANTLEKEEP_BFF_PORT`, `MANTLEKEEP_BFF_BIND` | where it listens (`28100`, `127.0.0.1`) |
| `MANTLEKEEP_BFF_SESSION_COOKIE`, `MANTLEKEEP_BFF_COOKIE_SECURE` | the cookie's name (`<portal id>-session`) and whether it is https-only (`true`) |
| `MANTLEKEEP_BFF_SESSION_LAST_ACCESS_WRITE` | how often an unchanged session writes its last access (`60s`) |
| `MANTLEKEEP_BFF_FORWARD_HEADERS`, `MANTLEKEEP_BFF_TRUSTED_PROXIES` | which forwarded headers to trust (`none`), and the edge allowed to serve the portal under a subpath |
| `MANTLEKEEP_BFF_TOKEN_CACHE_TTL` | how long a replica keeps an opened login token in memory (`15s`) |
| `MANTLEKEEP_BFF_CHILD_TOKEN_ISSUER`, `MANTLEKEEP_BFF_CHILD_TOKEN_KEY_FILE`, `MANTLEKEEP_BFF_CHILD_TOKEN_LIFETIME` | the portal-signed child token: its `iss` (this portal's external URL), its PKCS#8 RSA keys, its lifetime (`5m`, at most) |
| `MANTLEKEEP_BFF_CHILD_TOKEN_REFRESH_AHEAD` | an exchanged child token is exchanged again this long before it expires (`30s`) |
| `MANTLEKEEP_BFF_TOPOLOGY_PROBE_TIMEOUT`, `MANTLEKEEP_BFF_TOPOLOGY_FRESH_FOR`, `MANTLEKEEP_BFF_TOPOLOGY_SHOW_BACKEND_ADDRESSES` | the live health of each child, for admins |

## Building

```sh
mvn -f mantlekeep-portal/pom.xml install
```

Tests that need a real Postgres skip unless `BFF_TEST_JDBC_URL` (and, for the service-role checks,
`BFF_TEST_SERVICE_JDBC_URL` and `BFF_TEST_EMPTY_JDBC_URL`) name throwaway databases. The shell's pure scripts have node
tests: `node --test mantlekeep-portal-shell/test/*.test.mjs`.

The bundled third-party code in `mantlekeep-portal-shell/vendor/` (Lit, the Carbon web components and their styles,
Floating UI, the IBM Plex fonts) keeps its own licences, in `vendor/LICENSES/` and `vendor/DEPENDENCIES.txt`.
