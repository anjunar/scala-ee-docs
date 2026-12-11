package guides.websocket

import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.security.authentication.mechanism.http.HttpAuthenticationMechanism
import com.anjunar.scalaee.security.servlet.Security

// #server-imports
import com.anjunar.scalaee.http.HttpServer
import com.anjunar.scalaee.servlet.container.{DeploymentInfo, Servlets}
import com.anjunar.scalaee.websocket.container.WebSocketDeploymentInfo
// #server-imports

object Main:
  // #deployment
  def deployment(mechanism: HttpAuthenticationMechanism): DeploymentInfo =
    val info = Servlets.deployment.setContextPath("/")
    WebSocketDeploymentInfo()
      .addEndpoint(Reflection.of[RoomSocket])
      .setIdleTimeout(120_000)                       // a quiet connection says goodbye with 1001 after two minutes
      .install(info)                                 // a DeploymentException names every problem of the endpoints
    Security.install(info, mechanism)                // the handshake has the caller, as every request does
  // #deployment

  // #server
  def server(port: Int, mechanism: HttpAuthenticationMechanism): HttpServer =
    val manager = Servlets.newContainer().addDeployment(deployment(mechanism))
    manager.deploy()
    HttpServer.builder.addHttpListener(port, "127.0.0.1").setHandler(manager.start()).build()
  // #server
