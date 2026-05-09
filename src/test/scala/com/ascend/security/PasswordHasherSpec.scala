package com.ascend.security

import org.scalatest.funsuite.AnyFunSuite

class PasswordHasherSpec extends AnyFunSuite {
  private val hasher = new PasswordHasher(cost = 10) // low cost for fast tests

  test("verify returns true for the correct password") {
    val h = hasher.hash("hunter2-strong")
    assert(hasher.verify("hunter2-strong", h))
  }

  test("verify returns false for a wrong password") {
    val h = hasher.hash("hunter2-strong")
    assert(!hasher.verify("wrong", h))
  }

  test("verify returns false for malformed hash") {
    assert(!hasher.verify("anything", "not-a-bcrypt-hash"))
  }
}

