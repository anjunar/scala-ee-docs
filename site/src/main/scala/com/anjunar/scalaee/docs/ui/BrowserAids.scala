package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.property.ReadOnlyProperty
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.setAttribute
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Island.island
import com.anjunar.scalaee.ui.html.{DocumentHead, HeadEntry}

/** What only the browser can do: the clipboard, the place on the page, the focus, a key that means nothing else. The
  * library's `docs.js` does it, in islands without a property: a page says what it wants by attributes, which its
  * document has before anything of the page is alive. So a page is the same in the browser and on a server, and what
  * every reader does needs no server.
  */
private[ui] object BrowserAids {

  /** Has the document load `docs.js` while the component is there. */
  def load(mount: DocsMount)(using AbstractComponent): Unit =
    DocumentHead.current.foreach(_.bind(HeadEntry.module(mount.file(DocsFiles.Aids))))

  /** The button that copies the code of the figure around it. */
  def copy()(using AbstractComponent): Unit = {
    val _ = island("doc-copy") {
      setAttribute("label", DocsMessages.copy)
      setAttribute("copied", DocsMessages.copied)
      setAttribute("failed", DocsMessages.copyFailed)
    }
  }

  /** Marks the heading the reader is at in the article's `.doc-toc`, and says how far they are in `--doc-progress`. */
  def reading()(using AbstractComponent): Unit = { val _ = island("doc-reading") {} }

  /** While it is active, the element around it covers the page: it has the focus, and what had it before gets it back.
    *
    * @param within the media query under which it can cover the page; `leave` is called when that no longer holds
    */
  def focus(active: ReadOnlyProperty[Boolean], within: String = "")(leave: => Unit)(using AbstractComponent): Unit = {
    val _ = island("doc-focus") {
      if (within.nonEmpty) {
        setAttribute("within", within)
        on("leave")(_ => leave)
      }
      setAttribute("active", active.map(_.toString))
    }
  }

  /** The keys of the search, Ctrl+K and the slash: they click the button around it, which may wake its page. */
  def searchKeys()(using AbstractComponent): Unit = { val _ = island("doc-search-keys") {} }

  /** Keeps the page shown in sight in the navigation around it.
    *
    * @param at    what is shown; it is brought into sight whenever that changes
    * @param steps how often the reader has stepped to another list, whose first entry gets the focus then
    */
  def navigationPlace(at: ReadOnlyProperty[String], steps: ReadOnlyProperty[Int])(using AbstractComponent): Unit = {
    val _ = island("doc-nav-place") {
      setAttribute("at", at)
      setAttribute("steps", steps.map(_.toString))
    }
  }
}
