// sbt-native-packager: produces a runnable stage directory under
// target/universal/stage/ via `sbt stage`. We copy that into a slim JRE image
// in Dockerfile to avoid baking sbt into the runtime container.
addSbtPlugin("com.github.sbt" % "sbt-native-packager" % "1.10.4")

