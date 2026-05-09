package com.ascend.config

import pureconfig._
import pureconfig.generic.auto._

final case class HttpConfig(host: String, port: Int, maxRequestBytes: Long)

final case class JwtConfig(secret: String, issuer: String, ttlSeconds: Long)

final case class DbConfig(
    url: String,
    user: String,
    password: String,
    driver: String,
    maxPoolSize: Int,
    runFlyway: Boolean,
    statementTimeoutSeconds: Int
)

final case class SecurityConfig(passwordBcryptCost: Int, passwordMinCodePoints: Int)

final case class AppConfig(
    http: HttpConfig,
    jwt: JwtConfig,
    db: DbConfig,
    security: SecurityConfig
)

object AppConfig {
  // Secret values that should never be used in production. Fail-fast at startup.
  private val ForbiddenJwtSecrets: Set[String] = Set(
    "change-me-please-change-me-please-change-me",
    "",
    "secret",
    "changeme"
  )
  private val ForbiddenDbPasswords: Set[String] = Set("postgres", "")

  def load(): AppConfig = {
    val cfg = ConfigSource.default.at("app").loadOrThrow[AppConfig]
    validate(cfg)
    cfg
  }

  private def validate(cfg: AppConfig): Unit = {
    if (ForbiddenJwtSecrets.contains(cfg.jwt.secret) || cfg.jwt.secret.length < 32)
      throw new IllegalStateException(
        "app.jwt.secret is missing, default, or too short (<32 chars). " +
          "Set APP_JWT_SECRET to a long random value."
      )
    if (ForbiddenDbPasswords.contains(cfg.db.password))
      throw new IllegalStateException(
        "app.db.password is empty or a well-known default. Set APP_DB_PASSWORD."
      )
    if (cfg.security.passwordBcryptCost < 10 || cfg.security.passwordBcryptCost > 14)
      throw new IllegalStateException(
        s"app.security.password-bcrypt-cost must be in [10,14] (got ${cfg.security.passwordBcryptCost})"
      )
    if (cfg.security.passwordMinCodePoints < 8)
      throw new IllegalStateException("app.security.password-min-code-points must be >= 8")
  }
}

