package com.ascend.domain.plan

final case class PlanCode(value: String) extends AnyVal

final case class Plan(
    code: PlanCode,
    name: String,
    maxFriends: Int,
    monthlyPriceCents: Int,
    isActive: Boolean,
    isDefault: Boolean
)

final case class PlanLimits(maxFriends: Int)
