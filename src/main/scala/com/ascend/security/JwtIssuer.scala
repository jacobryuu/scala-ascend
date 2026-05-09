package com.ascend.security

import com.ascend.config.JwtConfig
import com.ascend.domain.user.UserId
import io.circe.parser._
import io.circe.Json
import org.slf4j.LoggerFactory
import pdi.jwt.{Jwt, JwtAlgorithm, JwtClaim}

import java.time.Clock
import scala.util.{Failure, Success}

final class JwtIssuer(cfg: JwtConfig) {
  private val log  = LoggerFactory.getLogger(getClass)
  private val algo = JwtAlgorithm.HS256
  private implicit val clock: Clock = Clock.systemUTC()

  def issue(userId: UserId): String = {
    val claim = JwtClaim(
      content = Json.obj("sub" -> Json.fromLong(userId.value)).noSpaces,
      issuer  = Some(cfg.issuer)
    ).issuedNow.expiresIn(cfg.ttlSeconds)
    Jwt.encode(claim, cfg.secret, algo)
  }

  def validate(token: String): Either[String, UserId] =
    Jwt.decode(token, cfg.secret, Seq(algo)) match {
      case Success(claim) =>
        // jwt-scala's decode already verifies signature + expiration, but issuer must
        // be checked explicitly to defend against tokens issued by an unrelated service
        // that happens to share the secret.
        if (!claim.issuer.contains(cfg.issuer)) {
          val msg = s"issuer mismatch: expected ${cfg.issuer}, got ${claim.issuer.getOrElse("<none>")}"
          log.debug("rejected JWT: {}", msg)
          Left(msg)
        } else extractUserId(claim) match {
          case Right(uid) => Right(uid)
          case Left(msg)  =>
            log.debug("rejected JWT: {}", msg)
            Left(msg)
        }
      case Failure(ex) =>
        log.debug("rejected JWT: {}", ex.getMessage)
        Left(s"invalid token: ${ex.getMessage}")
    }

  private def extractUserId(claim: JwtClaim): Either[String, UserId] =
    parse(claim.content).flatMap(_.hcursor.get[Long]("sub")).toTry match {
      case Success(id) => Right(UserId(id))
      case Failure(ex) => Left(s"invalid claim: ${ex.getMessage}")
    }
}

