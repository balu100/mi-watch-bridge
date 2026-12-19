package com.lindepuu.mibridge.manager

import java.io.File
import java.io.FileNotFoundException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.Properties

/**
 * One writer per file (UI for config, :keepalive for status). Readers in the
 * other process must never clean up .new: it may be that writer's live staging file.
 * All files are in the same private directory, permitting atomic rename.
 */
internal object BridgePropertySnapshot {
    private fun backup(file: File) = File(file.parentFile, "${file.name}.bak")

    fun read(file: File): Properties {
        // Old Android AtomicFile stores the last committed version in .bak.
        // Look without renaming it; only its owner migrates on a later write.
        val legacy = backup(file)
        val input = if (legacy.isFile) {
            try {
                legacy.inputStream()
            } catch (_: FileNotFoundException) {
                // A concurrent writer may just have restored .bak to the base name.
                file.inputStream()
            }
        } else file.inputStream()
        return input.use { stream -> Properties().apply { load(stream) } }
    }

    fun write(file: File, serialize: (OutputStream) -> Unit) {
        val dest = file.toPath()
        val legacy = backup(file)
        if (legacy.isFile) Files.move(legacy.toPath(), dest, ATOMIC_MOVE, REPLACE_EXISTING)
        val staged = File(file.parentFile, "${file.name}.new")
        try {
            staged.outputStream().use { out ->
                serialize(out)
                out.fd.sync()
            }
            Files.move(staged.toPath(), dest, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            // Handles serialization, sync and rename failures; the committed base survives.
            staged.delete()
        }
    }
}
