package com.ascend.http.routes

import com.ascend.domain.friend.FriendshipId
import com.ascend.domain.user.UserId
import com.ascend.http.{AuthDirectives, JsonSupport, Pagination}
import com.ascend.http.JsonFormats._
import com.ascend.http.JsonSupport._
import com.ascend.http.dto.Responses.FriendshipResponse
import com.ascend.service.FriendService
import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.Route

import scala.concurrent.ExecutionContext

final class FriendRoutes(authDir: AuthDirectives, friendService: FriendService)(implicit
    ec: ExecutionContext
) {
  private def asResponse(fs: Seq[com.ascend.domain.friend.Friendship]) =
    fs.map(FriendshipResponse.fromDomain)

  val routes: Route =
    pathPrefix("friends") {
      authDir.authenticated { uid =>
        concat(
          pathPrefix("requests") {
            concat(
              pathEndOrSingleSlash {
                concat(
                  post {
                    entity(as[FriendRequestRequest]) { req =>
                      if (req.addresseeId <= 0)
                        complete(
                          StatusCodes.BadRequest,
                          JsonSupport.errorJson("INVALID_INPUT", "addresseeId must be positive")
                        )(JsonSupport.circeJsonMarshaller)
                      else
                        onSuccess(friendService.request(uid, UserId(req.addresseeId))) { f =>
                          complete(StatusCodes.Created, FriendshipResponse.fromDomain(f))
                        }
                    }
                  },
                  get {
                    Pagination.fromQuery() { page =>
                      parameter("box".?) {
                        case Some("incoming") =>
                          onSuccess(friendService.listIncoming(uid, page.limit, page.offset)) { rs =>
                            complete(StatusCodes.OK, asResponse(rs))
                          }
                        case Some("outgoing") =>
                          onSuccess(friendService.listOutgoing(uid, page.limit, page.offset)) { rs =>
                            complete(StatusCodes.OK, asResponse(rs))
                          }
                        case Some(other) =>
                          complete(
                            StatusCodes.BadRequest,
                            JsonSupport.errorJson("INVALID_INPUT", s"unknown box: $other")
                          )(JsonSupport.circeJsonMarshaller)
                        case None =>
                          complete(
                            StatusCodes.BadRequest,
                            JsonSupport.errorJson("INVALID_INPUT", "box query parameter is required")
                          )(JsonSupport.circeJsonMarshaller)
                      }
                    }
                  }
                )
              },
              path(LongNumber / "accept") { id =>
                post {
                  onSuccess(friendService.accept(uid, FriendshipId(id))) { f =>
                    complete(StatusCodes.OK, FriendshipResponse.fromDomain(f))
                  }
                }
              },
              path(LongNumber / "reject") { id =>
                post {
                  onSuccess(friendService.reject(uid, FriendshipId(id))) { f =>
                    complete(StatusCodes.OK, FriendshipResponse.fromDomain(f))
                  }
                }
              },
              path(LongNumber) { id =>
                delete {
                  complete(
                    friendService.cancel(uid, FriendshipId(id))
                      .map(_ => StatusCodes.NoContent)
                  )
                }
              }
            )
          },
          pathEndOrSingleSlash {
            get {
              Pagination.fromQuery() { page =>
                onSuccess(friendService.listAccepted(uid, page.limit, page.offset)) { fs =>
                  complete(StatusCodes.OK, asResponse(fs))
                }
              }
            }
          },
          path(LongNumber) { otherId =>
            delete {
              if (otherId <= 0)
                complete(
                  StatusCodes.BadRequest,
                  JsonSupport.errorJson("INVALID_INPUT", "userId must be positive")
                )(JsonSupport.circeJsonMarshaller)
              else
                complete(
                  friendService.unfriend(uid, UserId(otherId))
                    .map(_ => StatusCodes.NoContent)
                )
            }
          }
        )
      }
    }
}

