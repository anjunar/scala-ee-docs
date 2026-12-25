package guides.ember

import com.anjunar.scalaee.ui.component.Runtime
import com.anjunar.scalaee.ui.ssr.{SsrRoot, UiServer}
import guides.ember.demo.EmberDemos

class DemoSuite extends munit.FunSuite:

  EmberDemos.names.foreach { name =>
    test(s"$name renders on the server") {
      val root = new SsrRoot()
      Runtime.mountRoot(EmberDemos.make(name, "/assets/harbour.svg"), root, UiServer.environment())
      assert(root.collectHtml().nonEmpty)
    }
  }
