package guides.security

import java.security.{MessageDigest, SecureRandom}
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// #imports
import com.anjunar.scalaee.security.CallerPrincipal
import com.anjunar.scalaee.security.credential.{Credential, UsernamePasswordCredential}
import com.anjunar.scalaee.security.identitystore.{CredentialValidationResult, IdentityStore}
// #imports

// #principal
/** The caller, with what the application needs of it on every request. */
final class Member(name: String, val id: Long) extends CallerPrincipal(name)
// #principal

// #store
/** An account as it is stored: never the password, only its hash and the salt it was hashed with. */
final case class Account(id: Long, name: String, salt: Array[Byte], hash: Array[Byte], groups: Set[String])

final class Accounts(find: String => Option[Account]) extends IdentityStore:
  def validate(credential: Credential): CredentialValidationResult = credential match
    case c: UsernamePasswordCredential =>
      find(c.caller) match
        case Some(account) if MessageDigest.isEqual(Hashes.of(c.password.value, account.salt), account.hash) =>
          CredentialValidationResult(Member(account.name, account.id), account.groups) // the caller and its groups
        case _ => CredentialValidationResult.Invalid                                   // a wrong name or password
    case _ => CredentialValidationResult.NotValidated                                  // a kind this store does not check
// #store

// #hashes
object Hashes:
  private val random = SecureRandom()

  def salt(): Array[Byte] =
    val bytes = new Array[Byte](16)
    random.nextBytes(bytes)
    bytes

  def of(password: Array[Char], salt: Array[Byte]): Array[Byte] =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password, salt, 210_000, 256)).getEncoded
// #hashes
