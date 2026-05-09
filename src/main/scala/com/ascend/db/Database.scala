package com.ascend.db

import com.ascend.config.DbConfig
import com.zaxxer.hikari.{HikariConfig, HikariDataSource}
import org.flywaydb.core.Flyway
import org.slf4j.LoggerFactory
import slick.jdbc.PostgresProfile

final class Database(cfg: DbConfig) {
  private val log = LoggerFactory.getLogger(getClass)

  val ds: HikariDataSource = {
    val hc = new HikariConfig()
    hc.setJdbcUrl(cfg.url)
    hc.setUsername(cfg.user)
    hc.setPassword(cfg.password)
    hc.setDriverClassName(cfg.driver)
    hc.setMaximumPoolSize(cfg.maxPoolSize)
    hc.setPoolName("scala-ascend-pool")
    // Postgres-side per-statement timeout: prevents a single bad query from holding
    // a connection open indefinitely. The "options" connection property is the
    // standard way to inject startup parameters in the JDBC driver.
    if (cfg.driver == "org.postgresql.Driver" && cfg.statementTimeoutSeconds > 0) {
      val timeoutMs = cfg.statementTimeoutSeconds.toLong * 1000L
      hc.addDataSourceProperty("options", s"-c statement_timeout=$timeoutMs")
    }
    new HikariDataSource(hc)
  }

  val profile: PostgresProfile.type = PostgresProfile

  val db = slick.jdbc.JdbcBackend.Database
    .forDataSource(ds, maxConnections = Some(cfg.maxPoolSize))

  def migrate(): Unit =
    if (cfg.runFlyway) {
      val result = Flyway.configure()
        .dataSource(ds)
        .locations("classpath:db/migration")
        .validateOnMigrate(true)
        .baselineOnMigrate(true)
        .load()
        .migrate()
      log.info(
        "Flyway migration complete: {} migration(s) applied, schema is now at version {}",
        result.migrationsExecuted: Any,
        Option(result.targetSchemaVersion).getOrElse("<empty>"): Any
      )
    }

  def close(): Unit = {
    db.close()
    ds.close()
  }
}

