package com.ascend

import com.ascend.config.AppConfig
import com.ascend.db.Database
import com.ascend.http.{ApiRoutes, AuthDirectives}
import com.ascend.http.routes.{AuthRoutes, FriendRoutes, PlanRoutes, UserRoutes}
import com.ascend.repository.slick.{FriendRepo, PlanRepo, Tables, UserRepo}
import com.ascend.security.{JwtIssuer, PasswordHasher}
import com.ascend.service.{AuthService, FriendService, PlanService}
import org.apache.pekko.actor.typed.ActorSystem
import org.apache.pekko.actor.typed.scaladsl.Behaviors
import org.apache.pekko.http.scaladsl.Http
import org.slf4j.LoggerFactory

import scala.concurrent.duration._
import scala.concurrent.{Await, ExecutionContext}
import scala.util.{Failure, Success}

object Main {
  private val log = LoggerFactory.getLogger(getClass)

  def main(args: Array[String]): Unit = {
    val cfg = try AppConfig.load()
    catch {
      case ex: Throwable =>
        log.error("failed to load configuration", ex)
        sys.exit(2)
        throw ex // unreachable, keeps the type
    }

    implicit val system: ActorSystem[Nothing] =
      ActorSystem(Behaviors.empty, "scala-ascend")
    implicit val ec: ExecutionContext = system.executionContext

    val db = new Database(cfg.db)
    try db.migrate()
    catch {
      case ex: Throwable =>
        log.error("database migration failed; aborting startup", ex)
        db.close()
        system.terminate()
        Await.ready(system.whenTerminated, 10.seconds)
        sys.exit(3)
    }

    val tables     = new Tables(db.profile)
    val userRepo   = new UserRepo(tables)
    val planRepo   = new PlanRepo(tables)
    val friendRepo = new FriendRepo(tables)

    val hasher        = PasswordHasher.fromConfig(cfg.security)
    val jwt           = new JwtIssuer(cfg.jwt)
    val authDir       = new AuthDirectives(jwt)
    val authService   = new AuthService(db, userRepo, planRepo, hasher, jwt, cfg.jwt, cfg.security)
    val planService   = new PlanService(db, userRepo, planRepo, friendRepo)
    val friendService = new FriendService(db, userRepo, planRepo, friendRepo)

    val api = new ApiRoutes(
      new AuthRoutes(authService),
      new UserRoutes(authDir, authService, planService, friendService),
      new PlanRoutes(planService),
      new FriendRoutes(authDir, friendService),
      db,
      cfg.http.maxRequestBytes
    )

    val bindingF = Http().newServerAt(cfg.http.host, cfg.http.port).bind(api.routes)
    bindingF.onComplete {
      case Success(b) =>
        log.info(s"scala-ascend listening on ${b.localAddress}")
      case Failure(ex) =>
        log.error("failed to bind HTTP server", ex)
        db.close()
        system.terminate()
        Await.ready(system.whenTerminated, 10.seconds)
        sys.exit(4)
    }

    sys.addShutdownHook {
      log.info("shutting down...")
      try {
        val unbound = bindingF.flatMap(_.unbind())
        Await.ready(unbound, 10.seconds)
      } catch {
        case ex: Throwable => log.warn("error while unbinding", ex)
      }
      db.close()
      system.terminate()
      Await.ready(system.whenTerminated, 10.seconds)
      ()
    }
  }
}

