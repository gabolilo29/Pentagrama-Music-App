package com.pentasax.desktop.storage

import com.pentasax.desktop.domain.DesktopScore
import com.pentasax.desktop.domain.SampleScores
import com.pentasax.desktop.export.DesktopScoreExporter
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Local desktop library store saving scores as portable MusicXML 4.0 files inside `~/.pentasax/scores/`.
 * Seeds the starter library (led by Alto Sax Eb) only when the folder is completely empty.
 */
class LocalScoreStore(
    private val scoresDir: File = File(System.getProperty("user.home"), ".pentasax/scores")
) {
    init {
        scoresDir.mkdirs()
    }

    fun directoryPath(): String = scoresDir.absolutePath

    fun loadAll(): List<DesktopScore> {
        val files = scoresDir.listFiles { f -> f.isFile && f.extension.lowercase() in setOf("musicxml", "xml") }
            .orEmpty()
            .sortedByDescending { it.lastModified() }

        if (files.isEmpty()) {
            val seeds = SampleScores.initialLibrary()
            seeds.forEach { save(it) }
            return seeds
        }

        return files.mapNotNull { file ->
            runCatching {
                val xml = file.readText(StandardCharsets.UTF_8)
                DesktopScoreExporter.importMusicXml(
                    xmlText = xml,
                    fallbackTitle = file.nameWithoutExtension,
                    explicitId = file.nameWithoutExtension
                ).getOrNull()
            }.getOrNull()
        }
    }

    fun save(score: DesktopScore) {
        scoresDir.mkdirs()
        val safeId = score.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "score_${System.currentTimeMillis()}" }
        val file = File(scoresDir, "$safeId.musicxml")
        val xml = DesktopScoreExporter.generateMusicXml(score, score.instrument)
        file.writeText(xml, StandardCharsets.UTF_8)
    }

    fun delete(scoreId: String) {
        val safeId = scoreId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        File(scoresDir, "$safeId.musicxml").takeIf { it.exists() }?.delete()
    }
}
