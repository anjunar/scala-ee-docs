# Guides

Task-focused guides for every library in the Scala EE family: build setup, core abstractions, compiled recipes, and
candid comparisons against Jakarta EE.

## Foundation

| Library | Focus |
|---|---|
| **[Reflection](reflection/index.md)** | Build-time TASTy class descriptors, Scala type conformance, annotations, and generated proxies |
| **[Property](property/index.md)** | Observable scalars and collections, `computed` derivations, batches, typed paths, and **[the Property Policy](property/policy.md)** |
| **[CDI](cdi/index.md)** | Beans, scopes, qualifiers, producers, events, interceptors, decorators, and build-time `cdiValidate` |
| **[Validation](validation/index.md)** | Single-source constraints, cross-property rules, custom validators, groups, and live form validation |
| **[JSON Mapper](json-mapper/index.md)** | Typed views, two-phase merges into existing objects, RFC 9457 problems, and per-property access control |

## Server and data

| Library | Focus |
|---|---|
| **[Servlet](servlet/index.md)** | Undertow-shaped HTTP server, Servlet 6.1 API, non-blocking async, sessions, and in-memory test kit |
| **[JAX-RS](jax-rs/index.md)** | Shared REST contract traits, entity path parameters, views, filters, exception mappers, and typed clients |
| **[ORM](orm/index.md)** | Single-statement aggregates on PostgreSQL and SQLite, typed queries, `@Localized` columns, and DDL migrations |
| **[Security](security/index.md)** | Pluggable `HttpAuthenticationMechanism`, identity stores, session rotation, and JAX-RS `SecurityContext` |
| **[WebSocket](websocket/index.md)** | Annotated RFC 6455 endpoints, handshake configurators, backpressure limits, and security integration |
| **[Mail](mail/index.md)** | Immutable MIME composition, TLS-first SMTP submission, explicit retry outcomes, and fault-injecting tests |
| **[Transaction](transaction/index.md)** | One transaction over the database, mail and a second database, with a log and recovery after a crash (1.2, not released yet) |

## User interface

| Library | Focus |
|---|---|
| **[UI](ui/index.md)** | 30 interactive pages covering the Property component kernel, forms, tables, router, SSR, i18n, passkeys, and JavaFX |
| **[Rich text](ui/ember.md)** | 21 interactive pages on `Ember 3.5`: immutable documents, transactions, extensions, Markdown/JSON/HTML codecs, and live editors |

## How every guide is structured

Each member guide follows the same five-part layout so switching between libraries stays effortless:

1. **What it is for** — The problem it solves, its Jakarta EE counterpart, and its supported runtimes.
2. **The build** — Exact sbt plug-ins, artifact coordinates, and module breakdown.
3. **Core concepts** — Every mechanic illustrated by compiled, test-verified code from
   [examples/guides](https://github.com/anjunar/scala-ee-docs/tree/master/examples/guides).
4. **Recipes** — Concrete solutions to recurring production problems (per-request units of work, field-level policies,
   streaming, native-image tuning).
5. **What differs from Jakarta EE** — Exact API changes, stricter defaults, and intentionally omitted features.

<!-- pages: written by docsSync -->

---

[← 9. Three platforms](../tutorial/platforms.md) · [Contents](../SUMMARY.md) · [Reflection →](reflection/index.md)
