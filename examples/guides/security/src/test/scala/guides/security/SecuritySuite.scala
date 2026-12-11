package guides.security

import com.anjunar.scalaee.security.identitystore.CredentialValidationResult
import com.anjunar.scalaee.security.credential.UsernamePasswordCredential

// #test-imports
import com.anjunar.scalaee.servlet.testkit.ServletTestKit
// #test-imports

class SecuritySuite extends munit.FunSuite:

  private val ada =
    val salt = Hashes.salt()
    Account(1, "ada", salt, Hashes.of("lovelace".toCharArray, salt), Set("member", "admin"))

  private val store = Accounts(Map("ada" -> ada).get)

  test("the store checks a password against its hash"):
    // #store-use
    store.validate(UsernamePasswordCredential("ada", "lovelace")) match
      case CredentialValidationResult.Valid(member: Member, groups) => assertEquals((member.id, groups), (1L, Set("member", "admin")))
      case other                                                    => fail(s"not valid: $other")
    assertEquals(store.validate(UsernamePasswordCredential("ada", "wrong")), CredentialValidationResult.Invalid)
    assertEquals(store.validate(Token("t")), CredentialValidationResult.NotValidated)
    // #store-use

  test("sign in, keep the session, sign out"):
    // #session
    val server = ServletTestKit.deploy(App.deployment(store))
    val client = server.client()                                        // keeps the session's cookie
    val form   = "application/x-www-form-urlencoded"

    assertEquals(client.get("/api/me").text, "nobody")
    assertEquals(client.post("/login", "name=ada&password=wrong", form).status, 401)
    assertEquals(client.post("/login", "name=ada&password=lovelace", form).text, "signed in as ada")
    assertEquals(client.get("/api/me").text, "ada #1, admin: true")      // the session's caller, without a form

    assertEquals(client.post("/logout", "", form).status, 204)
    assertEquals(client.get("/api/me").text, "nobody")
    // #session
    assertEquals(server.errors, Nil)
    server.stop()
