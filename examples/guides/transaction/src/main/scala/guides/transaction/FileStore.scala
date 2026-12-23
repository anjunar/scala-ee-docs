package guides.transaction

import java.nio.file.{Files, Path}
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.{CREATE_NEW, DSYNC, WRITE}

import scala.concurrent.duration.*
import scala.jdk.CollectionConverters.*
import scala.util.Using

// #files-imports
import com.anjunar.scalaee.transaction.{Branch, Completion, Heuristic, Participant, Resource, Transaction, Vote}
// #files-imports

// #files
/** Files that appear when their transaction commits, and never without it. */
final class FileStore(directory: Path, abandoned: FiniteDuration = 1.hour)
    extends Resource:
  def name       = "files"
  def repeatable = true     // to finish a file twice does no harm
  def hold       = 1.minute // longer than any attempt takes

  def write(file: String, bytes: Array[Byte])(using tx: Transaction): Unit =
    val prepared = s"$file.${tx.id}.prepared"
    tx.enlist(new Participant:
      def resource = FileStore.this
      def prepare() = // phase 1: on the disk, under a name nobody reads
        Files.write(directory.resolve(prepared), bytes, CREATE_NEW, WRITE, DSYNC)
        Vote.Commit(s"$file\n$prepared")
      def rollback() = Files.deleteIfExists(directory.resolve(prepared)): Unit
    )

  /** Phase 2, after the decision or after a crash. It knows only what the log kept. */
  def commit(branch: Branch): Completion =
    val Array(file, prepared) = branch.data.split("\n"): @unchecked
    if Files.exists(directory.resolve(prepared)) then // else an earlier attempt did it
      Files.move(directory.resolve(prepared), directory.resolve(file), ATOMIC_MOVE)
    if Files.exists(directory.resolve(file)) then Completion.Done
    else Completion.Failed(Heuristic.RolledBack, s"$prepared is gone")

  /** Removes what was prepared and never decided. It lists the files first and asks the
    * log then, so that it sees a decision made in between.
    */
  override def recover(logged: () => Set[String]): Int =
    val before = System.currentTimeMillis() - abandoned.toMillis
    val old = Using.resource(Files.list(directory))(_.iterator.asScala.toVector)
      .filter(_.toString.endsWith(".prepared"))
      .filter(Files.getLastModifiedTime(_).toMillis < before)
    if old.isEmpty then 0
    else
      val decided = logged().map(_.split("\n").last)
      old.filterNot(p => decided(p.getFileName.toString)).count(Files.deleteIfExists)
// #files
