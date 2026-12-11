# Background

Why Scala EE is built the way it is. This section is being written.

## What it will hold

- **The decisions.** The ones that shape everything else: reflection at build time, proxies as generated source,
  properties as the model's fields, one REST contract for both sides, a closed world for native images.
- **The platforms.** What runs where, and what was measured: start-up, throughput and memory on the JVM, as a native
  image and on Node.js.
- **Scala EE beside Jakarta EE.** For a developer who knows Jakarta EE: what is the same, what is written differently
  in Scala, and what was left out on purpose.

Each member's repository has its architecture document with the decisions and the evidence behind them;
[the family](../start/family.md) introduces the members.
