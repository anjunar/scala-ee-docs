package next

import java.util.UUID

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.annotation.JsonId
import com.anjunar.scalaee.orm.{Database, Session, asc}
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.websocket.{ServerEndpoint, Session as Connection}
import com.anjunar.scalaee.websocket.live.*

// #live-contract
final class Board:
  val title = Property("")
  val tasks = ListProperty[Task]()

@Live
trait Boards:
  def board: LiveModel[Board]

object Boards extends LiveContract[Boards]
// #live-contract

object LiveBoards:
  val mapper: JsonMapper = JsonMapper.permitAll

  // #live-source
  val board = LiveSource(new Board, mapper)

  def rename(title: String): Unit = board.update(_.title.set(title))   // everybody who follows the board sees it
  // #live-source

  // #live-fed
  def ofDatabase(database: Database): LiveSource[Board] =
    LiveSource.fed(new Board, mapper): board =>
      database.live:                                                   // runs while somebody looks at the board
        val tasks = Session.current.query[Task].orderBy(_.id.asc).list
        board.update(_.tasks.setAll(tasks))
  // #live-fed

// #live-endpoint
@ServerEndpoint("/live")
class BoardsEndpoint extends LiveEndpoint(Boards, LiveBoards.mapper):
  def models(session: Connection): Boards = new Boards:                // who may follow what is decided here
    def board: LiveModel[Board] = LiveBoards.board
// #live-endpoint

object LivePage:
  def follow(address: String, board: Board): AutoCloseable =
    // #live-client
    val live      = new LiveClient[Boards](address, LiveBoards.mapper)
    val following = live.follow(_.board, board)                        // board.title follows the server's from now on
    // #live-client
    () => { following.close(); live.close() }
