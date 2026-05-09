package com.ascend.observability

import org.slf4j.{Logger, LoggerFactory}

/** Dedicated logger for security-sensitive events. Routed to its own appender by
  * logback configuration so it can be shipped to a separate audit log sink.
  */
object AuditLog {
  val logger: Logger = LoggerFactory.getLogger("audit")

  def event(kind: String, kv: (String, Any)*): Unit = {
    val rendered = kv.map { case (k, v) => s"$k=${render(v)}" }.mkString(" ")
    logger.info("{} {}", kind, rendered)
  }

  private def render(v: Any): String = v match {
    case null      => "-"
    case s: String => if (s.contains(' ')) s""""$s"""" else s
    case other     => other.toString
  }
}
