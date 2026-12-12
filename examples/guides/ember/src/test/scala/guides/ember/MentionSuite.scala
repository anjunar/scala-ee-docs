package guides.ember

import ember.editor.core.*
import ember.editor.richtext.RichText
import guides.ember.demo.*

class MentionSuite extends munit.FunSuite:

  test("a mention in every format") {
    // #mention
    val bench = Mentions.workbench("Ask [@Ada Lovelace](person:ada) about it.\n")
    assert(bench.content.contains("""<a href="/people/ada">@Ada Lovelace</a>"""))
    assert(bench.json.contains(""""type": "guides.mention/1""""))

    bench.caretAfter("about it.")
    bench.session.dispatch(RichText.InsertText, " Or ")
    bench.session.dispatch(MentionExtension.Mention, Person("grace", "Grace Hopper"))
    bench.session.dispatch(RichText.InsertText, "!")
    assertEquals(
      bench.markdown,
      "Ask [@Ada Lovelace](person:ada) about it. Or [@Grace Hopper](person:grace)!\n"
    )
    // #mention
  }
