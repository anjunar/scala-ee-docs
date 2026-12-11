package quickstart

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.rs.client.ClientBuilder
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.ui.browser.UiBrowser
import org.scalajs.dom

// #client
object Client:
  def main(args: Array[String]): Unit =
    val http  = ClientBuilder.newBuilder.register(JsonMapperFeature(JsonMapper.permitAll)).build()
    val tasks = http.target("/api").calls[TasksApi]
    UiBrowser.render(dom.document.getElementById("app"))(new TaskList(tasks))
// #client
