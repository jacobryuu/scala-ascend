ThisBuild / scalaVersion := "2.13.14"
ThisBuild / organization := "com.ascend"
ThisBuild / version      := "0.1.0-SNAPSHOT"

val pekkoVersion     = "1.1.2"
val pekkoHttpVersion = "1.1.0"
val slickVersion     = "3.5.2"
val flywayVersion    = "10.20.1"
val circeVersion     = "0.14.10"
val jwtVersion       = "10.0.1"

lazy val root = (project in file("."))
  .enablePlugins(JavaAppPackaging)
  .settings(
    name := "scala-ascend",
    libraryDependencies ++= Seq(
      // Pekko
      "org.apache.pekko" %% "pekko-actor-typed"       % pekkoVersion,
      "org.apache.pekko" %% "pekko-stream"            % pekkoVersion,
      "org.apache.pekko" %% "pekko-http"              % pekkoHttpVersion,

      // JSON (circe) - integrated with Pekko HTTP via local helper (http/JsonSupport.scala)
      "io.circe" %% "circe-core"    % circeVersion,
      "io.circe" %% "circe-generic" % circeVersion,
      "io.circe" %% "circe-parser"  % circeVersion,

      // Slick + JDBC
      "com.typesafe.slick" %% "slick"          % slickVersion,
      "com.typesafe.slick" %% "slick-hikaricp" % slickVersion,
      "org.postgresql"      % "postgresql"     % "42.7.4",

      // Flyway
      "org.flywaydb" % "flyway-core"                % flywayVersion,
      "org.flywaydb" % "flyway-database-postgresql" % flywayVersion,

      // JWT + BCrypt
      "com.github.jwt-scala" %% "jwt-circe" % jwtVersion,
      "org.mindrot"           % "jbcrypt"   % "0.4",

      // Config + logging
      "com.github.pureconfig" %% "pureconfig"      % "0.17.7",
      "ch.qos.logback"         % "logback-classic" % "1.5.12",

      // Tests
      "org.apache.pekko" %% "pekko-http-testkit"        % pekkoHttpVersion % Test,
      "org.apache.pekko" %% "pekko-actor-testkit-typed" % pekkoVersion     % Test,
      "org.apache.pekko" %% "pekko-stream-testkit"      % pekkoVersion     % Test,
      "org.scalatest"    %% "scalatest"                 % "3.2.19"         % Test,
      "com.h2database"    % "h2"                        % "2.3.232"        % Test
    ),
    scalacOptions ++= Seq(
      "-deprecation",
      "-feature",
      "-unchecked",
      "-Xlint:_",
      "-Wunused:imports"
    ),
    Test / fork := true,
    run / fork  := true,

    // Native packager: produced launch script name + runtime JVM defaults.
    Compile / mainClass := Some("com.ascend.Main"),
    executableScriptName := "scala-ascend",
    Universal / javaOptions ++= Seq(
      "-J-XX:+ExitOnOutOfMemoryError",
      "-J-XX:MaxRAMPercentage=75.0",
      "-J-Dfile.encoding=UTF-8"
    )
  )
