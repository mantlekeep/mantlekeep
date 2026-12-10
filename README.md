# MantleKeep

**MantleKeep is a governance framework for human and AI actions.** Products are built
on it and extend it through dependency injection and adapters; MantleKeep owns the
*shape* of governance, not the runtime. It rides mature runtimes (Spring/Reactor on
the JVM, Go on the control plane) rather than rebuilding them — it adds only the
governance primitives: the one **door**, the tamper-evident **hash-chain**, the
**ports/adapters** seam, and the **sealed floor**.

The one rule the whole design serves: **govern before you execute.** Every action —
human or AI — is submitted to one door, decided against policy, and recorded on an
append-only hash-chain *before* any side effect runs. A deny aborts before anything
happens.

This repository is the **surface** of the framework: the generic engine, the SDK and
port contracts, example adapters, and a runnable tutorial. It is enough to adopt and
extend MantleKeep. It is licensed under **Apache-2.0**.

---

## What's in here

| Path | What it is |
|------|------------|
| `mantlekeep-control/` | The **core** — a generic Go governance engine. The one door, the hash-chain audit, the policy/RBAC resolver, the orchestrator/saga spine, and the port interfaces. Knows zero product, action, environment, or role names. |
| `mantlekeep-kafka/` | The **Kafka adapter** — applies an approved grant to an Apache Kafka cluster. Two deliberately asymmetric operations: `OnboardTeam` (rare, gated — PREFIXED ACLs + a byte-rate quota, and no `CREATE`) and `Provision` (frequent, instant — one topic inside a namespace the team already owns). Its own Go module, so the Kafka client never enters the core. |
| `sdks/java/` | The **Java SDK** — a config-driven door client (`MantlekeepClient`), the adapter SPI, an in-memory store adapter, an allow-list policy adapter, and a Spring Boot starter. The socket products plug into. |
| `mantlekeep-spring-boot/` | The **Spring Boot starter family** — reactive (WebFlux) door client, the `@MantlekeepIntent` aspect, identity resolution, and an AI/agent starter (BYOK adapter behind a port). |
| `mantlekeep-portal/` | The **Java portal framework** — one sign-in, one shell around every page, and teams' apps opened inside it as children. A BFF library (OpenID Connect sign-in, sessions in Postgres, login tokens sealed at rest, each child proxied with a token for it alone), a UI host library, and the shell. See its [README](mantlekeep-portal/README.md). |
| `docs/build-your-first-product.md`, `docs/examples/FirstProduct.java` | The **worked example** — a runnable tutorial that builds a governed product against the SDK (write a `WorkerPort`, wire the door, submit intents). This is MantleKeep's example. |
| `docs/` | Usage notes and adoption guides — see **Documentation** below. |

**Architecture in one line:** does a piece *decide* (→ control plane, embeds the core)
or *execute* (→ a service, calls the door)? The core knows only the **port**; backend
knowledge lives in the **adapter** (`WorkerPort`, `AgentPort`, `StorePort`,
`PolicyEvaluator`, …). Swap a backend by configuration, not by rewriting the core.

## Roadmap

See [MANTLEKEEP_ROADMAP.md](MANTLEKEEP_ROADMAP.md) — the path from release candidate to `0.1.0`, ordered
so each step unblocks the next.

## Documentation

Start here to adopt and build on MantleKeep:

| Doc | What it gives you |
|-----|-------------------|
| [Why govern human + AI actions](docs/why-govern-ai.md) | The case for adopting: the problem, MantleKeep's answer, who it's for. |
| [Architecture](docs/architecture.md) | One page: the decide-vs-execute rule, the core, the ports/adapters, the dependency direction — with a diagram and a full text description. |
| [Build your first governed product](docs/build-your-first-product.md) | A runnable ~5-minute tutorial: write a `WorkerPort` adapter, wire the door, submit intents, and see govern-before-execute + the hash-chain. |
| [Extending and overriding across layers](docs/layering.md) | Specialising shared logic through configuration layers: the four seams (override a bean, select a behaviour, configure steps), and the acceptance checks. |
| [Templates, behaviours and workers](docs/behaviours.md) | A pipeline is a template instantiated with a behaviour whose phases workers execute. Sealed `run()`, behaviour selection by repository style, chains as a DAG, platform vs content. |
| [The two Java stacks](docs/java-consolidation.md) | Known duplication: `DoorClient`, `Intent` and door config are declared in both module trees, so a fix must be made twice. The target shape, the migration order, and the one test that would prevent it recurring. |
| [Reusable execution workers](docs/reusable-worker.md) | Node reuse, DinD, and Dagger as WorkerPort adapters — warm engines and caching for cost, without touching governance. The isolation profile is a floor decision. |
| [Credential brokering](docs/credential-brokering.md) | **Read this before claiming governance is enforced.** Why in-process checks are advisory, and the one control that is structural: an executor that holds no credentials until the door releases short-lived, scoped ones. Covers air-gapped zones (the broker follows the door) and agent workers. |
| [Multiple zones](docs/multi-zone.md) | Federated doors: one door per governance domain, a per-zone chain and store, a cross-zone step governed twice, and assurance by publishing hashes rather than moving records. |
| [A shared audit chain (Postgres)](docs/audit-postgres-adapter.md) | Design for replicating the door: why the chain must serialise, how to split stateless deciding from sequential recording, and why the adapter lives outside the core so no database driver enters it. |
| [Extending MantleKeep](docs/extending.md) | The adapter guide: the ports, the SPI + `ServiceLoader` discovery, adding an adapter, and how config selects it. |
| [The door — library + wire contract](docs/door.md) · [Java SDK quick-start](docs/sdk-quickstart.md) | Reference notes on the core and the SDK. |

## Build & run

### Core (Go)

Requires Go 1.26+.

```bash
git clone https://github.com/mantlekeep/mantlekeep.git
cd mantlekeep

# From the repo root (a go.work covers the modules):
go build -o mantlekeep ./mantlekeep-control/cmd/mantlekeep
go test ./mantlekeep-control/...

# Or from inside the module — it is a standalone Go module too:
cd mantlekeep-control
go build -o mantlekeep ./cmd/mantlekeep
go test ./...

# Run the door + spine smoke demo (embedded, no external services):
go run ./cmd/mantlekeep
```

On Windows use `.\` and an `.exe` name — `go build -o mantlekeep.exe .\cmd\mantlekeep`.

Two rules worth knowing: pass the **package path** (`./cmd/mantlekeep`), not just `-o`; and
from the repo root, patterns must name the module (`./mantlekeep-control/...`) — a bare
`./...` at the root matches no module and fails.

**One module per dependency tree.** The core links only bbolt; each adapter module
(`mantlekeep-kafka/`, and any that follow) carries its own heavy client dependency. That is
what keeps a CVE — or a registry quarantine — in an adapter's tree from blocking the
engine's build, and it is enforced by the dependency guard in CI, per module.

The smoke demo submits a batch of intents to the door, prints each verdict, and
verifies the audit hash-chain is intact — then runs the orchestrator spine, including
a saga rollback with compensation.

### Java SDK

Requires a JDK 25 toolchain. **Build with either Gradle or Maven** — both are first-class and
produce the identical `dev.mantlekeep:*:0.1.0-rc.1` artifacts.

```bash
cd sdks/java
./gradlew build          # Gradle
mvn install              # Maven — same coordinates, same tests
```

Consume the whole governance stack with one dependency:

```gradle
implementation "dev.mantlekeep:mantlekeep-spring-boot-starter:0.1.0-rc.1"
```
```xml
<dependency>
  <groupId>dev.mantlekeep</groupId>
  <artifactId>mantlekeep-spring-boot-starter</artifactId>
  <version>0.1.0-rc.1</version>
</dependency>
```

### Spring Boot starters

The starter family (`-core`, `-starter-webflux`, `-starter-ai`) also builds with either tool:

```bash
cd mantlekeep-spring-boot
./gradlew build          # Gradle
mvn install              # Maven
```

## Configuration namespace

Everything is config-driven. The conventions:

- Environment variables: `MANTLEKEEP_*` (e.g. `MANTLEKEEP_DOOR_URL`, `MANTLEKEEP_BIND_STORE_AUDIT`).
- Policy namespace: `MANTLEKEEP_POLICY_NAMESPACE` — prefixes the `PolicyID` on every audit record
  (`acme.rbac`, `acme.failsafe`). Defaults to the brand name, then to `mantlekeep`. Set it before a
  deployment starts recording: a decision already on the chain cannot be relabelled.
- Spring properties: `mantlekeep.*` (e.g. `mantlekeep.door.url`, `mantlekeep.brand`).
- Identity headers at a service boundary: `X-Mantlekeep-User`, `X-Mantlekeep-Roles`.
- Go module path: `github.com/mantlekeep/mantlekeep/mantlekeep-control`. Java packages: `dev.mantlekeep.*`.

## Run the door as a service

Several services, one door, one chain — the shape a multi-service deployment needs, and
what every SDK client in `service` mode talks to:

```bash
MANTLEKEEP_DEV_LOGIN=true mantlekeep serve      # dev: :8080, cookie login
MANTLEKEEP_USER_HEADER=X-Auth-User mantlekeep serve   # production: trust a gateway's header
```

| Route | |
|---|---|
| `POST /api/govern` | `{action, resource, goal, env, params}` → `{"decision":"allow","token":…}` or `{"decision":"deny","reason":…}` |
| `GET /api/audit` | `{"intact":bool,"count":n,"records":[…]}` — re-walks the hash chain on every call |
| `POST /api/login` | dev identity only; enabled explicitly, never on by default |

It **fails closed**: with no way to identify callers it refuses to start, and a request
with no resolvable identity is refused before the door is asked. The server adds no
governance of its own — it hands every request to the same door the embedded path uses.

*Embedded or service?* The distinction is where the chain lives: `embedded` gives a process
its own local door and chain — right for a single isolated zone with no infrastructure —
while `service` gives many services **one shared chain**, which is what an auditor needs to
read one trail across them.

> **Java products: use `service`.** Embedded mode from Java goes through a native binding,
> and **this build ships no native library** — there is no `c-shared` target that produces
> one, so `mantlekeep.door.mode=embedded` cannot start. A **Go** product embeds the core
> directly through the `doorkit` package, which needs no native library and works today.

## White-labelling — ship it under your own name, without forking

Your organisation can ship a branded binary whose operators never type `MANTLEKEEP_`.
A worked example is in the repo — build it and run it:

```bash
cd mantlekeep-control
go build -o acme-govern ./cmd/acme-govern
ACME_BRAND_NAME="Northwind Governance" ./acme-govern
```

It links **no extra engine code**: the same door, the same policy floor, the same
hash-chained audit as the stock `mantlekeep` binary. The entire brand is one call:

```go
app.Brand(app.BrandOptions{
    Prefix:  "ACME",              // operators set ACME_* and never see MANTLEKEEP_
    Name:    "Acme Control",
    Mark:    "◆",
    Tagline: "every action through one door",
})

brand := app.CurrentBrand()       // read it back without naming engine variables
```

Note what is absent: **no `MANTLEKEEP_` variable appears in your code.** The framework
owns its own namespace, so a brand never has to learn it. `Prefix` covers present *and
future* variables because it maps by prefix rather than an enumerated list, and any
value an operator sets (`ACME_BRAND_NAME=…`) wins over your default.

To make it yours: copy `cmd/acme-govern/`, change the prefix and the display values.
That is the whole procedure.

**Java products get the same seam for configuration.** Declare the prefix in your
launcher and your configuration files stop naming the framework:

```java
BrandPrefix.use("acme");                 // or MANTLEKEEP_BRAND_PREFIX=acme
SpringApplication.run(Application.class, args);
```
```yaml
acme:
  door:
    mode: service
    url: https://door.example.com
```

Aliases are added at the lowest precedence, so an explicit `mantlekeep.*` value always
wins — adopting a prefix can never silently change configuration you already had.

**Do not fork the framework to rebrand it.** Renaming its packages or copying its
source takes you off the upgrade path — a security fix then has to be re-applied by
hand, forever. The seam exists so the engine can stay an unmodified dependency: your
name on the outside, one shared engine underneath.

## License

Apache-2.0. Copyright 2026 Kelvin Chan and the MantleKeep co-owners. See `LICENSE`
and `NOTICE`.
