package guides.ember.demo

// #imports
import ember.editor.core.*
import ember.editor.richtext.StandardMarks
// #imports

// #limit
final case class TooManyWords(words: Int, limit: Int) extends EditorError:
  def message                       = s"$words words, and $limit are allowed."
  override def path: DiagnosticPath = DiagnosticPath.Root

/** Refuses the commit that would go over the limit: the document stays as it was. */
final class WordLimit(limit: Int) extends Extension:
  val id = ExtensionId("guides.word-limit")

  override def contribute = ExtensionContributions(
    preCommitRules = Vector(PreCommitRule("guides.word-limit") { candidate =>
      val words = WordLimit.count(candidate.document)
      Option.when(candidate.documentChanged && words > limit)(TooManyWords(words, limit))
    })
  )

object WordLimit:
  def count(document: DocumentRead): Int =
    document.nodes.collect { case text: TextNode => text.text.split("\\s+").count(_.nonEmpty) }.sum
// #limit

// #transform
/** Two hyphens become a dash, in whatever way they came into the text. */
object Dashes extends Extension:
  val id = ExtensionId("guides.dashes")

  override def contribute = ExtensionContributions(transforms = Vector(Replace))

  private object Replace extends Transform[TextNode]:
    val name     = "guides.dashes"
    val nodeType = TextNode

    def transform(node: TextNode, scope: TransformScope): Unit =
      val at = node.text.indexOf("--")
      if at >= 0 && !node.marks.contains(StandardMarks.InlineCode.markId) then
        // runs again until no transform changes anything
        scope.spliceText(node.id, at, 2, "–")
// #transform

// #field
/** A value the session keeps beside the document: how many changes the user has made. */
object Edits extends StateField[Int]:
  val name    = "guides.edits"
  val initial = 0

  override def reduce(current: Int, candidate: CommitCandidate): Either[EditorError, Int] =
    val counts = candidate.documentChanged && candidate.meta.origin == Origin.User
    Right(if counts then current + 1 else current)

object EditCounter extends Extension:
  val id                  = ExtensionId("guides.edit-counter")
  override def contribute = ExtensionContributions(fields = Vector(Edits))
// #field
