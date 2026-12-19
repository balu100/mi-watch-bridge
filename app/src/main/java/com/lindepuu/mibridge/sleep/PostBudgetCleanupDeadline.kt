package com.lindepuu.mibridge.sleep

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * A derived, app-private handoff hint, not a second source of DND ownership.
 * Sleep is the only writer. A reader sees the old or the complete new
 * deadline; it never touches the temporary file.
 */
internal class PostBudgetCleanupDeadline(private val file: File) {
    fun publish(boot: Int, elapsed: Long): Boolean = runCatching {
        val temp = File(file.parentFile, "${file.name}.new")
        try {
            temp.writeText("$boot $elapsed")
            Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            true
        } finally {
            temp.delete()
        }
    }.getOrDefault(false)

    fun clear() {
        runCatching { file.delete() }
    }

    fun isDue(elapsed: Long, currentBoot: () -> Int): Boolean {
        if (!file.isFile) return false
        val parts = runCatching { file.readText().trim().split(' ') }.getOrNull() ?: return false
        if (parts.size != 2) return false
        val savedBoot = parts[0].toIntOrNull() ?: return false
        val savedElapsed = parts[1].toLongOrNull() ?: return false
        if (savedBoot < 0 || savedElapsed <= 0L || elapsed < savedElapsed) return false
        // Unknown boot falls back to default-process app/boot/manual recovery.
        return currentBoot() == savedBoot
    }
}
