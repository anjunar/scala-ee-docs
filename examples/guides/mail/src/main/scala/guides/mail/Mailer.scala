package guides.mail

// #imports
import com.anjunar.scalaee.mail.{Body, Mail, Mailbox}
import com.anjunar.scalaee.mail.sasl.Credential
import com.anjunar.scalaee.mail.smtp.{Connector, Security, SmtpClient, SmtpSettings, Submission, Timeouts}
import com.anjunar.scalaee.mail.smtp.jvm.JsseConnector
// #imports

object Mailer:
  // #mail
  def confirmation(to: Mailbox, link: String, logo: Array[Byte]): Mail =
    Mail(
      from    = Mailbox("Notes", "noreply@notes.example"),
      to      = Seq(to),
      subject = "Bestätigen Sie Ihre E-Mail-Adresse",
      body    = Body.of(
        text   = Some(s"Open $link to confirm your address."),
        html   = Some(s"""<p><img src="cid:logo" alt="Notes"></p><p><a href="$link">Confirm</a> your address.</p>"""),
        inline = Seq(Body.inline("logo", "image/png", logo)) // shown in the HTML, not as an attachment
      )
    ).prepared() // Date and Message-ID fixed now: store this mail, and every retry sends the same Message-ID
  // #mail

  // #client
  def client(password: String, connector: Connector): SmtpClient =
    SmtpClient(
      SmtpSettings(
        host       = "smtp.notes.example",
        port       = 587,
        security   = Security.StartTls,                                      // TLS before AUTH, or nothing is sent
        credential = Some(Credential.Password("noreply@notes.example", password)),
        timeouts   = Timeouts.all(10_000)
      ),
      connector
    )

  /** On the JVM: sockets and TLS from the JDK, the server's certificate and host name checked. */
  def production(password: String): SmtpClient = client(password, JsseConnector())
  // #client

  // #outcome
  enum Next:
    case Delivered, RetryLater, Failed, Uncertain

  def next(outcome: Submission): Next = outcome match
    case Submission.Accepted(_, _, _)                     => Next.Delivered
    case Submission.NotSent(failure) if failure.transient => Next.RetryLater // nothing went out; later may work
    case Submission.NotSent(_)                            => Next.Failed     // nothing went out; it will not work as it is
    case Submission.Unknown(_)                            => Next.Uncertain  // the end went out, no reply: a retry may duplicate
  // #outcome
