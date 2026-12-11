package com.anjunar.blog.server.web

import com.anjunar.blog.server.ServerConfig
import com.anjunar.scalaee.cdi.inject.{Inject, Singleton}

/** The pages are a Scala.js module; the JVM and its native image have no JavaScript engine here, so they answer the
  * application's shell and the browser renders the page (as for the private pages on every platform).
  */
@Singleton
class PageRenderer @Inject() (config: ServerConfig):
  def available: Boolean = false

  def render(url: String): RenderedPage =
    throw new UnsupportedOperationException("Pages are rendered on the server only on Node.js")
