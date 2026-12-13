package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.ui.i18n.{CatalogEntry, I18n, I18nLocale, MessageCatalog, RuntimeMessage, i18n}

/** The texts of the documentation's own controls, and their German translations for an application whose catalogue
  * takes them in (`DocsMessages.entries`). The pages themselves are translated as files, `content/<locale>`.
  */
object DocsMessages {
  val copy: RuntimeMessage            = i18n"Copy"
  val copied: RuntimeMessage          = i18n"Copied"
  val copyFailed: RuntimeMessage      = i18n"Copy failed"
  val onThisPage: RuntimeMessage      = i18n"On this page"
  val previous: RuntimeMessage        = i18n"Previous"
  val next: RuntimeMessage            = i18n"Next"
  val documentation: RuntimeMessage   = i18n"Documentation"
  val pagination: RuntimeMessage      = i18n"Previous and next page"
  val linkToSection: RuntimeMessage   = i18n"Link to this section"
  val note: RuntimeMessage            = i18n"Note"
  val tip: RuntimeMessage             = i18n"Tip"
  val important: RuntimeMessage       = i18n"Important"
  val warning: RuntimeMessage         = i18n"Warning"
  val moduleMap: RuntimeMessage       = i18n"The members of Scala EE and their dependencies"
  val live: RuntimeMessage            = i18n"Live example"
  val liveInteractive: RuntimeMessage = i18n"Interactive"

  // the navigation
  val sections: RuntimeMessage         = i18n"Sections of the documentation"
  val allDocumentation: RuntimeMessage = i18n"All documentation"
  val overview: RuntimeMessage         = i18n"Overview"
  val whereYouAre: RuntimeMessage      = i18n"Breadcrumb"
  val closeNavigation: RuntimeMessage  = i18n"Close navigation"

  // the search
  val search: RuntimeMessage              = i18n"Search"
  val searchDocumentation: RuntimeMessage = i18n"Search documentation"
  val searchHint: RuntimeMessage          = i18n"Search titles, headings, prose, and code across all pages."
  val searchNothing: RuntimeMessage       = i18n"No matching pages or sections."
  val searchResults: RuntimeMessage       = i18n"Search results"
  val searchMove: RuntimeMessage          = i18n"navigate"
  val searchOpen: RuntimeMessage          = i18n"open"
  val searchClose: RuntimeMessage         = i18n"close"
  val closeSearch: RuntimeMessage         = i18n"Close search"

  private def de(message: RuntimeMessage, translation: String): CatalogEntry =
    I18n.entry(message.key).translations(I18nLocale.De -> translation)

  val entries: Seq[CatalogEntry] = Seq(
    de(copy, "Kopieren"),
    de(copied, "Kopiert"),
    de(copyFailed, "Nicht kopiert"),
    de(onThisPage, "Auf dieser Seite"),
    de(previous, "Zurück"),
    de(next, "Weiter"),
    de(documentation, "Dokumentation"),
    de(pagination, "Vorherige und nächste Seite"),
    de(linkToSection, "Link zu diesem Abschnitt"),
    de(note, "Hinweis"),
    de(tip, "Tipp"),
    de(important, "Wichtig"),
    de(warning, "Achtung"),
    de(moduleMap, "Die Module von Scala EE und ihre Abhängigkeiten"),
    de(live, "Live-Beispiel"),
    de(liveInteractive, "Interaktiv"),
    de(sections, "Bereiche der Dokumentation"),
    de(allDocumentation, "Gesamte Dokumentation"),
    de(overview, "Überblick"),
    de(whereYouAre, "Pfad"),
    de(closeNavigation, "Navigation schließen"),
    de(search, "Suchen"),
    de(searchDocumentation, "Dokumentation durchsuchen"),
    de(searchHint, "Titel, Überschriften, Text und Code aller Seiten durchsuchen."),
    de(searchNothing, "Keine passenden Seiten oder Abschnitte."),
    de(searchResults, "Suchergebnisse"),
    de(searchMove, "wählen"),
    de(searchOpen, "öffnen"),
    de(searchClose, "schließen"),
    de(closeSearch, "Suche schließen")
  )

  val catalog: MessageCatalog = MessageCatalog(entries*)
}
