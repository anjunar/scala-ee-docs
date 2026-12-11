// The blog's load test: the same requests against a running server on any platform, with keep-alive connections from
// worker threads. Started by bench.ps1, which pins it to the E-cores and the server to the P-cores.
//
//   node bench/load.mjs <base> <out.json> [warmupSeconds] [seconds]
//
// BLOG_ADMIN_EMAIL and BLOG_ADMIN_PASSWORD sign in for the editorial row and the login row; they are never printed.
// Rows: one request each right after the start (cold), then per scenario a warm-up at the higher concurrency and two
// measured stretches, one connection and many. Pages are rendered on the server only on Node.js; elsewhere the same
// address answers the application's shell, so their rows compare different work.
import http from "node:http";
import { writeFileSync } from "node:fs";
import { Worker, isMainThread, parentPort, workerData } from "node:worker_threads";
import os from "node:os";

const latencies = () => ({ data: new Float64Array(1 << 16), size: 0 });
function push(store, value) {
  if (store.size === store.data.length) {
    const bigger = new Float64Array(store.data.length * 2);
    bigger.set(store.data);
    store.data = bigger;
  }
  store.data[store.size++] = value;
}

function request(agent, url, method, headers, body) {
  return new Promise((resolve) => {
    const started = process.hrtime.bigint();
    const req = http.request(url, { agent, method, headers }, (res) => {
      const chunks = [];
      res.on("data", (c) => chunks.push(c));
      res.on("end", () =>
        resolve({ status: res.statusCode, ms: Number(process.hrtime.bigint() - started) / 1e6, headers: res.headers, body: Buffer.concat(chunks) })
      );
      res.on("error", () => resolve({ status: 0, ms: Number(process.hrtime.bigint() - started) / 1e6 }));
    });
    req.on("error", () => resolve({ status: 0, ms: Number(process.hrtime.bigint() - started) / 1e6 }));
    if (body) req.write(body);
    req.end();
  });
}

// A cookie jar: later cookies replace earlier ones of the same name (the session is renewed at the sign-in).
function cookiesOf(...responses) {
  const jar = new Map();
  for (const res of responses)
    for (const c of res.headers?.["set-cookie"] ?? []) {
      const pair = c.split(";")[0];
      jar.set(pair.slice(0, pair.indexOf("=")), pair);
    }
  return [...jar.values()].join("; ");
}

async function login(agent, base) {
  const session = await request(agent, base + "/service/auth/session", "GET", {});
  const cookie = cookiesOf(session);
  const { csrfToken } = JSON.parse(session.body.toString());
  const body = JSON.stringify({ email: process.env.BLOG_ADMIN_EMAIL, password: process.env.BLOG_ADMIN_PASSWORD });
  const res = await request(agent, base + "/service/auth/login", "POST",
    { cookie, "x-csrf-token": csrfToken, "content-type": "application/json", "content-length": Buffer.byteLength(body) }, body);
  return { res, cookie: cookiesOf(session, res) };
}

if (!isMainThread) {
  // One worker: `connections` loops until the deadline, each on its own keep-alive socket.
  const { base, scenario, connections, millis } = workerData;
  const agent = new http.Agent({ keepAlive: true, maxSockets: connections });
  const store = latencies();
  const statuses = {};
  const deadline = Date.now() + millis;
  const loop = async () => {
    while (Date.now() < deadline) {
      let result;
      if (scenario.kind === "login") result = (await login(agent, base)).res;
      else result = await request(agent, base + scenario.path, "GET", scenario.headers ?? {});
      if (Date.now() > deadline) break;
      push(store, result.ms);
      statuses[result.status] = (statuses[result.status] ?? 0) + 1;
    }
  };
  await Promise.all(Array.from({ length: connections }, loop));
  agent.destroy();
  const data = store.data.slice(0, store.size);
  parentPort.postMessage({ data, statuses }, [data.buffer]);
} else {
  const [base, out, warmupArg, secondsArg] = process.argv.slice(2);
  const warmup = Number(warmupArg ?? 8) * 1000;
  const measured = Number(secondsArg ?? 8) * 1000;
  const agent = new http.Agent({ keepAlive: true, maxSockets: 1 });
  const { res: signedIn, cookie } = await login(agent, base);
  if (signedIn.status !== 200) throw new Error("login failed: " + signedIn.status);
  const probe = await request(agent, base + "/service/editorial/posts?limit=1", "GET", { cookie });
  if (probe.status !== 200) throw new Error("the sign-in's cookie is refused: " + probe.status);
  const scenarios = [
    { name: "health", path: "/service/health/live", levels: [1, 32] },
    { name: "posts", path: "/service/blog/posts?limit=10", levels: [1, 32] },
    { name: "post", path: "/service/blog/posts/hello-node?locale=en", levels: [1, 32] },
    { name: "editorial", path: "/service/editorial/posts?limit=10", headers: { cookie }, levels: [1, 32] },
    { name: "static", path: "/style.css", levels: [1, 32] },
    { name: "font", path: "/material-icons.woff2", levels: [1, 32] },
    { name: "page", path: "/en", levels: [1, 8] },
    { name: "post page", path: "/en/posts/hello-node", levels: [1, 8] }
  ];

  const run = (scenario, connections, millis) => {
    const workers = Math.min(8, connections);
    const share = Array.from({ length: workers }, (_, i) => Math.floor(connections / workers) + (i < connections % workers ? 1 : 0));
    return Promise.all(share.map((n) => new Promise((resolve, reject) => {
      const w = new Worker(new URL(import.meta.url), { workerData: { base, scenario, connections: n, millis } });
      w.once("message", resolve);
      w.once("error", reject);
    }))).then((parts) => {
      const all = new Float64Array(parts.reduce((s, p) => s + p.data.length, 0));
      let at = 0;
      const statuses = {};
      for (const p of parts) {
        all.set(p.data, at);
        at += p.data.length;
        for (const [k, v] of Object.entries(p.statuses)) statuses[k] = (statuses[k] ?? 0) + v;
      }
      all.sort();
      const q = (p) => (all.length ? all[Math.min(all.length - 1, Math.floor(p * all.length))] : NaN);
      return {
        connections, requests: all.length, perSecond: all.length / (millis / 1000),
        p50: q(0.5), p90: q(0.9), p99: q(0.99), max: all.length ? all[all.length - 1] : NaN, statuses
      };
    });
  };

  const results = { base, cpus: os.cpus().length, cold: {}, rows: [] };
  // Cold: the first request of each kind after the start (the login above came first).
  results.cold.login = signedIn.ms;
  for (const s of scenarios.filter((s) => s.kind !== "login")) {
    const r = await request(agent, base + s.path, "GET", s.headers ?? {});
    results.cold[s.name] = r.ms;
    console.log(`cold ${s.name.padEnd(10)} ${r.status} ${r.ms.toFixed(1)} ms`);
  }
  agent.destroy();
  for (const s of scenarios) {
    const millis = (s.seconds ?? measured / 1000) * 1000;
    await run(s, s.levels[1], s.kind === "login" ? 2000 : warmup);
    for (const c of s.levels) {
      const row = { scenario: s.name, ...(await run(s, c, millis)) };
      results.rows.push(row);
      const bad = Object.entries(row.statuses).filter(([k]) => !k.startsWith("2")).map(([k, v]) => `${k}:${v}`).join(" ");
      console.log(`${s.name.padEnd(10)} c=${String(c).padStart(2)} ${row.perSecond.toFixed(0).padStart(7)}/s  p50 ${row.p50.toFixed(2)}  p90 ${row.p90.toFixed(2)}  p99 ${row.p99.toFixed(2)}  max ${row.max.toFixed(1)} ms ${bad}`);
    }
  }
  // Sign-ins: the server's limiter allows five per address and minute, so three in a row after the first; each derives
  // the password (PBKDF2-SHA256, 600000 rounds).
  results.login = [];
  for (let i = 0; i < 3; i++) {
    const one = new http.Agent({ keepAlive: true, maxSockets: 1 });
    const { res } = await login(one, base);
    one.destroy();
    results.login.push({ status: res.status, ms: res.ms });
  }
  console.log("login      " + results.login.map((s) => `${s.status} ${s.ms.toFixed(1)} ms`).join(", "));
  writeFileSync(out, JSON.stringify(results, null, 2));
}
