# The tutorial's blog

The application of the tutorial (`content/en/tutorial/`): a copy of the project `scala-ee-blog-projekt` at its commit
22e9749, with the lines `// #label` that mark the code the chapters show, and comments that named the application it
was ported from taken out of those excerpts.

`examplesCheck` compiles every module, validates the server's CDI deployment and links the browser's program
(`check.sbt-commands`). To run the blog, see chapter 9: `npm ci`, `sbt --server -batch assets`, `npm start`, with a
PostgreSQL that `BLOG_DATABASE_URL` names.
