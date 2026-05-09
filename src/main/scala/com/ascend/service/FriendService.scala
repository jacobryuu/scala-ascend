package com.ascend.service

import com.ascend.db.Database
import com.ascend.domain.friend.{Friendship, FriendshipId, FriendshipStatus}
import com.ascend.domain.user.UserId
import com.ascend.observability.AuditLog
import com.ascend.repository.slick.{FriendRepo, PlanRepo, UserRepo}

import scala.concurrent.{ExecutionContext, Future}

final class FriendService(
    db: Database,
    userRepo: UserRepo,
    planRepo: PlanRepo,
    friendRepo: FriendRepo
)(implicit ec: ExecutionContext) {
  import db.profile.api._

  /** Compute the active friend limit for a user (DB action). Assumes the caller has
    * already locked the user row when serializability matters. */
  private def limitDBIO(userId: UserId): DBIO[Int] =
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
    } yield p.maxFriends

  def request(requester: UserId, addressee: UserId): Future[Friendship] = db.db.run {
    (for {
      _ <- if (requester.value == addressee.value)
             DBIO.failed(AppError.CannotFriendSelf)
           else DBIO.successful(())
      // Lock requester row to serialize with concurrent accepts/changePlan/requests.
      _ <- userRepo.lockById(requester)
      addrOpt <- userRepo.findById(addressee)
      _       <- addrOpt match {
                   case Some(_) => DBIO.successful(())
                   case None    => DBIO.failed(AppError.NotFound(s"user ${addressee.value}"))
                 }
      existing <- friendRepo.findBetween(requester, addressee)
      _        <- existing match {
                    // Any prior row (pending/accepted/rejected/cancelled/blocked) blocks
                    // a new request. The recipient retains control: a rejected user
                    // cannot retry by spamming. Re-friending after rejection requires
                    // explicit rehabilitation (out of scope here).
                    case Some(_) => DBIO.failed(AppError.FriendshipAlreadyExists)
                    case None    => DBIO.successful(())
                  }
      // Pre-check: requester's accepted count must be below their plan's limit.
      accepted <- friendRepo.countAccepted(requester)
      limit    <- limitDBIO(requester)
      _        <- if (accepted >= limit) DBIO.failed(AppError.FriendLimitReached)
                  else DBIO.successful(())
      created <- friendRepo.create(requester, addressee)
    } yield created).transactionally
  }.map { f =>
    AuditLog.event("friend.request", "actor" -> f.requesterId.value,
      "addressee" -> f.addresseeId.value, "friendshipId" -> f.id.value)
    f
  }

  def accept(actor: UserId, friendshipId: FriendshipId): Future[Friendship] = db.db.run {
    (for {
      fOpt <- friendRepo.lockById(friendshipId)
      f    <- fOpt match {
                case Some(f) => DBIO.successful(f)
                case None    => DBIO.failed(AppError.NotFound(s"friendship ${friendshipId.value}"))
              }
      _ <- if (f.addresseeId != actor) DBIO.failed(AppError.Forbidden) else DBIO.successful(())
      _ <- if (f.status != FriendshipStatus.Pending)
             DBIO.failed(AppError.InvalidStateTransition(s"cannot accept a ${f.status.value} request"))
           else DBIO.successful(())
      // Lock both user rows in a deterministic order to avoid deadlocks.
      first  = if (f.requesterId.value < f.addresseeId.value) f.requesterId else f.addresseeId
      second = if (f.requesterId.value < f.addresseeId.value) f.addresseeId else f.requesterId
      _ <- userRepo.lockById(first)
      _ <- userRepo.lockById(second)
      requesterAccepted <- friendRepo.countAccepted(f.requesterId)
      requesterLimit    <- limitDBIO(f.requesterId)
      addresseeAccepted <- friendRepo.countAccepted(f.addresseeId)
      addresseeLimit    <- limitDBIO(f.addresseeId)
      _ <- if (requesterAccepted >= requesterLimit || addresseeAccepted >= addresseeLimit)
             DBIO.failed(AppError.FriendLimitReached)
           else DBIO.successful(())
      _ <- friendRepo.updateStatus(f.id, FriendshipStatus.Accepted)
    } yield f.copy(status = FriendshipStatus.Accepted)).transactionally
  }.map { f =>
    AuditLog.event("friend.accept", "actor" -> actor.value, "friendshipId" -> f.id.value,
      "requester" -> f.requesterId.value, "addressee" -> f.addresseeId.value)
    f
  }

  def reject(actor: UserId, friendshipId: FriendshipId): Future[Friendship] = db.db.run {
    (for {
      fOpt <- friendRepo.lockById(friendshipId)
      f    <- fOpt match {
                case Some(f) => DBIO.successful(f)
                case None    => DBIO.failed(AppError.NotFound(s"friendship ${friendshipId.value}"))
              }
      _ <- if (f.addresseeId != actor) DBIO.failed(AppError.Forbidden) else DBIO.successful(())
      _ <- if (f.status != FriendshipStatus.Pending)
             DBIO.failed(AppError.InvalidStateTransition(s"cannot reject a ${f.status.value} request"))
           else DBIO.successful(())
      _ <- friendRepo.updateStatus(f.id, FriendshipStatus.Rejected)
    } yield f.copy(status = FriendshipStatus.Rejected)).transactionally
  }.map { f =>
    AuditLog.event("friend.reject", "actor" -> actor.value, "friendshipId" -> f.id.value)
    f
  }

  def cancel(actor: UserId, friendshipId: FriendshipId): Future[Unit] = db.db.run {
    (for {
      fOpt <- friendRepo.lockById(friendshipId)
      f    <- fOpt match {
                case Some(f) => DBIO.successful(f)
                case None    => DBIO.failed(AppError.NotFound(s"friendship ${friendshipId.value}"))
              }
      _ <- if (f.requesterId != actor) DBIO.failed(AppError.Forbidden) else DBIO.successful(())
      _ <- if (f.status != FriendshipStatus.Pending)
             DBIO.failed(AppError.InvalidStateTransition(s"cannot cancel a ${f.status.value} request"))
           else DBIO.successful(())
      _ <- friendRepo.updateStatus(f.id, FriendshipStatus.Cancelled)
    } yield ()).transactionally
  }.map { _ =>
    AuditLog.event("friend.cancel", "actor" -> actor.value, "friendshipId" -> friendshipId.value)
    ()
  }

  def unfriend(actor: UserId, other: UserId): Future[Unit] = db.db.run {
    val first  = if (actor.value < other.value) actor else other
    val second = if (actor.value < other.value) other else actor
    (for {
      _ <- userRepo.lockById(first)
      _ <- userRepo.lockById(second)
      fOpt <- friendRepo.findBetween(actor, other)
      f    <- fOpt match {
                case Some(f) if f.status == FriendshipStatus.Accepted => DBIO.successful(f)
                case Some(f) =>
                  DBIO.failed(
                    AppError.InvalidStateTransition(
                      s"friendship is in state ${f.status.value}, not accepted"
                    )
                  )
                case None => DBIO.failed(AppError.NotFound("friendship"))
              }
      _ <- friendRepo.delete(f.id)
    } yield ()).transactionally
  }.map { _ =>
    AuditLog.event("friend.unfriend", "actor" -> actor.value, "other" -> other.value)
    ()
  }

  def listAccepted(userId: UserId, limit: Int, offset: Int): Future[Seq[Friendship]] =
    db.db.run(friendRepo.listAccepted(userId, limit, offset))

  def listIncoming(userId: UserId, limit: Int, offset: Int): Future[Seq[Friendship]] =
    db.db.run(friendRepo.listIncomingPending(userId, limit, offset))

  def listOutgoing(userId: UserId, limit: Int, offset: Int): Future[Seq[Friendship]] =
    db.db.run(friendRepo.listOutgoingPending(userId, limit, offset))

  def countAccepted(userId: UserId): Future[Int] =
    db.db.run(friendRepo.countAccepted(userId))
}

