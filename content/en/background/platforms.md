# The platforms

One code base, four places to run it: the JVM, a GraalVM native image, Node.js and the browser. This page says how
each runs the family, what was measured, and which to choose when.

## How each platform runs the family

| Platform | How | Waiting for I/O |
|---|---|---|
| JVM | JDK 25; on Oracle GraalVM with the Graal JIT | a virtual thread per request blocks |
| Native image | GraalVM `native-image` of the JVM build, without reachability metadata; Serial GC on Windows | as on the JVM |
| Node.js | Scala.js linked to WebAssembly with JSPI, one event loop | the request suspends on a promise; the loop serves others |
| Browser | Scala.js linked to JavaScript or WebAssembly | futures, never blocking |

The JVM and the native image are the same program; the image is built from the JVM's class path. Node.js and the
browser are Scala.js programs, and differ from the JVM only in the few objects that reach the platform: the database
driver, sockets, files, cryptography. Reflection, CDI and Mail are also built for Scala Native.
[Where each member runs](../start/family.md#where-each-member-runs) lists the members per platform.

## What was measured

The tutorial's blog was measured on all three server platforms alike, on one machine (i7-14700KF, Windows 11), against
the same PostgreSQL, with the server on the performance cores and the load generator on the efficiency cores. The
[last chapter of the tutorial](../tutorial/platforms.md#what-was-measured) has the tables; in short:

| | Node.js | JVM | Native image |
|---|---:|---:|---:|
| ready after the start | 453 ms | 911 ms | 93 ms |
| memory after the start | 121 MB | 262 MB | 35 MB |
| post list, 1 connection, median | 0.66 ms | 0.45 ms | 0.54 ms |
| post list, 32 connections, requests per second | 2 214 | 36 618 | 12 929 |
| sign-in (PBKDF2-SHA256, 600 000 rounds) | 64 ms | 134 ms | 348 ms |

* **Latency** of one request is close on all three: half a millisecond to under a millisecond for a request that
  reads the database.
* **Throughput** is the JVM's: it spreads requests over every core with virtual threads and compiles the hot paths
  with profiles; under 32 connections its 99th percentile is also the shortest. Node.js serves on one event loop and
  stays near 2 000 requests per second. The native image reaches about a third of the JVM: no profile-guided
  compilation, and Serial GC, which stops every thread.
* **Start and memory** are the native image's: ready in a tenth of a second with 35 MB.
* **Bytes on Node.js** cost about 75 ns each: Scala's arrays in WebAssembly are not typed arrays, and copying them to
  Node.js's buffers goes byte by byte. A 128 KB file takes 10 ms to send.
* **Cryptography** follows the platform's own: Node.js's OpenSSL derives a password fastest, the native image slowest.

## Which to choose

* **The JVM** for a server under load: the most requests per second and the shortest tails under many
  connections, at the cost of a slower start and more memory.
* **A native image** where start and memory count: many small instances, instances that start on demand, a command
  line tool. It serves a moderate load well.
* **Node.js** where the server renders the browser's pages in the same process, as the blog does, or where a
  JavaScript environment is given. Keep large files off it, or serve them from elsewhere.
* **The browser** for the client: the same model, contracts, constraints and translations as the server.

The choice is a build setting, not a rewrite: the blog builds all three servers from one module.

<!-- pages: written by docsSync -->

---

[← The decisions](decisions.md) · [Contents](../SUMMARY.md) · [Scala EE beside Jakarta EE →](jakarta-ee.md)
