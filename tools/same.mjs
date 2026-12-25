// The two servers send the same: every page as Node.js renders it (npm run serve) and as the JVM does
// (sbt "appJVM/run 8141"), character by character but for the program that brings the page to life.
// Usage: node tools/same.mjs [origin on Node.js] [origin on the JVM]
import { loadSite } from "./site.mjs"

const [first = "http://localhost:8140", second = "http://localhost:8141"] = process.argv.slice(2)
const program = /<script data-ui-head="(?:boot|[^"]*remote[^"]*)"[^>]*><\/script>/g
const paths = [...(await loadSite()).paths()]
const asked = [...paths, "/no/such/page"]
const failures = []

const read = async (origin, path) => {
  const response = await fetch(origin + path)
  const html = await response.text()
  if ((html.match(program) ?? []).length !== 1) failures.push(`${origin}${path}: no program brings the page to life`)
  return `${response.status} ${html.replace(program, "")}`
}

for (let at = 0; at < asked.length; at += 16)
  await Promise.all(asked.slice(at, at + 16).map(async (path) => {
    const [one, other] = await Promise.all([read(first, path), read(second, path)])
    if (one === other) return
    let place = 0
    while (one[place] === other[place]) place++
    const part = (html) => html.slice(Math.max(0, place - 80), place + 80)
    failures.push(`${path} differs at ${place}:\n  ${part(one)}\n  ${part(other)}`)
  }))

if (failures.length) {
  failures.forEach((line) => console.error("FAIL " + line))
  process.exit(1)
}
console.log(`same: ${asked.length} documents of ${first} and ${second}`)
