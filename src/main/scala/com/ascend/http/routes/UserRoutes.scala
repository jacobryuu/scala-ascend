package com.ascend.http.routes

import com.ascend.domain.plan.PlanCode
import com.ascend.http.{AuthDirectives, JsonSupport}
import com.ascend.http.JsonFormats._
import com.ascend.http.JsonSupport._
import com.ascend.http.dto.Responses.{PlanLimitsResponse, PlanResponse, UserResponse}
import com.ascend.service.{AuthService, FriendService, PlanService}
import io.circe.Json
import io.circe.syntax._
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.Route

import scala.concurrent.ExecutionContext

final class UserRoutes(
    authDir: AuthDirectives,
    authService: AuthService,
    planService: PlanService,
    friendService: FriendService
)(implicit ec: ExecutionContext) {

  val routes: Route =
    pathPrefix("users" / "me") {
      authDir.authenticated { uid =>
        concat(
          pathEndOrSingleSlash {
            get {
              val fut = for {
                user     <- authService.loadUser(uid)
                limits   <- planService.limitsFor(uid)
                accepted <- friendService.countAccepted(uid)
              } yield Json.obj(
                "user"                 -> UserResponse.fromDomain(user).asJson,
                "planLimits"           -> PlanLimitsResponse.fromDomain(limits).asJson,
                "acceptedFriendsCount" -> Json.fromInt(accepted)
              )
              onSuccess(fut)(j => complete(StatusCodes.OK, j)(JsonSupport.circeJsonMarshaller))
            }
          },
          path("plan") {
            patch {
              entity(as[ChangePlanRequest]) { req =>
                val code = req.planCode.trim
                if (code.isEmpty || code.length > 50)
                  complete(
                    StatusCodes.BadRequest,
                    JsonSupport.errorJson("INVALID_INPUT", "planCode must be non-empty and <= 50 chars")
                  )(JsonSupport.circeJsonMarshaller)
                else
                  onSuccess(planService.changePlan(uid, PlanCode(code))) { plan =>
                    complete(StatusCodes.OK, PlanResponse.fromDomain(plan))
                  }
              }
            }
          }
        )
      }
    }
}

