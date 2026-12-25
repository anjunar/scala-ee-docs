# What 1.2 brings, compiled

The code that the pages show for Scala EE 1.2. UI, Dev and Ember are on Maven Central; the versions of the others are the snapshots
that `sbt publishAllLocal` puts into the local Ivy repository, so this build is not part of `examplesCheck` until their 1.2 is
released: `sbt --server -Ddocs.unreleased=true examplesCheck` includes it.
