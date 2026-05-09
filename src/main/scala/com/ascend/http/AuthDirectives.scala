package com.ascend.http

import com.ascend.domain.user.UserId
import com.ascend.security.JwtIssuer
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.model.headers.{Authorization, OAuth2BearerToken}
import org.apache.pekko.http.scaladsl.server.Directive1
import org.apache.pekko.http.scaladsl.server.Directives._
import org.slf4j.LoggerFactory

final class AuthDirectives(jwt: JwtIssuer) {
  private val log = LoggerFactory.getLogger(getClass)

  val authenticated: Directive1[UserId] =
    optionalHeaderValueByType(Authorization).flatMap {
      case Some(Authorization(OAuth2BearerToken(token))) =>
        jwt.validate(token) match {
          case Right(uid) => provide(uid)
          case Left(reason) =>
            log.debug("401 UNAUTHORIZED: {}", reason)
            complete(
              StatusCodes.Unauthorized,
              JsonSupport.errorJson("UNAUTHORIZED", "invalid or expired token")
            )(JsonSupport.circeJsonMarshaller)
        }
      case _ =>
        complete(
          StatusCodes.Unauthorized,
          JsonSupport.errorJson("UNAUTHORIZED", "missing Bearer token")
        )(JsonSupport.circeJsonMarshaller)
    }
}

