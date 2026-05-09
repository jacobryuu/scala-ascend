package com.ascend.service

import com.ascend.db.Database
import com.ascend.domain.plan.{Plan, PlanCode, PlanLimits}
import com.ascend.domain.user.UserId
import com.ascend.observability.AuditLog
import com.ascend.repository.slick.{FriendRepo, PlanRepo, UserRepo}
import slick.dbio.Effect.Transactional

import scala.concurrent.{ExecutionContext, Future}

final class PlanService(
    db: Database,
    userRepo: UserRepo,
    planRepo: PlanRepo,
    friendRepo: FriendRepo
)(implicit ec: ExecutionContext) {
  import db.profile.api._

  // suppress unused warning
  locally(classOf[Transactional])

  def listActive(limit: Int, offset: Int): Future[Seq[Plan]] =
    db.db.run(planRepo.listActive(limit, offset))

  def limitsFor(userId: UserId): Future[PlanLimits] = db.db.run {
    for {
      uOpt <- userRepo.findById(userId)
      u    <- uOpt match {
                case Some(u) => DBIO.successful(u)
                case None    => DBIO.failed(AppError.NotFound(s"user ${userId.value}"))
              }
      pOpt <- planRepo.findActive(u.planCode)
      p    <- pOpt match {
                case Some(p) => DBIO.successful(p)
                case None    => DBIO.failed(AppError.PlanNotAvailable)
              }
    } yield PlanLimits(p.maxFriends)
  }

  def changePlan(userId: UserId, newPlan: PlanCode): Future[Plan] = db.db.run {
    (for {
      // Lock the user row first to serialize concurrent plan changes / accept calls.
      lockedUser <- userRepo.lockById(userId)
      _ <- lockedUser match {
             case Some(_) => DBIO.successful(())
             case None    => DBIO.failed(AppError.NotFound(s"user ${userId.value}"))
           }
      planOpt <- planRepo.findActive(newPlan)
      plan    <- planOpt match {
                   case Some(p) => DBIO.successful(p)
                   case None    => DBIO.failed(AppError.PlanNotAvailable)
                 }
      acceptedCount <- friendRepo.countAccepted(userId)
      _ <- if (acceptedCount > plan.maxFriends)
             DBIO.failed(
               AppError.InvalidStateTransition(
                 s"current accepted friends ($acceptedCount) exceed new plan limit (${plan.maxFriends})"
               )
             )
           else DBIO.successful(())
      _ <- userRepo.updatePlan(userId, newPlan)
    } yield plan).transactionally
  }.map { plan =>
    AuditLog.event("plan.change", "userId" -> userId.value, "plan" -> plan.code.value)
    plan
  }
}

