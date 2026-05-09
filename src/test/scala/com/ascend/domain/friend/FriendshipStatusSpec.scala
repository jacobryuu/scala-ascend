package com.ascend.domain.friend

import org.scalatest.funsuite.AnyFunSuite

class FriendshipStatusSpec extends AnyFunSuite {
  test("fromString round-trips for every status") {
    FriendshipStatus.all.foreach { s =>
      assert(FriendshipStatus.fromString(s.value) == Some(s))
    }
  }

  test("fromString returns None for unknown value") {
    assert(FriendshipStatus.fromString("unknown").isEmpty)
  }
}
