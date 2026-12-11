// The browser's entry: the site's module hydrates the page the server rendered. `docsReady` settles when it has.
import { boot } from "./assets/main.js"

window.docsReady = boot()
window.docsReady.catch((error) => console.error("The page did not start:", error))
