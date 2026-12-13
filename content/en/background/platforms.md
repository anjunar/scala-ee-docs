# The platforms

One Scala 3 codebase, four execution targets: the JVM, a GraalVM native image, Node.js, and the browser. This page
explains how each runtime executes Scala EE, presents head-to-head measurements from the tutorial blog, and gives clear
guidance on when to pick each target.

## How each platform runs the family

| Platform | Execution model | I/O concurrency |
|---|---|---|
| **JVM** | JDK 25 on Oracle GraalVM with the Graal JIT | One virtual thread per request; blocking I/O parks cleanly |
| **Native image** | GraalVM `native-image` compiled directly from the JVM classpath (zero reachability metadata; Serial GC on Windows) | One virtual thread per request, identical to HotSpot |
| **Node.js** | Scala.js compiled to WebAssembly with JSPI on a single event loop | Wasm stack suspends on a JS promise while the loop serves other requests |
| **Browser** | Scala.js compiled to JavaScript or WebAssembly | Non-blocking `Future`s over `fetch` and reactive `Property` bindings |

The JVM server and the GraalVM native image come from the exact same bytecode. Node.js and browser targets compile via
Scala.js and diverge from the JVM only at thin platform shims: database drivers, raw sockets, file I/O, and
cryptography. Reflection, CDI, and Mail also build for Scala Native. See
[Where each member runs](../start/family.md#where-each-member-runs) for the full library matrix.

## What was measured

All three server runtimes were benchmarked identically using the [tutorial blog](../tutorial/platforms.md#what-was-measured)
on one workstation (`i7-14700KF`, Windows 11) against the same PostgreSQL instance, pinning the server to performance
cores and the load generator to efficiency cores.

[▶ Interactive benchmark comparison](https://docs.anjunar.com/en/background/platforms#what-was-measured "component: platform-benchmarks")

| Metric | Node.js (Wasm + JSPI) | JVM (JDK 25 / Graal JIT) | GraalVM Native Image |
|---|---:|---:|---:|
| Ready after process start | 453 ms | 911 ms | **93 ms** |
| Resident memory after start | 121 MB | 262 MB | **35 MB** |
| Post list, 1 connection (median) | 0.66 ms | **0.45 ms** | 0.54 ms |
| Post list, 32 connections (req/s) | 2 214 | **36 618** | 12 929 |
| Sign-in (PBKDF2-SHA256, 600 000 rounds) | **64 ms** | 134 ms | 348 ms |

What the numbers reveal:

* **Single-request latency is sub-millisecond everywhere.** All three runtimes serve a PostgreSQL-backed list query in
  0.45–0.66 ms median latency.
* **Peak throughput belongs to the JVM.** Virtual threads fan out across every core while the Graal JIT optimizes hot
  paths with runtime profiles, delivering 36 618 req/s and the tightest p99 tail at 32 connections. Node.js runs on one
  event loop (~2 200 req/s). The native image delivers roughly one-third of JVM throughput without profile-guided
  optimization and under Serial GC (the only collector on Windows).
* **Cold start and memory belong to Native Image.** Ready to accept HTTP traffic with database schema verified in 93 ms
  at 35 MB resident memory — nearly 10× faster boot and 7.5× smaller footprint than HotSpot.
* **Bulk binary copying is a known bottleneck on Node.js Wasm.** Scala `Array[Byte]` instances in WebAssembly are not JS
  `Uint8Array`s, so copying bytes to Node.js buffers runs byte-by-byte at ~75 ns/byte (~10 ms for a 128 KB payload).
* **CPU-bound cryptography reflects each platform's engine.** Node.js delegates PBKDF2 to native OpenSSL (64 ms), beating
  both HotSpot (134 ms) and an unprofiled native image (348 ms).

## Which to choose

* **Choose the JVM** for high-concurrency backend services where throughput and tight tail latency under load outweigh
  memory footprint and cold-start time.
* **Choose a GraalVM native image** when density or cold startup dominate — scale-to-zero containers, memory-constrained
  edge instances, multi-tenant sidecars, and CLI tools. It handles substantial sustained load comfortably.
* **Choose Node.js (Wasm + JSPI)** when you want single-process server-side rendering of your Scala EE UI pages alongside
  your API (as the tutorial blog does), or when deploying into a JavaScript-native host. Offload large static binary
  assets to a CDN or reverse proxy.
* **Choose the browser** for interactive clients sharing the exact same models, validation rules, REST traits, and i18n
  catalogues as the server.

Because target selection is a build configuration rather than a rewrite, the tutorial blog compiles all three server
binaries from one shared backend module.

<!-- pages: written by docsSync -->

---

[← The decisions](decisions.md) · [Contents](../SUMMARY.md) · [Scala EE beside Jakarta EE →](jakarta-ee.md)
