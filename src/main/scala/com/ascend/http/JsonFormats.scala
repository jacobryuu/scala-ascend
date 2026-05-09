package com.ascend.http

import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto._

object JsonFormats {
  // ----- Request DTOs -----
  final case class RegisterRequest(email: String, password: String)
  final case class LoginRequest(email: String, password: String)
  final case class FriendRequestRequest(addresseeId: Long)
  final case class ChangePlanRequest(planCode: String)

  implicit val registerDecoder: Decoder[RegisterRequest]      = deriveDecoder
  implicit val loginDecoder: Decoder[LoginRequest]            = deriveDecoder
  implicit val friendReqDecoder: Decoder[FriendRequestRequest] = deriveDecoder
  implicit val changePlanDecoder: Decoder[ChangePlanRequest]   = deriveDecoder

  // suppress unused warnings
  implicit val unitEnc: Encoder[Unit] = (_: Unit) => Json.obj()
}

