# The blog on Node.js, the JVM and a native image

The same server code (`backend/src/main/scala`) runs on three platforms; only the platform objects differ
(`backend/src/main/scalajs`, `backend/src/main/scalajvm`). This folder measures them alike.

| Platform | How it runs | Database | Pages (`/en`, `/en/posts/…`) |
|---|---|---|---|
| Node.js 26.4 | Scala.js 1.23, WebAssembly with JSPI, `fullLinkJS` (`sbt assetsRelease`), one event loop | node-postgres | rendered on the server (the frontend module in the same process) |
| JVM | Oracle GraalVM 25.3.4.1 (JDK 25, Graal JIT), default heap, a virtual thread per request | pgJDBC | the application's shell; the browser renders |
| Native image | GraalVM native-image of the JVM build, `-O2`, Serial GC (the only one on Windows) | pgJDBC | the shell, as on the JVM |

Scala Native is not measured: of the family only Reflection, CDI and Annotation are built for it; Servlet, JAX-RS, the
JSON mapper, Validation, the ORM, Security and Mail are not, and there is no PostgreSQL driver for it.

## Running

```powershell
sbt --server -batch "assetsRelease; jvmClasspath"
.\bench\native-image.ps1
.\bench\startup.ps1 -AdminEnv <file with BLOG_ADMIN_EMAIL and BLOG_ADMIN_PASSWORD>
.\bench\bench.ps1   -AdminEnv <same file>
node bench\summary.mjs target\bench
```

Both scripts hold `IdeaProjects\LOADRUN.lock` while they run, pin the server to the P-cores (0xFFFF) and the load
generator (`load.mjs`, eight worker threads, keep-alive) to the E-cores (0xFFF0000), and use the laboratory PostgreSQL
19 on 127.0.0.1:54329 with 32 connections per server (`BLOG_DATABASE_POOL`). `bench.ps1` runs the platforms
alternately (node, jvm, native, native, jvm, node) and logs every other process above half a processor
(`target/bench/foreign.txt`).

## Results of 2026-12-11 (i7-14700KF, Windows 11)

### Start (`startup.ps1`, five starts each, median)

Time from the process's start to its line "Scala EE Blog on …" (schema checked, administrator present, port open).

| | Node.js | JVM | Native image |
|---|---:|---:|---:|
| to ready | 453 ms (327–470) | 911 ms (904–1032) | 93 ms (65–110) |
| processor time for it | 422 ms | 2578 ms | 31 ms |
| memory after the start | 121 MB | 262 MB | 35 MB |

### First requests after the start (`bench.ps1`, mean of two runs)

| | Node.js | JVM | Native image |
|---|---:|---:|---:|
| `GET /service/blog/posts?limit=10` | 3.1 ms | 8.3 ms | 1.5 ms |
| `GET /service/blog/posts/hello-node` | 9.9 ms | 21.1 ms | 5.1 ms |
| first page | 292 ms (loads the 11 MB page module) | 1.6 ms (shell) | 1.2 ms (shell) |
| sign-in (PBKDF2-SHA256, 600000 rounds; median of three) | 64 ms | 134 ms | 348 ms |

### Under load (`bench.ps1`, 8 s warm-up and 8 s per row, mean of two runs)

| Row | Node.js req/s | p50 ms | p99 ms | JVM req/s | p50 ms | p99 ms | Native req/s | p50 ms | p99 ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| health, 1 connection | 4239 | 0.20 | 0.50 | 7562 | 0.10 | 0.30 | 6110 | 0.12 | 0.37 |
| health, 32 | 9274 | 3.25 | 5.39 | 89275 | 0.32 | 0.66 | 33095 | 0.38 | 8.03 |
| post list, 1 | 1363 | 0.66 | 1.64 | 1511 | 0.45 | 2.55 | 1257 | 0.54 | 2.98 |
| post list, 32 | 2214 | 14.13 | 19.00 | 36618 | 0.54 | 3.63 | 12929 | 0.66 | 7.29 |
| one post, 1 | 1143 | 0.77 | 2.19 | 961 | 0.73 | 3.97 | 1057 | 0.79 | 2.86 |
| one post, 32 | 2335 | 13.39 | 17.70 | 21470 | 0.90 | 5.19 | 7258 | 1.06 | 9.42 |
| editorial list (signed in), 1 | 1099 | 0.84 | 1.88 | 1386 | 0.55 | 2.67 | 1065 | 0.64 | 2.94 |
| editorial list, 32 | 1608 | 19.59 | 25.74 | 29110 | 0.67 | 4.64 | 8685 | 0.82 | 6.92 |
| `style.css` (13.7 KB), 1 | 641 | 1.50 | 1.96 | 4714 | 0.18 | 0.38 | 3437 | 0.22 | 0.41 |
| `style.css`, 32 | 758 | 41.77 | 48.92 | 21640 | 1.42 | 2.04 | 8561 | 1.47 | 6.92 |
| icon font (128 KB), 1 | 95 | 10.25 | 15.89 | 2631 | 0.31 | 0.61 | 1368 | 0.39 | 1.52 |
| icon font, 32 | 98 | 323.68 | 347.25 | 5351 | 4.75 | 30.33 | 2177 | 4.42 | 460.38 |
| page `/en`, 1 | 62 | 15.79 | 29.37 | 5390* | 0.16 | 0.30 | 3848* | 0.18 | 0.35 |
| page `/en`, 8 | 284 | 27.73 | 34.73 | 33137* | 0.21 | 0.36 | 10421* | 0.25 | 0.58 |
| post page, 1 | 66 | 15.45 | 31.73 | 5377* | 0.16 | 0.34 | 3596* | 0.19 | 0.34 |
| post page, 8 | 318 | 24.61 | 36.49 | 32618* | 0.21 | 0.37 | 8186* | 0.25 | 0.84 |

\* the shell (626 bytes), not a rendered page: different work.

Memory after the load: Node.js 958 MB, JVM 5761 MB, native image 1370 MB. These follow the collectors' defaults (the
JVM may grow to a quarter of the 32 GB, the native image's Serial GC to 80 %), not what the server needs. All answers
were 2xx. Run 3 (native) ran beside a Windows update (TiWorker up to 5 processors); run 4 (native) did not and came
out alike.

### Reading

- **One connection** (latency): for the database rows the three are close (0.45 to 0.8 ms median); the JVM is fastest,
  Node.js and the native image follow.
- **32 connections** (throughput): Node.js serves on one event loop and stays at about 2 000 requests per second with
  the database; the JVM spreads over the 16 P-cores (17 to 36 times Node.js); the native image reaches about a third
  of the JVM, with longer tails (Serial GC stops all threads, no JIT profile).
- **Start**: the native image is ready in under 0.1 s with 35 MB, Node.js in 0.45 s, the JVM in 0.9 s.
- **Bytes on Node.js**: every byte of a file or answer costs about 75 ns (13.7 KB 1.5 ms, 128 KB 10 ms). Scala arrays
  in WebAssembly are not typed arrays, and the Scala.js library converts `Array[Byte]` to `Uint8Array` and back in a
  loop, one JavaScript call per byte (`array2typedArrayImpl`); Servlet's Node engine (`NodeEngine.toJS`/`toScala`) and
  the blog's `Bytes.fromUint8` go through it.
- **Pages on Node.js**: about 15 ms per rendered page; the first one loads the page module (about 0.3 s).
- **Sign-in**: Node.js's OpenSSL derives the password in 64 ms, the JVM in 134 ms, the native image in 348 ms.
