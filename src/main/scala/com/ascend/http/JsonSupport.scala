package com.ascend.http

import io.circe.parser._
import io.circe.syntax._
import io.circe.{Decoder, Encoder, Json}
import org.apache.pekko.http.scaladsl.marshalling.{Marshaller, ToEntityMarshaller}
import org.apache.pekko.http.scaladsl.model.{ContentTypeRange, ContentTypes, HttpEntity, MediaTypes}
import org.apache.pekko.http.scaladsl.unmarshalling.{FromEntityUnmarshaller, Unmarshaller}
import org.slf4j.LoggerFactory

import scala.collection.immutable

/** Lightweight Pekko HTTP <-> circe glue (kept local to avoid extra dependencies). */
object JsonSupport {
  private val log = LoggerFactory.getLogger(getClass)

  /** Distinct exception so the error handler can map it to 400 without leaking circe internals. */
  final class JsonParseException(message: String) extends RuntimeException(message)

  implicit def circeMarshaller[A](implicit enc: Encoder[A]): ToEntityMarshaller[A] =
    Marshaller
      .withFixedContentType(ContentTypes.`application/json`) { value: A =>
        HttpEntity(ContentTypes.`application/json`, enc(value).noSpaces)
      }

  implicit def circeJsonMarshaller: ToEntityMarshaller[Json] =
    Marshaller
      .withFixedContentType(ContentTypes.`application/json`) { value: Json =>
        HttpEntity(ContentTypes.`application/json`, value.noSpaces)
      }

  implicit def circeUnmarshaller[A](implicit dec: Decoder[A]): FromEntityUnmarshaller[A] = {
    val ranges: immutable.Seq[ContentTypeRange] =
      immutable.Seq(ContentTypeRange(MediaTypes.`application/json`))
    Unmarshaller.byteStringUnmarshaller
      .forContentTypes(ranges: _*)
      .map { bs =>
        val str = bs.utf8String
        decode[A](str) match {
          case Right(v) => v
          case Left(e)  =>
            // Log the detailed circe error internally; expose only a generic message.
            log.debug("JSON parse error: {}", e.getMessage)
            throw new JsonParseException("invalid JSON body")
        }
      }
  }

  /** Standard error envelope. */
  def errorJson(code: String, message: String): Json =
    Json.obj("error" -> code.asJson, "message" -> message.asJson)
}

