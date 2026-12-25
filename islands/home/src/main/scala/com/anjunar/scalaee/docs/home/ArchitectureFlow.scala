package com.anjunar.scalaee.docs.home

import com.anjunar.scalaee.docs.ui.CodeRuns
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, ariaPressed, ariaPressed_=, role, role_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

/** Interactive "One model, five consumers" architectural diagram for the landing page. Selecting a layer highlights the
  * exact lines of the shared Scala 3 model and REST contract that layer reads, explains what is verified at build time
  * vs. run time, and notes which runtime machinery it replaces.
  */
final class ArchitectureFlow(pages: String) extends ElementComponent {
  val tagName = "figure"

  private val selected = Property(0)

  override def compose(): Unit = {
    val active = selected.map(ArchitectureFlow.layers)
    render(this) {
      classes = "doc-flow"
      role = "group"
      ariaLabel = "How one shared model and contract feed five layers of Scala EE"

      div {
        classes = "doc-flow__tabs"
        role = "toolbar"
        ariaLabel = "Inspect a layer"
        ArchitectureFlow.layers.zipWithIndex.foreach { (layer, index) =>
          button(layer.name) {
            buttonType("button")
            classes = "doc-flow__tab"
            ariaPressed = selected.map(_ == index)
            classIf("is-active", selected.map(_ == index))
            onClick(_ => selected.set(index))
          }
        }
      }

      div {
        classes = "doc-flow__body"

        div {
          classes = "doc-flow__code"
          div {
            classes = "doc-flow__pane-head"
            span { classes = "doc-flow__pane-title"; text("shared / Task.scala & TasksApi.scala") {} }
            span { classes = "doc-flow__pane-tag"; text("Compiled for JVM + Scala.js") {} }
          }
          tag("pre") {
            tag("code") {
              classes = "language-scala"
              ArchitectureFlow.codeLines.zipWithIndex.foreach { (line, lineIndex) =>
                span {
                  classes = "doc-flow__line"
                  classIf("is-focus", active.map(_.focusLines.contains(lineIndex)))
                  classIf("is-dim", active.map(l => !l.focusLines.contains(lineIndex)))
                  if (line.isEmpty) text("\n") {}
                  else {
                    CodeRuns.of(line, "scala").foreach { (kind, value) =>
                      if (kind.isEmpty) text(value) {}
                      else span { classes = kind; text(value) {} }
                    }
                    text("\n") {}
                  }
                }
              }
            }
          }
        }

        div {
          classes = "doc-flow__detail"
          div {
            classes = "doc-flow__pane-head"
            span { classes = "doc-flow__pane-title"; text(active.map(_.role)) {} }
            span { classes = "doc-flow__pane-tag"; text(active.map(_.platforms)) {} }
          }
          div {
            classes = "doc-flow__facts"
            div {
              classes = "doc-flow__fact"
              span { classes = "doc-flow__fact-k"; text("Reads") {} }
              paragraph { classes = "doc-flow__fact-v"; text(active.map(_.reads)) {} }
            }
            div {
              classes = "doc-flow__fact"
              span { classes = "doc-flow__fact-k"; text("Verified in build") {} }
              paragraph { classes = "doc-flow__fact-v"; text(active.map(_.buildCheck)) {} }
            }
            div {
              classes = "doc-flow__fact"
              span { classes = "doc-flow__fact-k"; text("At run time") {} }
              paragraph { classes = "doc-flow__fact-v"; text(active.map(_.runtime)) {} }
            }
            div {
              classes = "doc-flow__fact"
              span { classes = "doc-flow__fact-k"; text("Replaces") {} }
              paragraph { classes = "doc-flow__fact-v"; text(active.map(_.replaces)) {} }
            }
          }
          div {
            classes = "doc-flow__foot"
            ArchitectureFlow.layers.zipWithIndex.foreach { (layer, index) =>
              routerLink(pages + layer.guide, activeClass = "is-within") {
                classes = "doc-flow__link"
                classIf("is-shown", selected.map(_ == index))
                text(s"Read the ${layer.name} guide →") {}
              }
            }
          }
        }
      }
    }
  }
}

object ArchitectureFlow {
  private final case class Layer(
      name: String,
      role: String,
      platforms: String,
      focusLines: Set[Int],
      reads: String,
      buildCheck: String,
      runtime: String,
      replaces: String,
      guide: String
  )

  // Matches examples/quickstart Task.scala and TasksApi.scala verbatim.
  private val codeLines: Vector[String] = Vector(
    "@reflect",                                        // 0
    "class Task:",                                     // 1
    "  @NotBlank @Size(max = 80)",                     // 2
    "  val title = Property(\"\")",                    // 3
    "  val done  = Property(false)",                   // 4
    "",                                                // 5
    "@Path(\"/tasks\")",                               // 6
    "trait TasksApi:",                                 // 7
    "  @GET @Produces(\"application/json\")",          // 8
    "  def list(): Future[Seq[Task]]",                 // 9
    "  @POST @Consumes(\"application/json\")",         // 10
    "  @Produces(\"application/json\")",               // 11
    "  def add(task: Task): Future[Task]"              // 12
  )

  private val layers: Vector[Layer] = Vector(
    Layer(
      name = "Reflection",
      role = "Build-time TASTy descriptors",
      platforms = "JVM · Native · Node.js · Browser",
      focusLines = Set(0, 1, 3, 4, 6, 7),
      reads = "@reflect and every family annotation (@NotBlank, @Path, @ApplicationScoped) as closed-world roots.",
      buildCheck = "Generates ordinary Scala descriptors and proxies from TASTy; flags inaccessible private members (R117) at compile time.",
      runtime = "Zero java.lang.reflect, zero classpath scanning, zero GraalVM reachability JSON; ~400 bytes per described member.",
      replaces = "java.lang.reflect, Jandex classpath scans, and Byte Buddy / Javassist proxy generation.",
      guide = "/guides/reflection"
    ),
    Layer(
      name = "Validation",
      role = "Single-source constraints",
      platforms = "Server + Browser",
      focusLines = Set(1, 2, 3),
      reads = "@NotBlank and @Size(max = 80) directly on Property[String] through PropertyValueAccess.",
      buildCheck = "validationCheck catches mismatched types, broken cross-property names, JS-incompatible regexes, and missing message keys.",
      runtime = "The server returns 400 with RFC 9457 problem details; the browser's form renders the exact same localized message as the user types.",
      replaces = "Duplicated server Hibernate Validator rules and hand-maintained TypeScript/Zod form schemas.",
      guide = "/guides/validation"
    ),
    Layer(
      name = "JSON Mapper",
      role = "Views, merges & field policies",
      platforms = "JVM · Native · Node.js · Browser",
      focusLines = Set(0, 1, 3, 4, 8, 10, 11),
      reads = "Logical Property members from Reflection's registry; writes typed views and merges documents into existing objects.",
      buildCheck = "Closed world: instantiates only declared model types, never arbitrary class names from an untrusted payload.",
      runtime = "Collects every type mismatch and constraint violation in one pass, enforces per-property read/write policies, and validates before applying.",
      replaces = "Jackson/JSON-B DTO proliferation, @JsonView boilerplate, and manual patch merging.",
      guide = "/guides/json-mapper"
    ),
    Layer(
      name = "JAX-RS",
      role = "One trait for server & client",
      platforms = "Server (JVM/Native/Node) + Browser client",
      focusLines = Set(6, 7, 8, 9, 10, 11, 12),
      reads = "@Path, @GET, @POST, media types, and typed entity parameters directly from trait TasksApi.",
      buildCheck = "Deployment checks catch conflicting routes, unconvertible parameters, and broken CDI injections before startup.",
      runtime = "The server implements TasksApi; the browser calls target.calls[TasksApi](_.add(task)) over fetch with full Scala type checking.",
      replaces = "OpenAPI code generators, drifted REST clients, and duplicated route declarations.",
      guide = "/guides/jax-rs"
    ),
    Layer(
      name = "UI & ORM",
      role = "Reactive forms & 1-statement SQL",
      platforms = "Browser · SSR · JavaFX · PostgreSQL/SQLite",
      focusLines = Set(1, 2, 3, 4),
      reads = "Property holders on the exact same class — bound to form controls on the client and mapped to columns on the server.",
      buildCheck = "ormValidate verifies entity mappings without a database; UI form selectors like input(_.title) are verified by the compiler.",
      runtime = "UI updates only the bound DOM text node; ORM diffs the aggregate against its snapshot and issues one version-guarded SQL statement.",
      replaces = "Virtual DOM diffing, client-side form copies, Hibernate runtime proxies, and implicit flush-on-commit.",
      guide = "/guides/ui"
    )
  )
}
