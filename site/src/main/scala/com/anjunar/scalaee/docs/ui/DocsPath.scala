package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.property.ReadOnlyProperty
import com.anjunar.scalaee.ui.router.{Router, RouterConfig}

/** The path an application shows, as its router has it, and known from the first moment on: a router learns its path
  * when it is mounted, which is after the header and the navigation beside it. They are built from the path, so without
  * it the browser would first build the navigation of the start page and not find it in the server's HTML.
  */
object DocsPath {

  /** @param url    the URL the application was started with, as the router was given it
    * @param config the router's configuration, for the base path
    * @param locale the language the application starts in: its code is the first part of a path that names a language
    */
  def of(router: Router, url: String, config: RouterConfig, locale: String): ReadOnlyProperty[String] = {
    val start = pathOf(url, config.normalizedBasePath, locale)
    // A router that is not mounted yet shows "/" and has matched no route; a mounted one has matched the start page.
    router.state.map(state => if (state.matches.isEmpty && state.browserPath == "/") start else state.path)
  }

  private[ui] def pathOf(url: String, base: String, locale: String): String = {
    val path = url.replaceFirst("^https?://[^/]+", "").takeWhile(char => char != '?' && char != '#')
    def below(prefix: String, whole: String): String =
      if (whole == prefix) "" else if (whole.startsWith(prefix + "/")) whole.substring(prefix.length) else whole
    val bare = below(s"/$locale", below(base, path)).replaceAll("/+$", "")
    if (bare.isEmpty) "/" else bare
  }
}
