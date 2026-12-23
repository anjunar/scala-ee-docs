# Mail

Scala EE Mail composes and parses MIME messages and submits them over SMTP with TLS-first defaults and explicit,
retry-safe submission outcomes — written in pure Scala 3 for the JVM, Scala.js, and Scala Native.

## What it is for

Transactional email — account confirmations, password resets, notifications — requires immutable message construction,
strict TLS transport to an operator's submission relay (RFC 6409), and crystal-clear failure semantics so a background
worker knows whether retrying is safe or risks sending duplicates.

It replaces Jakarta Mail (Angus Mail) for outbound submission with clean immutable values (`Mail`, `Body`, `Mailbox`),
typed configuration (`SmtpClient`, `SmtpSettings`) instead of untyped `Properties` maps, and a sealed `Submission`
result in place of ambiguous exceptions.

| Platform | Messages | SMTP | Connector |
|---|---|---|---|
| JVM | yes | yes | `JsseConnector`, sockets and TLS from the JDK |
| Scala.js | yes | yes | the application's, on Node.js's `net` and `tls`, or the test kit's |
| Scala Native | yes | yes, without SCRAM by default | the application's, or the test kit's |

Maven Central has the artifacts for the JVM and Scala.js. Those for Scala Native are built and checked in the repository,
but not published.

## The build

```sbt src=guides/build.sbt#mail
lazy val mail = project
  .in(file("mail"))
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-mail-smtp"),              // SMTP submission, with MIME writing and reading
      ee("scala-ee-mail-testkit") % Test,    // an SMTP server in memory, with faults on purpose
      munit
    )
  )
```

| Artifact | What it adds |
|---|---|
| `scala-ee-mail` | `Mail`, `Body`, `Mailbox`; writing and reading MIME (RFC 5322, 2045 to 2047, 2183, 2231, 6532) |
| `scala-ee-mail-smtp` | `SmtpClient`: STARTTLS, implicit TLS, AUTH (OAUTHBEARER, XOAUTH2, SCRAM-SHA-256, PLAIN, LOGIN), PIPELINING, SIZE, 8BITMIME, SMTPUTF8; `JsseConnector` on the JVM |
| `scala-ee-mail-testkit` | an SMTP server for tests: in memory on every platform, on a socket with TLS on the JVM, with faults on purpose |

## A message

```scala src=guides/mail/src/main/scala/guides/mail/Mailer.scala#imports
import com.anjunar.scalaee.mail.{Body, Mail, Mailbox}
import com.anjunar.scalaee.mail.sasl.Credential
import com.anjunar.scalaee.mail.smtp.{Connector, Security, SmtpClient, SmtpSettings, Submission, Timeouts}
import com.anjunar.scalaee.mail.smtp.jvm.JsseConnector
```

```scala src=guides/mail/src/main/scala/guides/mail/Mailer.scala#mail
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
```

* `Mail` is immutable and holds the fields a sender sets: `from`, `to`, `cc`, `bcc`, `replyTo`, `sender`, `subject`,
  `body`, `inReplyTo`, `references` and extra `headers`. `bcc` goes into the envelope only and is never written.
* `Body.of(text, html, inline, attachments)` builds the tree a mail program writes: `mixed` of `related` of
  `alternative`, each level left out where it has one part. `Body.text`, `Body.html`, `alternative`, `mixed`,
  `related`, `attachment` and `inline` build any other shape.
* Text is always UTF-8; the transfer encoding is chosen by the content. Display names and subjects beyond ASCII become
  encoded words. The same mail gives the same bytes on every platform: `mail.toBytes()`.
* Input that would make a wrong message, a line break in a header or an address that is none, is refused with a
  `MailException` when the mail is written.
* `prepared()` sets `Date` and `Message-ID` now. An application that may retry stores the prepared mail before the
  first attempt, so every attempt sends the same `Message-ID` and the recipient's program can tell a duplicate.

## Sending

```scala src=guides/mail/src/main/scala/guides/mail/Mailer.scala#client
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
```

`client.send(mail)` opens a connection for one mail; `client.open()` gives a session for one mail after another.

| `security` | Means |
|---|---|
| `ImplicitTls` | TLS from the first byte, port 465 (RFC 8314), the recommended mode |
| `StartTls` | STARTTLS required: without it nothing is sent, not even the credential |
| `StartTlsIfOffered` | STARTTLS where the server offers it; a password or token still goes only over TLS |
| `Plain` | tests and the loopback |

A credential is `Credential.Password(user, password)` or `Credential.Token(user, token)` for OAuth 2. A password goes
only over TLS, SCRAM-SHA-256 excepted, which never sends it. The JVM's connector checks the server's certificate and
host name, resolves the host once and connects only to an address `allowAddress` accepted. `Timeouts` bound the
connect, each reply, each write and the reply to the end of the message. `trace` receives the dialogue a line at a
time, with the credentials replaced by `***`.

## Outcomes

`send` throws nothing but for programming errors. It answers with a `Submission`, which says what may be done next:

```scala src=guides/mail/src/main/scala/guides/mail/Mailer.scala#outcome
enum Next:
  case Delivered, RetryLater, Failed, Uncertain

def next(outcome: Submission): Next = outcome match
  case Submission.Accepted(_, _, _)                     => Next.Delivered
  case Submission.NotSent(failure) if failure.transient => Next.RetryLater // nothing went out; later may work
  case Submission.NotSent(_)                            => Next.Failed     // nothing went out; it will not work as it is
  case Submission.Unknown(_)                            => Next.Uncertain  // the end went out, no reply: a retry may duplicate
```

| Outcome | Means |
|---|---|
| `Accepted(messageId, reply, rejected)` | the relay has the message |
| `NotSent(failure)` | nothing was delivered, for certain: a retry is safe, and `failure.transient` says whether it may succeed |
| `Unknown(failure)` | the end of the message went out and no reply came: the relay may have it, so a retry risks a duplicate |

`SmtpFailure` names what happened: `Unreachable`, `Timeout(phase)`, `ConnectionLost`, `Tls`, `TlsUnavailable`,
`AuthUnavailable`, `AuthFailed`, `Rejected(phase, reply)`, `RecipientsRejected`, `TooLarge`, `InvalidMessage` and
others. Transient are failures of the network, 4xx replies and TLS failures that are not of trust; permanent are 5xx
replies, refused credentials, an untrusted certificate and a missing STARTTLS or mechanism.

## Testing

The test kit's server runs in memory: its connector runs the server's side in the caller's thread, so a whole dialogue
is deterministic on every platform. It records what it received, with its envelope, whether TLS was on and who
authenticated:

```scala src=guides/mail/src/test/scala/guides/mail/MailSuite.scala#test-imports
import com.anjunar.scalaee.mail.testkit.{Fault, ServerConfig, Step, TestSmtpServer}
```

```scala src=guides/mail/src/test/scala/guides/mail/MailSuite.scala#send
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
```

A `Fault` makes the server go wrong on purpose at a step of the dialogue: a reply of its own, a stall, a dropped
connection, a failed TLS handshake.

```scala src=guides/mail/src/test/scala/guides/mail/MailSuite.scala#faults
def outcome(config: ServerConfig, password: String = "s3cret") =
  Mailer.next(Mailer.client(password, TestSmtpServer(config).connector).send(mail))
val users = Map("noreply@notes.example" -> "s3cret")

assertEquals(outcome(ServerConfig(users = users, faults = Seq(Fault.Reply(Step.Mail, "451 4.3.0 try again later")))), Next.RetryLater)
assertEquals(outcome(ServerConfig(users = users), password = "wrong"), Next.Failed)
assertEquals(outcome(ServerConfig(users = users, startTls = false)), Next.Failed)      // no TLS: the password stays home
assertEquals(outcome(ServerConfig(users = users, faults = Seq(Fault.Stall(Step.EndOfData)))), Next.Uncertain)
```

On the JVM, `testkit.jvm.SmtpSocketServer` serves the same sessions on a socket, with TLS.

## Recipes

### Read a message

`MimeParser.parse(bytes, MimeCharsets.default)` reads a message as a mail program does and gives a `MimeMessage`:
`subject`, `from`, `to`, `cc`, `replyTo`, `messageId`, `date`, `plainText`, `htmlText`, `attachments` and the
`defects` it found. The test kit's `received.message` above is this view.

### A queue that retries

The queue is the application's: a table of prepared mails and their state, and a worker that sends them. `Delivered`
ends a row, `RetryLater` schedules it again with a growing pause, `Failed` stops it and tells someone, and `Uncertain`
stops it too, because sending again could deliver twice. The prepared mail's `Message-ID` lets a recipient's program
recognize a duplicate if it is sent again by hand.

The mail and the change it reports should also stand or fall together: an order saved without its confirmation is as
wrong as a confirmation without its order. [Transaction](../transaction/index.md) is that table and that worker ready
made, over the ORM.

### Several recipients, some refused

By default one refused recipient sends nothing (`RecipientsRejected`). With `sendPartial = true` in the settings the
message goes to the others, and `Accepted.rejected` lists the refused ones.

## What differs from Jakarta EE

* **Sending only.** There is no IMAP, POP3, folder or store, no delivery to the recipient's server, and no queue: the
  application keeps its own.
* **Values, not a session.** A mail is an immutable value, the settings are a case class, and there are no
  properties keyed by strings.
* **An outcome instead of exceptions**, with the line between "nothing was sent" and "it may have been sent" drawn at
  the end of the message.
* **Safe by default**: STARTTLS required, passwords only over TLS, certificates and host names checked, the host's
  addresses checked before the connection.
* **No S/MIME or DKIM signing**: the relay signs. CRAM-MD5, DIGEST-MD5, NTLM and GSSAPI are not offered.
* **The same code on the JVM, Scala.js and Scala Native**, with a connector per platform.

<!-- pages: written by docsSync -->

---

[← WebSocket](../websocket/index.md) · [Contents](../../SUMMARY.md) · [Transaction →](../transaction/index.md)
