package com.example.tasks

import com.anjunar.scalaee.cdi.inject.Singleton
import com.anjunar.scalaee.orm.{===, Database, Session, asc, desc}
import com.anjunar.scalaee.property.Subscription

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// #service
/** What the pages can do with tasks. Each call is a session of its own, whose changes are in the database when it returns. */
@Singleton
class Tasks(database: Database):
  private val listeners = ConcurrentHashMap.newKeySet[() => Unit]()

  /** What is still to do first, then in the order the tasks were made in. */
  def all: Seq[Task] = database.readOnlySession(Session.current.query[Task].orderBy(_.done.asc).orderBy(_.id.asc).list)

  def find(id: UUID): Option[Task] = database.session(Session.current.find[Task](id))

  def add(task: Task): Unit = changing(Session.current.save(task))

  def tick(id: UUID, done: Boolean): Unit = changing:
    Session.current.find[Task](id).foreach { task =>
      task.done.set(done)
      Session.current.save(task)
    }

  /** Calls `listener` after every change, wherever in the application that was, on the thread that made it. */
  def onChange(listener: () => Unit): Subscription =
    listeners.add(listener)
    Subscription.onClose { val _ = listeners.remove(listener) }

  private def changing(work: Session ?=> Unit): Unit =
    database.session(work)
    changed()

  private def changed(): Unit = listeners.forEach(_())
  // #service

  /** A session for a page that keeps a task: it knows the version the page has read. */
  def open(id: UUID): Option[Editing] =
    val session = database.openSession()
    val found   = session.find[Task](id).map(task => new Editing(task, session, () => changed()))
    if found.isEmpty then session.close()
    found

  /** A part of all tasks, for a table: `count` of them after the first `from`, and how many there are. */
  def part(from: Int, count: Int, byTitle: Option[Boolean]): (Seq[Task], Int) = database.readOnlySession:
    val query  = Session.current.query[Task]
    val sorted = byTitle match
      case Some(true)  => query.orderBy(_.title.asc)
      case Some(false) => query.orderBy(_.title.desc)
      case None        => query.orderBy(_.id.asc)
    (sorted.offset(from).limit(count).list, query.count.toInt)

  /** How many tasks are still to do, and how many are done. */
  def groups: Seq[Group] = database.readOnlySession:
    Seq("To do" -> false, "Done" -> true).map: (state, done) =>
      Group(state, Session.current.query[Task].where(_.done === done).count.toInt)

/** A task while somebody edits it. `save` and `delete` fail with `StaleAggregate` if somebody else has changed it since. */
final class Editing(val task: Task, session: Session, changed: () => Unit):
  def save(): Unit   = { session.save(task); changed() }
  def delete(): Unit = { session.delete(task); changed() }
  def close(): Unit  = session.close()
