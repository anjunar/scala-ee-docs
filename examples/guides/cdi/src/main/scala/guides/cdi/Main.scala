package guides.cdi

// #main
import com.anjunar.scalaee.cdi.se.SeContainerInitializer

object Main:
  def main(args: Array[String]): Unit =
    val container = SeContainerInitializer().initialize() // discovers, validates and starts
    try println(container.select[Greeter].get.greet())    // Hello, Scala EE!
    finally container.close()
// #main
