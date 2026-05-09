package com.ascend.domain.user

import com.ascend.domain.plan.PlanCode
import java.time.Instant

final case class UserId(value: Long) extends AnyVal

final case class User(
    id: UserId,
    email: String,
    passwordHash: String,
    planCode: PlanCode,
    createdAt: Instant,
    updatedAt: Instant
)
