package com.ascend.http.dto

import com.ascend.domain.friend.Friendship
import com.ascend.domain.plan.{Plan, PlanLimits}
import com.ascend.domain.user.User
import io.circe.{Encoder, Json}
import io.circe.syntax._

import java.time.format.DateTimeFormatter

/** Stable API representations decoupled from internal domain types so internal field
  * renames or restructurings don't break the HTTP contract. */
object Responses {
  private val isoInstant = DateTimeFormatter.ISO_INSTANT

  final case class UserResponse(id: Long, email: String, planCode: String, createdAt: String)
  object UserResponse {
    def fromDomain(u: User): UserResponse =
      UserResponse(u.id.value, u.email, u.planCode.value, isoInstant.format(u.createdAt))
    implicit val enc: Encoder[UserResponse] = (r: UserResponse) =>
      Json.obj(
        "id"        -> r.id.asJson,
        "email"     -> r.email.asJson,
        "planCode"  -> r.planCode.asJson,
        "createdAt" -> r.createdAt.asJson
      )
  }

  final case class PlanResponse(
      code: String,
      name: String,
      maxFriends: Int,
      monthlyPriceCents: Int,
      isDefault: Boolean
  )
  object PlanResponse {
    def fromDomain(p: Plan): PlanResponse =
      PlanResponse(p.code.value, p.name, p.maxFriends, p.monthlyPriceCents, p.isDefault)
    implicit val enc: Encoder[PlanResponse] = (r: PlanResponse) =>
      Json.obj(
        "code"              -> r.code.asJson,
        "name"              -> r.name.asJson,
        "maxFriends"        -> r.maxFriends.asJson,
        "monthlyPriceCents" -> r.monthlyPriceCents.asJson,
        "isDefault"         -> r.isDefault.asJson
      )
  }

  final case class FriendshipResponse(
      id: Long,
      requesterId: Long,
      addresseeId: Long,
      status: String,
      createdAt: String,
      updatedAt: String
  )
  object FriendshipResponse {
    def fromDomain(f: Friendship): FriendshipResponse =
      FriendshipResponse(
        f.id.value,
        f.requesterId.value,
        f.addresseeId.value,
        f.status.value,
        isoInstant.format(f.createdAt),
        isoInstant.format(f.updatedAt)
      )
    implicit val enc: Encoder[FriendshipResponse] = (r: FriendshipResponse) =>
      Json.obj(
        "id"          -> r.id.asJson,
        "requesterId" -> r.requesterId.asJson,
        "addresseeId" -> r.addresseeId.asJson,
        "status"      -> r.status.asJson,
        "createdAt"   -> r.createdAt.asJson,
        "updatedAt"   -> r.updatedAt.asJson
      )
  }

  final case class AuthTokenResponse(token: String, expiresInSeconds: Long, userId: Long)
  object AuthTokenResponse {
    implicit val enc: Encoder[AuthTokenResponse] = (r: AuthTokenResponse) =>
      Json.obj(
        "token"            -> r.token.asJson,
        "expiresInSeconds" -> r.expiresInSeconds.asJson,
        "userId"           -> r.userId.asJson
      )
  }

  final case class PlanLimitsResponse(maxFriends: Int)
  object PlanLimitsResponse {
    def fromDomain(l: PlanLimits): PlanLimitsResponse = PlanLimitsResponse(l.maxFriends)
    implicit val enc: Encoder[PlanLimitsResponse] = (r: PlanLimitsResponse) =>
      Json.obj("maxFriends" -> r.maxFriends.asJson)
  }
}
