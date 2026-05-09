package com.ascend.service

/** Domain-level error type used by service layer; mapped to HTTP statuses in routes. */
sealed abstract class AppError(val code: String, val message: String) extends RuntimeException(message)

object AppError {
  final case class InvalidInput(msg: String)         extends AppError("INVALID_INPUT", msg)
  final case class EmailAlreadyUsed(email: String)   extends AppError("EMAIL_ALREADY_USED", s"email already used: $email")
  case object InvalidCredentials                     extends AppError("INVALID_CREDENTIALS", "invalid email or password")
  case object Unauthorized                           extends AppError("UNAUTHORIZED", "authentication required")
  case object Forbidden                              extends AppError("FORBIDDEN", "operation not permitted")
  final case class NotFound(what: String)            extends AppError("NOT_FOUND", s"not found: $what")
  case object PlanNotAvailable                       extends AppError("PLAN_NOT_AVAILABLE", "requested plan does not exist or is inactive")
  case object FriendLimitReached                     extends AppError("FRIEND_LIMIT_REACHED", "friend limit reached for plan")
  case object CannotFriendSelf                       extends AppError("CANNOT_FRIEND_SELF", "cannot send a friend request to yourself")
  case object FriendshipAlreadyExists                extends AppError("FRIENDSHIP_ALREADY_EXISTS", "a friendship or request already exists between the users")
  final case class InvalidStateTransition(msg: String) extends AppError("INVALID_STATE_TRANSITION", msg)
}
