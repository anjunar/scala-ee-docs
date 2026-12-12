package com.anjunar.scalaee.docs.ui

import org.scalajs.dom

/** Where the focus may go while a part of the page covers the rest: the search, and the navigation as a menu. */
private[ui] object Focus {

  private val Reachable = "a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]"

  /** What Tab reaches inside `container`, in order. */
  def reachable(container: dom.HTMLElement): Vector[dom.HTMLElement] = {
    val found = container.querySelectorAll(Reachable)
    (0 until found.length).toVector
      .map(found(_))
      .collect { case element: dom.HTMLElement if element.tabIndex >= 0 && element.getClientRects().length > 0 => element }
  }

  /** Tab goes round inside `container`: after its last element comes its first, before the first its last. */
  def keepIn(container: dom.HTMLElement, event: dom.KeyboardEvent): Unit =
    if (event.key == "Tab") {
      val elements = reachable(container)
      val index    = elements.indexWhere(_ eq dom.document.activeElement)
      if (elements.isEmpty) event.preventDefault()
      else if (event.shiftKey && index <= 0) { event.preventDefault(); elements.last.focus() }
      else if (!event.shiftKey && (index < 0 || index == elements.size - 1)) { event.preventDefault(); elements.head.focus() }
    }
}
