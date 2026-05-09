package com.ascend.http

import com.ascend.service.AppError
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.{ExceptionHandler, RejectionHandler}
import org.slf4j.LoggerFactory

object ErrorHandler {
  private val log = LoggerFactory.getLogger(getClass)

  private def respond(status: StatusCodes.ClientError, code: String, message: String) =
    complete(status, JsonSupport.errorJson(code, message))(JsonSupport.circeJsonMarshaller)

  private def respondServer(status: StatusCodes.ServerError, code: String, message: String) =
    complete(status, JsonSupport.errorJson(code, message))(JsonSupport.circeJsonMarshaller)

  val exceptionHandler: ExceptionHandler = ExceptionHandler {
    case e: AppError.InvalidInput =>
      log.debug("400 {}: {}", e.code: Any, e.message: Any)
      respond(StatusCodes.BadRequest, e.code, e.message)
    case e: AppError.EmailAlreadyUsed =>
      log.debug("409 {}", e.code)
      respond(StatusCodes.Conflict, e.code, e.message)
    case AppError.InvalidCredentials =>
      respond(StatusCodes.Unauthorized, "INVALID_CREDENTIALS", "invalid email or password")
    case AppError.Unauthorized =>
      respond(StatusCodes.Unauthorized, "UNAUTHORIZED", "authentication required")
    case AppError.Forbidden =>
      respond(StatusCodes.Forbidden, "FORBIDDEN", "operation not permitted")
    case e: AppError.NotFound =>
      respond(StatusCodes.NotFound, e.code, e.message)
    case AppError.PlanNotAvailable =>
      respond(StatusCodes.BadRequest, "PLAN_NOT_AVAILABLE", "requested plan does not exist or is inactive")
    case AppError.FriendLimitReached =>
      respond(StatusCodes.Conflict, "FRIEND_LIMIT_REACHED", "friend limit reached for plan")
    case AppError.CannotFriendSelf =>
      respond(StatusCodes.BadRequest, "CANNOT_FRIEND_SELF", "cannot send a friend request to yourself")
    case AppError.FriendshipAlreadyExists =>
      respond(StatusCodes.Conflict, "FRIENDSHIP_ALREADY_EXISTS", "a friendship or request already exists between the users")
    case e: AppError.InvalidStateTransition =>
      respond(StatusCodes.Conflict, e.code, e.message)
    case _: JsonSupport.JsonParseException =>
      respond(StatusCodes.BadRequest, "INVALID_JSON", "request body is not valid JSON")
    case iae: IllegalArgumentException =>
      log.debug("400 INVALID_INPUT: {}", iae.getMessage)
      respond(StatusCodes.BadRequest, "INVALID_INPUT", "invalid input")
    case ex: Throwable =>
      log.error("unhandled exception in route", ex)
      respondServer(StatusCodes.InternalServerError, "INTERNAL_ERROR", "internal server error")
  }

  val rejectionHandler: RejectionHandler =
    RejectionHandler.newBuilder()
      .handleNotFound(respond(StatusCodes.NotFound, "NOT_FOUND", "route not found"))
      .result()
      .withFallback(RejectionHandler.default)
}

