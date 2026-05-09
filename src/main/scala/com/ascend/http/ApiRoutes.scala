package com.ascend.http

import com.ascend.db.Database
import com.ascend.http.routes.{AuthRoutes, FriendRoutes, PlanRoutes, UserRoutes}
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.Route

import scala.concurrent.ExecutionContext
import scala.util.{Failure, Success, Try}

final class ApiRoutes(
    authRoutes: AuthRoutes,
    userRoutes: UserRoutes,
    planRoutes: PlanRoutes,
    friendRoutes: FriendRoutes,
    db: Database,
    maxRequestBytes: Long
)(implicit ec: ExecutionContext) {
  import db.profile.api._

  private def liveRoute: Route =
    path("live") {
      get {
        complete(StatusCodes.OK, JsonSupport.errorJson("ok", "live"))(JsonSupport.circeJsonMarshaller)
      }
    }

  // /ready actually pings the DB. Failures => 503.
  private def readyRoute: Route =
    path("ready") {
      get {
        val fut = db.db.run(sql"SELECT 1".as[Int]).map(_ => true)
        onComplete(fut) {
          case Success(_) =>
            complete(StatusCodes.OK, JsonSupport.errorJson("ok", "ready"))(JsonSupport.circeJsonMarshaller)
          case Failure(_) =>
            complete(
              StatusCodes.ServiceUnavailable,
              JsonSupport.errorJson("DB_UNAVAILABLE", "database is not reachable")
            )(JsonSupport.circeJsonMarshaller)
        }
      }
    }

  private def healthRoute: Route =
    path("health") {
      get {
        complete(StatusCodes.OK, JsonSupport.errorJson("ok", "ok"))(JsonSupport.circeJsonMarshaller)
      }
    }

  // suppress unused warning for Try
  locally(classOf[Try[_]])

  val routes: Route =
    SecurityHeaders.apply {
      RequestLogging.logRequests {
        RequestId.withRequestId { _ =>
          withSizeLimit(maxRequestBytes) {
            handleExceptions(ErrorHandler.exceptionHandler) {
              handleRejections(ErrorHandler.rejectionHandler) {
                concat(
                  // Liveness/readiness/legacy health are unversioned (operator endpoints).
                  liveRoute,
                  readyRoute,
                  healthRoute,
                  pathPrefix("api" / "v1") {
                    concat(
                      authRoutes.routes,
                      userRoutes.routes,
                      planRoutes.routes,
                      friendRoutes.routes
                    )
                  }
                )
              }
            }
          }
        }
      }
    }
}

