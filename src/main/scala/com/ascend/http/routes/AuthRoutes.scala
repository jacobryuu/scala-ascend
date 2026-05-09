package com.ascend.http.routes

import com.ascend.http.JsonFormats._
import com.ascend.http.JsonSupport._
import com.ascend.http.dto.Responses.{AuthTokenResponse, UserResponse}
import com.ascend.service.AuthService
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.Route

import scala.concurrent.ExecutionContext

final class AuthRoutes(auth: AuthService)(implicit ec: ExecutionContext) {
  val routes: Route = pathPrefix("auth") {
    concat(
      path("register") {
        post {
          entity(as[RegisterRequest]) { req =>
            onSuccess(auth.register(req.email, req.password)) { user =>
              complete(StatusCodes.Created, UserResponse.fromDomain(user))
            }
          }
        }
      },
      path("login") {
        post {
          entity(as[LoginRequest]) { req =>
            onSuccess(auth.login(req.email, req.password)) { token =>
              complete(
                StatusCodes.OK,
                AuthTokenResponse(token.token, token.expiresInSeconds, token.userId.value)
              )
            }
          }
        }
      }
    )
  }
}

