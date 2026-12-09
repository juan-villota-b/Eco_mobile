package com.juanvillota.eco.core

import java.io.File
import java.nio.file.Files
import java.time.ZoneId
import java.time.ZonedDateTime

internal fun newTempDir(): File =
    Files.createTempDirectory("eco-core-test").toFile()

internal fun cleanup(dir: File) {
    dir.deleteRecursively()
}

internal fun localMillis(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int = 0,
): Long = ZonedDateTime.of(year, month, day, hour, minute, second, 0, ZoneId.systemDefault())
    .toInstant()
    .toEpochMilli()

internal fun localZoned(millis: Long): ZonedDateTime =
    ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneId.systemDefault())
