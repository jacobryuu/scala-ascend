package com.ascend.domain.friend

import com.ascend.domain.user.UserId
import java.time.Instant

sealed trait FriendshipStatus { def value: String }
object FriendshipStatus {
  case object Pending   extends FriendshipStatus { val value = "pending" }
  case object Accepted  extends FriendshipStatus { val value = "accepted" }
  case object Rejected  extends FriendshipStatus { val value = "rejected" }
  case object Cancelled extends FriendshipStatus { val value = "cancelled" }
  case object Blocked   extends FriendshipStatus { val value = "blocked" }

  val all: Seq[FriendshipStatus] =
    Seq(Pending, Accepted, Rejected, Cancelled, Blocked)

  def fromString(s: String): Option[FriendshipStatus] =
    all.find(_.value == s)
}

final case class FriendshipId(value: Long) extends AnyVal

final case class Friendship(
    id: FriendshipId,
    requesterId: UserId,
    addresseeId: UserId,
    status: FriendshipStatus,
    createdAt: Instant,
    updatedAt: Instant
)
