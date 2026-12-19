package com.lindepuu.mibridge.manager

import java.io.IOException
import java.nio.file.Files
import java.util.Properties

/** JVM test of the actual storage helper; no watch, timers or thread timing required. */
fun main() {
    val dir = Files.createTempDirectory("bridge-properties-test").toFile()
    try {
        val file = dir.resolve("bridge.properties")
        val staged = dir.resolve("bridge.properties.new")
        val legacy = dir.resolve("bridge.properties.bak")
        fun value() = BridgePropertySnapshot.read(file).getProperty("state")
        fun save(value: String) = BridgePropertySnapshot.write(file) { out ->
            Properties().apply { setProperty("state", value) }.store(out, null)
        }
        check(runCatching { value() }.exceptionOrNull() is java.io.FileNotFoundException)
        save("old")

        // Deterministic interleaving: the other process reads AFTER startWrite but
        // BEFORE commit. It must not delete the staged file or observe its contents.
        BridgePropertySnapshot.write(file) { out ->
            out.write("state=new\n".toByteArray())
            out.flush()
            check(staged.isFile && value() == "old" && staged.isFile)
        }
        check(value() == "new" && !staged.exists())

        check(runCatching {
            BridgePropertySnapshot.write(file) { out ->
                out.write("state=incomplete".toByteArray())
                throw IOException("deliberate write failure")
            }
        }.exceptionOrNull() is IOException)
        check(value() == "new" && !staged.exists())

        legacy.writeText("state=lastCommitted\n")
        file.writeText("state=tornLegacyWrite\n")
        check(value() == "lastCommitted" && legacy.exists())
        save("migrated")
        check(value() == "migrated" && !legacy.exists())

        // Rename failure must propagate, not be logged as successful persistence.
        val blocked = dir.resolve("blocked").apply { mkdir(); resolve("entry").writeText("keep") }
        check(runCatching { BridgePropertySnapshot.write(blocked) { it.write(1) } }.isFailure)
        check(blocked.resolve("entry").readText() == "keep" && !dir.resolve("blocked.new").exists())
        println("BridgePropertySnapshot: all checks passed")
    } finally {
        dir.deleteRecursively()
    }
}
