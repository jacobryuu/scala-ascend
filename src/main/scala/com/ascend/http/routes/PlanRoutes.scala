package com.ascend.http.routes

import com.ascend.http.JsonSupport._
import com.ascend.http.Pagination
import com.ascend.http.dto.Responses.PlanResponse
import com.ascend.service.PlanService
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.Route

import scala.concurrent.ExecutionContext

final class PlanRoutes(planService: PlanService)(implicit ec: ExecutionContext) {
  val routes: Route =
    path("plans") {
      get {
        Pagination.fromQuery() { page =>
          onSuccess(planService.listActive(page.limit, page.offset)) { plans =>
            complete(StatusCodes.OK, plans.map(PlanResponse.fromDomain))
          }
        }
      }
    }
}

