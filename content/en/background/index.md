# Background

The engineering rationale behind Scala EE: which architectural bets shape all thirteen libraries, how the three server
runtimes actually perform under measurement, and where Scala EE intentionally diverges from Jakarta EE.

| Page | Focus |
|---|---|
| **[The decisions](decisions.md)** | The nine load-bearing choices — build-time TASTy reflection, source-generated proxies, `Property` models, build-time deployment checks, shared REST contracts, closed-world design, single-statement aggregates, and JSPI direct style |
| **[The platforms](platforms.md)** | How the JVM, GraalVM native images, Node.js (Wasm + JSPI), and the browser execute the same stack — with interactive head-to-head benchmarks and clear selection criteria |
| **[Scala EE beside Jakarta EE](jakarta-ee.md)** | A direct map for Jakarta EE engineers: what carries over, what changes in Scala 3, and every legacy feature omitted by design |

Each library repository also maintains its own architecture document with detailed microbenchmarks and design records.
To browse the libraries themselves, see [the family](../start/family.md).

<!-- pages: written by docsSync -->

---

[← Modules](../reference/modules.md) · [Contents](../SUMMARY.md) · [The decisions →](decisions.md)
