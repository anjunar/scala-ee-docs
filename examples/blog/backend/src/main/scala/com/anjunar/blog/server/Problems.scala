package com.anjunar.blog.server

import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.json.mapper.Problem
import com.anjunar.scalaee.rs.WebApplicationException
import com.anjunar.scalaee.rs.json.ProblemDetails

/** The answers a person sees as text, as RFC 9457 problem documents (the original's `ApiProblem`): the field errors in
  * `errors`, in the mapper's form, so that the browser shows each at its field as it shows the mapper's own.
  */
// #problems
object ApiProblems:
  val Validation = "/problems/validation"
  val Conflict   = "/problems/conflict"

  def answer(status: Int, detail: String, kind: String = ProblemDetails.Blank, fields: Seq[(String, String)] = Nil): Nothing =
    val errors =
      if fields.isEmpty then None
      else Some(Json.Arr(fields.toVector.map((path, message) => new Problem(Vector(path), "invalid", message).toJson)))
    throw new WebApplicationException(new ProblemDetails(status, kind, detail = Some(detail), errors = errors).response)

  /** 400 with one field's message. */
  def invalidField(name: String, message: String): Nothing =
    answer(400, "The request contains invalid values.", Validation, Seq(name -> message))

  /** 409 with a message, and the field it concerns where there is one. */
  def conflict(message: String, field: Option[(String, String)] = None): Nothing =
    answer(409, message, Conflict, field.toSeq)
// #problems

/** A document read at an older version than the stored one (the ORM's `StaleAggregate`) as the original answered it: a
  * problem document that asks to reload, in place of the ORM's plain text.
  */
// #stale
@com.anjunar.scalaee.reflection.annotation.reflect
@com.anjunar.scalaee.rs.ext.Provider
@com.anjunar.scalaee.annotation.Priority(4000)
class StaleConflictMapper extends com.anjunar.scalaee.rs.ext.ExceptionMapper[com.anjunar.scalaee.orm.StaleAggregate]:
  def toResponse(e: com.anjunar.scalaee.orm.StaleAggregate): com.anjunar.scalaee.rs.core.Response =
    new ProblemDetails(409, ApiProblems.Conflict, detail = Some("Someone changed this in the meantime. Reload before editing.")).response
// #stale
