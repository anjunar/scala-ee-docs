package example

import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.idiomatic.JsonBindings
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.model.ResourceMethod
import com.anjunar.scalaee.rs.runtime.RestApplication
import com.anjunar.scalaee.rs.runtime.spi.{InstanceFactory, Lease}
import com.anjunar.scalaee.rs.testkit.RestTestKit
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.ssr.UiServer
import java.util.UUID

object Main:
  def main(args: Array[String]): Unit =
    val container = SeContainerInitializer().initialize()
    try
      val service = container.select[TasksApi].get
      val instances = new InstanceFactory:
        override def makesResources: Boolean = true
        override def lease(method: ResourceMethod): Lease = new Lease:
          def instance: Any = service
          def release(): Unit = ()
      val mapper = JsonBindings.install(JsonMapper.builder.access(AccessControl.permitAll)).build()
      val server = RestTestKit.deploy(RestApplication.builder.discover().instances(instances).register(JsonMapperFeature(mapper)))
      val client = server.clientBuilder.register(JsonMapperFeature(mapper)).build()
      val task = Task("Guide", 2, new UUID(0L, 1L))
      try
        val calls = client.target(server.baseUri).calls[TasksApi]
        val saved = server.engine.await(calls(_.create(task)))
        assert(saved.version == 0L)
        assert(server.engine.await(calls(_.read(task.id))) == saved)
        container.select[Database].get.session { demonstrate(saved) }
      finally client.close()
      val page = new ElementComponent:
        val tagName = "main"
        override def compose(): Unit = render(this) { editor(task); () }
      assert(UiServer.renderToString()(page).contains("Guide"))
    finally container.close()
    println("Scala EE 2.0 Idiomatic example passed")
