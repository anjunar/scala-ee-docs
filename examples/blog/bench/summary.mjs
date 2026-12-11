// Tables from a bench.ps1 run: node bench/summary.mjs [target/bench]
// Per platform the mean of its runs: start, memory, first requests, then each row's rate and latencies.
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";

const dir = process.argv[2] ?? "target/bench";
const runs = readdirSync(dir).filter((f) => /^\d+-\w+\.server\.json$/.test(f)).map((f) => {
  const name = f.replace(".server.json", "");
  const server = JSON.parse(readFileSync(join(dir, f), "utf8").replace(/^﻿/, ""));
  const load = JSON.parse(readFileSync(join(dir, name + ".json"), "utf8"));
  return { name, platform: server.platform, server, load };
});
const platforms = ["node", "jvm", "native"].filter((p) => runs.some((r) => r.platform === p));
const of = (p) => runs.filter((r) => r.platform === p);
const mean = (xs) => xs.reduce((a, b) => a + b, 0) / xs.length;
const fmt = (x, d = 1) => (Number.isFinite(x) ? x.toFixed(d) : "–");
const label = { node: "Node.js", jvm: "JVM", native: "Native Image" };

console.log(`Runs: ${runs.map((r) => r.name).join(", ")}\n`);
console.log(`| | ${platforms.map((p) => label[p]).join(" | ")} |`);
console.log(`|---|${platforms.map(() => "---:").join("|")}|`);
const line = (title, f, d = 0) => console.log(`| ${title} | ${platforms.map((p) => fmt(mean(of(p).map(f)), d)).join(" | ")} |`);
line("ready after (ms)", (r) => r.server.readyMs);
line("memory after start (MB)", (r) => r.server.memoryAfterStartMB);
line("memory after load (MB)", (r) => r.server.memoryAfterLoadMB);
line("CPU for the start (ms)", (r) => r.server.startCpuMs);
for (const k of Object.keys(runs[0].load.cold)) line(`first ${k} (ms)`, (r) => r.load.cold[k], 1);
line("sign-in, PBKDF2 600000 (ms, median of 3)", (r) => r.load.login.map((s) => s.ms).sort((a, b) => a - b)[1], 0);

console.log(`\n| row | ${platforms.map((p) => `${label[p]} req/s | p50 | p99`).join(" | ")} |`);
console.log(`|---|${platforms.map(() => "---:|---:|---:").join("|")}|`);
for (const row of runs[0].load.rows) {
  const pick = (r) => r.load.rows.find((x) => x.scenario === row.scenario && x.connections === row.connections);
  const cells = platforms.map((p) => {
    const rows = of(p).map(pick);
    const bad = rows.reduce((s, x) => s + Object.entries(x.statuses).filter(([k]) => !k.startsWith("2")).reduce((a, [, v]) => a + v, 0), 0);
    return `${fmt(mean(rows.map((x) => x.perSecond)), 0)}${bad ? ` (${bad} non-2xx)` : ""} | ${fmt(mean(rows.map((x) => x.p50)), 2)} | ${fmt(mean(rows.map((x) => x.p99)), 2)}`;
  });
  console.log(`| ${row.scenario}, ${row.connections} conn. | ${cells.join(" | ")} |`);
}
console.log("\nPer run (req/s):");
for (const r of runs) console.log(`  ${r.name.padEnd(9)} ${r.load.rows.map((x) => `${x.scenario}/${x.connections}=${x.perSecond.toFixed(0)}`).join("  ")}`);
