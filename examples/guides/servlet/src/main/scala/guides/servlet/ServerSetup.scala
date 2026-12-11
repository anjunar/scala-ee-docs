package guides.servlet

import com.anjunar.scalaee.http.ServerOptions
import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}

// #cdi
import com.anjunar.scalaee.servlet.cdi.{HttpServerCustomizer, ServerStartup}

/** Under Scala EE CDI: the server the extension starts at Startup, and a change to its builder. */
@Singleton object ServerSetup:
  @Produces def startup: ServerStartup = ServerStartup(port = 9000, packages = Seq("guides.servlet"))

  @Produces def timeouts: HttpServerCustomizer = _.setOption(ServerOptions.RequestTimeout, 30000)
// #cdi
