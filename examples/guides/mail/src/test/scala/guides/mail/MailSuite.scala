package guides.mail

import com.anjunar.scalaee.mail.Mailbox
import guides.mail.Mailer.Next

// #test-imports
import com.anjunar.scalaee.mail.testkit.{Fault, ServerConfig, Step, TestSmtpServer}
// #test-imports

class MailSuite extends munit.FunSuite:

  private val logo = Array[Byte](-119, 80, 78, 71) // the start of a PNG, enough for a test
  private val mail = Mailer.confirmation(Mailbox("Ada", "ada@example.org"), "https://notes.example/confirm/42", logo)

  test("sent, then read back"):
    // #send
    val server  = TestSmtpServer(ServerConfig(users = Map("noreply@notes.example" -> "s3cret"), requireAuth = true))
    val outcome = Mailer.client("s3cret", server.connector).send(mail)   // the server in memory, in this thread
    assertEquals(Mailer.next(outcome), Next.Delivered)

    val received = server.messages.head
    assertEquals((received.tls, received.user, received.recipients), (true, Some("noreply@notes.example"), Vector("ada@example.org")))
    val message = received.message                                      // the bytes as a mail program reads them
    assertEquals(message.subject, Some("Bestätigen Sie Ihre E-Mail-Adresse"))
    assertEquals(message.plainText.map(_.trim), Some("Open https://notes.example/confirm/42 to confirm your address."))
    assert(message.htmlText.exists(_.contains("cid:logo")))
    assertEquals(message.messageId, mail.messageId)
    // #send

  test("what a worker does next"):
    // #faults
    def outcome(config: ServerConfig, password: String = "s3cret") =
      Mailer.next(Mailer.client(password, TestSmtpServer(config).connector).send(mail))
    val users = Map("noreply@notes.example" -> "s3cret")

    assertEquals(outcome(ServerConfig(users = users, faults = Seq(Fault.Reply(Step.Mail, "451 4.3.0 try again later")))), Next.RetryLater)
    assertEquals(outcome(ServerConfig(users = users), password = "wrong"), Next.Failed)
    assertEquals(outcome(ServerConfig(users = users, startTls = false)), Next.Failed)      // no TLS: the password stays home
    assertEquals(outcome(ServerConfig(users = users, faults = Seq(Fault.Stall(Step.EndOfData)))), Next.Uncertain)
    // #faults
