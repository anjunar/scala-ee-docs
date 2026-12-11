package com.anjunar.blog.model

import com.anjunar.scalaee.json.mapper.JsonMapper

/** The members the server writes but never reads from a document: what it keeps itself (status, dates, the uploads'
  * descriptions, an account's address and role) and what it adds to an answer (summaries, languages). The model does
  * not say so with `@JsonIgnore(output = false)`, because the browser reads the same classes from the server's answers
  * with its own mapper and has to read these members there; the server's mapper adds these rules.
  */
// #read-only
object ReadOnlyMembers:

  def configure(builder: JsonMapper.Builder): JsonMapper.Builder =
    builder
      .bind[BlogPost](
        _.ignoreOnInput(
          _.status,
          _.publishedAt,
          _.updatedAt,
          _.contentLocale,
          _.availableLocales,
          _.writer,
          _.tagSummaries,
          _.cover
        )
      )
      .bind[BlogPostTranslation](_.ignoreOnInput(_.locale, _.published))
      .bind[Account](_.ignoreOnInput(_.email, _.role))
      .bind[Media](_.ignoreOnInput(_.name, _.contentType, _.width, _.height, _.byteSize, _.createdAt))
// #read-only
