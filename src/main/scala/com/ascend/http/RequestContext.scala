package com.ascend.http

import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.model.headers.RawHeader
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.{Directive0, Directive1}
import org.slf4j.{LoggerFactory, MDC}

import java.util.UUID

object Pagination {
  final case class Page(limit: Int, offset: Int)

  def fromQuery(defaultLimit: Int = 50, maxLimit: Int = 200): Directive1[Page] =
    parameters("limit".as[Int].?, "offset".as[Int].?).tflatMap { case (limOpt, offOpt) =>
      val limit  = limOpt.getOrElse(defaultLimit)
      val offset = offOpt.getOrElse(0)
      if (limit <= 0 || limit > maxLimit || offset < 0) {
        complete(
          StatusCodes.BadRequest,
          JsonSupport.errorJson(
            "INVALID_INPUT",
            s"limit must be in [1,$maxLimit] and offset must be >= 0"
          )
        )(JsonSupport.circeJsonMarshaller)
      } else provide(Page(limit, offset))
    }
}

object SecurityHeaders {
  // Conservative defaults for an API: no framing, no MIME sniffing, no referrer leakage,
  // hide nothing about backend version (we don't add Server). HSTS is the operator's
  // responsibility (set at the TLS terminator).
  private val headers = Vector(
    RawHeader("X-Content-Type-Options", "nosniff"),
    RawHeader("X-Frame-Options", "DENY"),
    RawHeader("Referrer-Policy", "no-referrer"),
    RawHeader("Cache-Control", "no-store")
  )

  val apply: Directive0 =
    mapResponse(r => headers.foldLeft(r)((resp, h) => resp.addHeader(h)))
}

object RequestId {
  val Header = "X-Request-Id"

  /** Extracts (or generates) a request id, exposes it via MDC for the duration of the
    * request handling, and adds it to the response. */
  val withRequestId: Directive1[String] =
    optionalHeaderValueByName(Header).flatMap { incoming =>
      val rid = incoming.filter(s => s.nonEmpty && s.length <= 128)
        .getOrElse(UUID.randomUUID().toString)
      MDC.put("requestId", rid)
      mapResponse(_.addHeader(RawHeader(Header, rid))) & provide(rid)
    }
}

object RequestLogging {
  private val log = LoggerFactory.getLogger("http.access")

  /** Logs each request with method, path, status, latency. Correlation id comes from
    * the surrounding `RequestId.withRequestId` directive (via MDC). */
  val logRequests: Directive0 =
    extractRequest.flatMap { req =>
      val start = System.nanoTime()
      mapResponse { resp =>
        val ms = (System.nanoTime() - start) / 1000000
        log.info(
          "{} {} -> {} ({}ms)",
          req.method.value,
          req.uri.path.toString(): Any,
          resp.status.intValue(): Any,
          ms: Any
        )
        resp
      }
    }
}
