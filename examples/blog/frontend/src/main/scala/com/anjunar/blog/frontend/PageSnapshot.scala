package com.anjunar.blog.frontend

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.reflection.annotation.reflect

/** The one public answer a server render used, embedded in the page, so that the browser hydrates the same page from it
  * instead of asking again. `status` 200 carries the answer's JSON in `body`; another status is a failed call.
  */
@reflect
final case class PageSnapshot(
    @JsonProperty format: Int = 1,
    @JsonProperty url: String = "",
    @JsonProperty request: String = "",
    @JsonProperty status: Int = 0,
    @JsonProperty body: String = ""
)
