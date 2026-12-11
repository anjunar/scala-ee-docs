package com.anjunar.blog.server.web

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import scala.scalajs.js.wasm.JSPI.allowOrphanJSAwait

import com.anjunar.blog.server.ServerConfig
import com.anjunar.blog.server.platform.Direct
import com.anjunar.scalaee.cdi.inject.{Inject, Singleton}

@js.native
@JSImport("node:url", JSImport.Namespace)
private object NodeUrl extends js.Object:
  def pathToFileURL(path: String): js.Dynamic = js.native

/** The pages' module for the server (the frontend linked for Node.js): `renderPage(url, apiOrigin, publicOrigin)` answers a promise of
  * `{html, status}`. It reads the API over HTTP from this very server, as the original's GraalJS renderer did; on Node.js
  * the call waits in direct style while the event loop serves the API's requests.
  */
@Singleton
class PageRenderer @Inject() (config: ServerConfig):
  private var module: Option[js.Dynamic] = None
  private var active                     = 0

  def available: Boolean = config.ssrModule.isDefined

  def render(url: String): RenderedPage =
    require(url.startsWith("/") && !url.startsWith("//") && url.length <= 4096)
    if active >= 8 then return RenderedPage("The page is temporarily unavailable.\n", 503)
    active += 1
    try
      val loaded = module.getOrElse {
        val path  = config.ssrModule.get
        val value = Direct.await(js.`import`[js.Dynamic](NodeUrl.pathToFileURL(path).href.asInstanceOf[String]))
        module = Some(value)
        value
      }
      // #render-node
      val origin = s"http://127.0.0.1:${config.port}"
      val result = Direct.await(loaded.renderPage(url, origin, config.publicOrigin).asInstanceOf[js.Promise[js.Dynamic]])
      RenderedPage(result.html.asInstanceOf[String], result.status.asInstanceOf[Int])
      // #render-node
    finally active -= 1
