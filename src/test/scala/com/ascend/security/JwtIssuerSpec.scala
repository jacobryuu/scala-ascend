package com.ascend.security

import com.ascend.config.JwtConfig
import com.ascend.domain.user.UserId
import org.scalatest.funsuite.AnyFunSuite

class JwtIssuerSpec extends AnyFunSuite {
  private val cfg = JwtConfig(
    secret = "test-secret-test-secret-test-secret-test-secret",
    issuer = "scala-ascend-test",
    ttlSeconds = 3600L
  )
  private val jwt = new JwtIssuer(cfg)

  test("validate returns the userId from a freshly issued token") {
    val token = jwt.issue(UserId(42L))
    assert(jwt.validate(token) == Right(UserId(42L)))
  }

  test("validate rejects a token signed with a different secret") {
    val other = new JwtIssuer(cfg.copy(secret = "different-secret-different-secret-12345"))
    val token = other.issue(UserId(42L))
    assert(jwt.validate(token).isLeft)
  }

  test("validate rejects garbage") {
    assert(jwt.validate("not-a-jwt").isLeft)
  }
}
