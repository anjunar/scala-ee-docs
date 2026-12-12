package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.ui.i18n.{CatalogEntry, I18n, I18nLocale, MessageCatalog, RuntimeMessage, i18n}

/** The texts of the documentation's own controls, and their German translations for an application whose catalogue
  * takes them in (`DocsMessages.entries`). The pages themselves are translated as files, `content/<locale>`.
  */
object DocsMessages {
  val copy: RuntimeMessage         = i18n"Copy"
  val copied: RuntimeMessage       = i18n"Copied"
  val copyFailed: RuntimeMessage   = i18n"Copy failed"
  val onThisPage: RuntimeMessage   = i18n"On this page"
  val previous: RuntimeMessage     = i18n"Previous"
  val next: RuntimeMessage         = i18n"Next"
  val documentation: RuntimeMessage = i18n"Documentation"
  val pagination: RuntimeMessage   = i18n"Previous and next page"
  val linkToSection: RuntimeMessage = i18n"Link to this section"
  val note: RuntimeMessage         = i18n"Note"
  val tip: RuntimeMessage          = i18n"Tip"
  val important: RuntimeMessage    = i18n"Important"
  val warning: RuntimeMessage      = i18n"Warning"
  val moduleMap: RuntimeMessage    = i18n"The members of Scala EE and what each builds on"
  val live: RuntimeMessage         = i18n"Live example"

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
    de(moduleMap, "Die Mitglieder von Scala EE und worauf jedes aufbaut"),
    de(live, "Live-Beispiel")
  )

  val catalog: MessageCatalog = MessageCatalog(entries*)
}
