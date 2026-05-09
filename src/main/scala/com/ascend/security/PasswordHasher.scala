package com.ascend.security

import com.ascend.config.SecurityConfig
import org.mindrot.jbcrypt.BCrypt

/** Constant cost is loaded from SecurityConfig at startup. */
final class PasswordHasher(cost: Int) {
  // Pre-computed hash used to perform a constant-time-ish dummy verify when we want to
  // keep response times uniform regardless of whether a user exists.
  val dummyHash: String = BCrypt.hashpw("dummy-password", BCrypt.gensalt(cost))

  def hash(plain: String): String = BCrypt.hashpw(plain, BCrypt.gensalt(cost))

  def verify(plain: String, hash: String): Boolean =
    try BCrypt.checkpw(plain, hash)
    catch { case _: IllegalArgumentException => false }
}

object PasswordHasher {
  def fromConfig(cfg: SecurityConfig): PasswordHasher = new PasswordHasher(cfg.passwordBcryptCost)
}

