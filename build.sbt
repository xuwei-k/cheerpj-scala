lazy val cheerpjScala = project
  .in(file("."))
  .settings(
    scalaVersion := {
      // latest scala version does not work with CheerpJ
      "2.13.18" // scala-steward:off
    },
    name := "cheerpj_scala",
    TaskKey[Unit]("dist") := Def.uncached {
      val dir = file("sources") / "dist"
      IO.delete(dir)
      val Seq(m) = (scalafmt / Compile / fullLinkJS).value.data.publicModules.toSeq
      val src = (scalafmt / Compile / fullLinkJSOutput).value
      val f = src / m.moduleFileName
      val originalContent = IO.read(f)
      val replaced = Seq(
        "import * as $i_fs from \"fs\";",
        "import * as $i_path from \"path\";"
      ).foldLeft(originalContent) { (a, b) =>
        a.replace(b, " ".repeat(b.length))
      }
      assert(originalContent != replaced)
      assert(originalContent.length == replaced.length)
      val srcMap = src / m.sourceMapName.getOrElse(sys.error("source map not found"))
      IO.write(dir / m.moduleFileName, replaced)
      IO.copyFile(srcMap, dir / srcMap.getName)

      val exclude: Set[String] = Set(
      )
      val jarFiles = (Compile / fullClasspathAsJars).value
        .map(_.data)
        .map(fileConverter.value.toPath)
        .map(_.toFile)
        .filterNot(f => exclude(f.getName))
      def jarName(x: File): String = {
        if (x.getName.contains('-')) {
          x.getName.split('-').dropRight(1).mkString("", "-", ".jar")
        } else {
          x.getName.replace('%', '-')
        }
      }
      val duplicate = jarFiles.groupBy(jarName).collect { case (k, v) if v.size > 1 => v }.toList
      if (duplicate.nonEmpty) {
        sys.error(s"duplicate name!? ${duplicate}")
      }
      jarFiles.foreach { jar =>
        IO.copyFile(jar, dir / jarName(jar))
      }
      IO.write(
        dir / "jar_files.js",
        jarFiles.map(x => s"""  "${jarName(x)}"""").sorted.mkString("export const jarNames = [\n", ",\n", "\n]\n")
      )
    },
    scalacOptions ++= Seq(
      "-deprecation",
    ),
    evictionErrorLevel := Level.Warn,
    libraryDependencies ++= Seq(
      "org.scala-sbt" %% "io" % "1.13.6" % Test,
      "io.circe" %% "circe-parser" % "0.14.17",
      "io.circe" %% "circe-generic" % "0.14.17",
      "org.typelevel" %% "cats-free" % "2.13.0",
      "org.scalatest" %% "scalatest-freespec" % "3.2.20" % Test,
      "org.scala-lang" % "scala-compiler" % scalaVersion.value,
    ),
    Test / classLoaderLayeringStrategy := ClassLoaderLayeringStrategy.Raw,
    Test / fork := true
  )
  .aggregate(testServer, scalafmt)

lazy val testServer = project
  .in(file("test-server"))
  .settings(
    scalaVersion := "2.13.18",
    libraryDependencies ++= Seq(
      "org.scala-sbt" %% "io" % "1.13.6",
      "org.slf4j" % "slf4j-simple" % "2.0.20",
      "ws.unfiltered" %% "unfiltered-filter" % "0.10.5", // scala-steward:off
      "ws.unfiltered" %% "unfiltered-jetty" % "0.10.5", // scala-steward:off
    )
  )

lazy val scalafmt = project
  .in(file("scalafmt"))
  .enablePlugins(ScalaJSPlugin)
  .settings(
    scalaVersion := "2.13.18",
    scalaJSLinkerConfig ~= {
      _.withESFeatures(_.withESVersion(org.scalajs.linker.interface.ESVersion.ES2018))
    },
    scalaJSLinkerConfig ~= { _.withModuleKind(ModuleKind.ESModule) },
    run / fork := true,
    libraryDependencies ++= Seq(
      ("org.scalameta" %% "scalafmt-core" % "3.11.5").withSources(),
    )
  )
