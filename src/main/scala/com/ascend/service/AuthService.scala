package com.ascend.service

import com.ascend.config.{JwtConfig, SecurityConfig}
import com.ascend.db.Database
import com.ascend.domain.user.{User, UserId}
import com.ascend.observability.AuditLog
import com.ascend.repository.slick.{PlanRepo, UserRepo}
import com.ascend.security.{JwtIssuer, PasswordHasher}

import scala.concurrent.{ExecutionContext, Future}

final case class AuthToken(token: String, expiresInSeconds: Long, userId: UserId)

final class AuthService(
    db: Database,
    userRepo: UserRepo,
    planRepo: PlanRepo,
    hasher: PasswordHasher,
    jwt: JwtIssuer,
    jwtCfg: JwtConfig,
    secCfg: SecurityConfig
)(implicit ec: ExecutionContext) {
  import db.profile.api._

  // RFC 5322-lite: requires non-empty local part, an @, a dot in the domain, and no
  // whitespace. Stricter validation (e.g. javax.mail.internet.InternetAddress) can be
  // layered on top in environments where that dependency is acceptable.
  private val EmailRegex = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".r

  def register(email: String, password: String): Future[User] = {
    val normalized = email.trim.toLowerCase
    if (normalized.length > 254 || !EmailRegex.pattern.matcher(normalized).matches())
      Future.failed(AppError.InvalidInput("invalid email format"))
    else if (password.codePointCount(0, password.length) < secCfg.passwordMinCodePoints)
      Future.failed(
        AppError.InvalidInput(s"password must be at least ${secCfg.passwordMinCodePoints} characters")
      )
    else
      db.db.run {
        (for {
          existing <- userRepo.findByEmail(normalized)
          _        <- existing match {
                        case Some(_) => DBIO.failed(AppError.EmailAlreadyUsed(normalized))
                        case None    => DBIO.successful(())
                      }
          defaultPlanOpt <- planRepo.findDefault
          defaultPlan    <- defaultPlanOpt match {
                              case Some(p) => DBIO.successful(p)
                              case None    => DBIO.failed(
                                AppError.InvalidStateTransition("no default plan configured")
                              )
                            }
          user <- userRepo.create(normalized, hasher.hash(password), defaultPlan.code)
        } yield user).transactionally
      }.map { u =>
        AuditLog.event("user.register", "userId" -> u.id.value, "email" -> u.email,
          "plan" -> u.planCode.value)
        u
      }
  }

  def login(email: String, password: String): Future[AuthToken] = {
    val normalized = email.trim.toLowerCase
    db.db.run(userRepo.findByEmail(normalized)).flatMap {
      case Some(u) if hasher.verify(password, u.passwordHash) =>
        AuditLog.event("auth.login.success", "userId" -> u.id.value)
        Future.successful(AuthToken(jwt.issue(u.id), jwtCfg.ttlSeconds, u.id))
      case Some(u) =>
        AuditLog.event("auth.login.failure", "userId" -> u.id.value, "reason" -> "bad_password")
        Future.failed(AppError.InvalidCredentials)
      case None =>
        // Defend against user-enumeration timing oracle: perform a dummy hash verify
        // so the response time is comparable to the success path.
        hasher.verify(password, hasher.dummyHash)
        AuditLog.event("auth.login.failure", "email" -> normalized, "reason" -> "no_user")
        Future.failed(AppError.InvalidCredentials)
    }
  }

  def loadUser(id: UserId): Future[User] =
    db.db.run(userRepo.findById(id)).flatMap {
      case Some(u) => Future.successful(u)
      case None    => Future.failed(AppError.NotFound(s"user ${id.value}"))
    }
}

