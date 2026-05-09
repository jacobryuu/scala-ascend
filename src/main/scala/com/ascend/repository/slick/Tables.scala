package com.ascend.repository.slick

import com.ascend.domain.friend.{Friendship, FriendshipId, FriendshipStatus}
import com.ascend.domain.plan.{Plan, PlanCode}
import com.ascend.domain.user.{User, UserId}
import slick.jdbc.JdbcProfile
import slick.lifted.ProvenShape

import java.time.Instant

final class Tables(val profile: JdbcProfile) {
  import profile.api._

  // Type-safe column for FriendshipStatus: unknown values fail loudly.
  implicit val friendshipStatusColumn: BaseColumnType[FriendshipStatus] =
    MappedColumnType.base[FriendshipStatus, String](
      _.value,
      s =>
        FriendshipStatus
          .fromString(s)
          .getOrElse(throw new IllegalStateException(s"unknown friendship status in DB: $s"))
    )

  // -------- plans --------
  class PlansTable(tag: Tag) extends Table[Plan](tag, "plans") {
    def code              = column[String]("code", O.PrimaryKey)
    def name              = column[String]("name")
    def maxFriends        = column[Int]("max_friends")
    def monthlyPriceCents = column[Int]("monthly_price_cents")
    def isActive          = column[Boolean]("is_active")
    def isDefault         = column[Boolean]("is_default")

    def * : ProvenShape[Plan] =
      (code, name, maxFriends, monthlyPriceCents, isActive, isDefault).<>(
        { case (c, n, mf, mp, a, d) => Plan(PlanCode(c), n, mf, mp, a, d) },
        { p: Plan =>
          Some((p.code.value, p.name, p.maxFriends, p.monthlyPriceCents, p.isActive, p.isDefault))
        }
      )
  }
  val plans = TableQuery[PlansTable]

  // -------- users --------
  class UsersTable(tag: Tag) extends Table[User](tag, "users") {
    def id           = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def email        = column[String]("email", O.Unique)
    def passwordHash = column[String]("password_hash")
    def planCode     = column[String]("plan_code")
    def createdAt    = column[Instant]("created_at")
    def updatedAt    = column[Instant]("updated_at")

    def * : ProvenShape[User] =
      (id, email, passwordHash, planCode, createdAt, updatedAt).<>(
        { case (i, e, ph, pc, c, u) => User(UserId(i), e, ph, PlanCode(pc), c, u) },
        { u: User =>
          Some((u.id.value, u.email, u.passwordHash, u.planCode.value, u.createdAt, u.updatedAt))
        }
      )
  }
  val users = TableQuery[UsersTable]

  // -------- friendships --------
  class FriendshipsTable(tag: Tag) extends Table[Friendship](tag, "friendships") {
    def id           = column[Long]("id", O.PrimaryKey, O.AutoInc)
    def requesterId  = column[Long]("requester_id")
    def addresseeId  = column[Long]("addressee_id")
    def status       = column[FriendshipStatus]("status")
    def createdAt    = column[Instant]("created_at")
    def updatedAt    = column[Instant]("updated_at")

    def * : ProvenShape[Friendship] =
      (id, requesterId, addresseeId, status, createdAt, updatedAt).<>(
        { case (i, r, a, s, c, u) =>
          Friendship(FriendshipId(i), UserId(r), UserId(a), s, c, u)
        },
        { f: Friendship =>
          Some((f.id.value, f.requesterId.value, f.addresseeId.value, f.status, f.createdAt, f.updatedAt))
        }
      )
  }
  val friendships = TableQuery[FriendshipsTable]
}

