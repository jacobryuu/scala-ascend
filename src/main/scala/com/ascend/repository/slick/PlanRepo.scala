package com.ascend.repository.slick

import com.ascend.domain.plan.{Plan, PlanCode}

final class PlanRepo(val tables: Tables) {
  import tables.profile.api._

  def findActive(code: PlanCode): DBIO[Option[Plan]] =
    tables.plans.filter(p => p.code === code.value && p.isActive).result.headOption

  def get(code: PlanCode): DBIO[Option[Plan]] =
    tables.plans.filter(_.code === code.value).result.headOption

  def listActive(limit: Int, offset: Int): DBIO[Seq[Plan]] =
    tables.plans
      .filter(_.isActive)
      .sortBy(p => (p.maxFriends, p.code))
      .drop(offset.toLong)
      .take(limit.toLong)
      .result

  def findDefault: DBIO[Option[Plan]] =
    tables.plans.filter(p => p.isActive && p.isDefault).result.headOption
}

