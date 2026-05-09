package com.ascend.repository.slick

import com.ascend.domain.plan.PlanCode
import com.ascend.domain.user.{User, UserId}

import java.time.Instant

final class UserRepo(val tables: Tables)(implicit ec: scala.concurrent.ExecutionContext) {
  import tables.profile.api._

  def findByEmail(email: String): DBIO[Option[User]] =
    tables.users.filter(_.email === email).result.headOption

  def findById(id: UserId): DBIO[Option[User]] =
    tables.users.filter(_.id === id.value).result.headOption

  /** Acquire a row-level lock on the user row inside the surrounding transaction. */
  def lockById(id: UserId): DBIO[Option[User]] =
    tables.users.filter(_.id === id.value).forUpdate.result.headOption

  def create(email: String, passwordHash: String, planCode: PlanCode): DBIO[User] = {
    val now = Instant.now()
    val insert =
      (tables.users.map(u => (u.email, u.passwordHash, u.planCode, u.createdAt, u.updatedAt))
        returning tables.users.map(_.id)) += ((email, passwordHash, planCode.value, now, now))
    insert.map(id => User(UserId(id), email, passwordHash, planCode, now, now))
  }

  def updatePlan(id: UserId, planCode: PlanCode): DBIO[Int] =
    tables.users
      .filter(_.id === id.value)
      .map(u => (u.planCode, u.updatedAt))
      .update((planCode.value, Instant.now()))
}

