package com.ascend.repository.slick

import com.ascend.domain.friend.{Friendship, FriendshipId, FriendshipStatus}
import com.ascend.domain.user.UserId

import java.time.Instant

final class FriendRepo(val tables: Tables)(implicit ec: scala.concurrent.ExecutionContext) {
  import tables.profile.api._
  import tables.friendshipStatusColumn // bring the FriendshipStatus column type into implicit scope

  /** Pair lookup ignoring direction. */
  def findBetween(a: UserId, b: UserId): DBIO[Option[Friendship]] =
    tables.friendships
      .filter { f =>
        (f.requesterId === a.value && f.addresseeId === b.value) ||
        (f.requesterId === b.value && f.addresseeId === a.value)
      }
      .result
      .headOption

  def findById(id: FriendshipId): DBIO[Option[Friendship]] =
    tables.friendships.filter(_.id === id.value).result.headOption

  def lockById(id: FriendshipId): DBIO[Option[Friendship]] =
    tables.friendships.filter(_.id === id.value).forUpdate.result.headOption

  def create(requester: UserId, addressee: UserId): DBIO[Friendship] = {
    val now = Instant.now()
    val insert =
      (tables.friendships.map(f =>
        (f.requesterId, f.addresseeId, f.status, f.createdAt, f.updatedAt)
      ) returning tables.friendships.map(_.id)) +=
        ((requester.value, addressee.value, FriendshipStatus.Pending, now, now))
    insert.map(id =>
      Friendship(FriendshipId(id), requester, addressee, FriendshipStatus.Pending, now, now)
    )
  }

  def updateStatus(id: FriendshipId, status: FriendshipStatus): DBIO[Int] =
    tables.friendships
      .filter(_.id === id.value)
      .map(f => (f.status, f.updatedAt))
      .update((status, Instant.now()))

  def delete(id: FriendshipId): DBIO[Int] =
    tables.friendships.filter(_.id === id.value).delete

  def countAccepted(userId: UserId): DBIO[Int] =
    tables.friendships
      .filter { f =>
        f.status === (FriendshipStatus.Accepted: FriendshipStatus) &&
        (f.requesterId === userId.value || f.addresseeId === userId.value)
      }
      .length
      .result

  def listAccepted(userId: UserId, limit: Int, offset: Int): DBIO[Seq[Friendship]] =
    tables.friendships
      .filter { f =>
        f.status === (FriendshipStatus.Accepted: FriendshipStatus) &&
        (f.requesterId === userId.value || f.addresseeId === userId.value)
      }
      .sortBy(f => (f.updatedAt.desc, f.id.desc))
      .drop(offset.toLong)
      .take(limit.toLong)
      .result

  def listIncomingPending(userId: UserId, limit: Int, offset: Int): DBIO[Seq[Friendship]] =
    tables.friendships
      .filter(f =>
        f.addresseeId === userId.value &&
        f.status === (FriendshipStatus.Pending: FriendshipStatus)
      )
      .sortBy(f => (f.createdAt.desc, f.id.desc))
      .drop(offset.toLong)
      .take(limit.toLong)
      .result

  def listOutgoingPending(userId: UserId, limit: Int, offset: Int): DBIO[Seq[Friendship]] =
    tables.friendships
      .filter(f =>
        f.requesterId === userId.value &&
        f.status === (FriendshipStatus.Pending: FriendshipStatus)
      )
      .sortBy(f => (f.createdAt.desc, f.id.desc))
      .drop(offset.toLong)
      .take(limit.toLong)
      .result
}

