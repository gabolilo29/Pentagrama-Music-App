package com.example.domain

object SampleScores {
    data class StarterScoreTemplate(
        val id: String,
        val title: String,
        val composer: String,
        val subtitle: String,
        val instrument: InstrumentSpec,
        val tempoBpm: Long,
        val timeSigNumerator: Long,
        val timeSigDenominator: Long,
        val keyFifths: Long,
        val notes: List<ScoreNote>
    )

    val templates: List<StarterScoreTemplate> = listOf(
        StarterScoreTemplate(
            id = "melodia_saxo_alto",
            title = "Nocturno en Mib",
            composer = "Estudio de Saxo Alto",
            subtitle = "Frase expresiva para saxofón alto en Mib",
            instrument = InstrumentSpec.SAX_ALTO_EB,
            tempoBpm = 92L,
            timeSigNumerator = 4L,
            timeSigDenominator = 4L,
            keyFifths = -3L, // Concert Eb major -> Written C major for Alto Sax Eb!
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(55, 1.0), // G3 (written E4)
                    ScoreNote(58, 0.5), // Bb3 (written G4)
                    ScoreNote(63, 1.5), // Eb4 (written C5)
                    ScoreNote(62, 1.0), // D4 (written B4)
                    ScoreNote(60, 1.0), // C4 (written A4)
                    ScoreNote(58, 1.0), // Bb3 (written G4)
                    ScoreNote(56, 0.5), // Ab3 (written F4)
                    ScoreNote(55, 1.5), // G3 (written E4)
                    ScoreNote(58, 1.0), // Bb3 (written G4)
                    ScoreNote(60, 1.0), // C4 (written A4)
                    ScoreNote(62, 1.0), // D4 (written B4)
                    ScoreNote(63, 3.0), // Eb4 (written C5)
                    ScoreNote(0, 1.0)
                )
            )
        ),
        StarterScoreTemplate(
            id = "fanfarria_sib",
            title = "Fanfarria en Sib",
            composer = "Estudio de Metales",
            subtitle = "Arpegio clásico para trompeta en Sib",
            instrument = InstrumentSpec.TRUMPET_BB,
            tempoBpm = 116L,
            timeSigNumerator = 4L,
            timeSigDenominator = 4L,
            keyFifths = -2L, // Concert Bb major -> Written C major for Trumpet Bb!
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(58, 1.0), // Bb3 (written C4)
                    ScoreNote(62, 0.5), // D4 (written E4)
                    ScoreNote(65, 0.5), // F4 (written G4)
                    ScoreNote(70, 1.5), // Bb4 (written C5)
                    ScoreNote(69, 0.5), // A4 (written B4)
                    ScoreNote(67, 1.0), // G4 (written A4)
                    ScoreNote(65, 1.0), // F4 (written G4)
                    ScoreNote(62, 2.0), // D4 (written E4)
                    ScoreNote(63, 1.0), // Eb4 (written F4)
                    ScoreNote(65, 1.0), // F4 (written G4)
                    ScoreNote(67, 1.0), // G4 (written A4)
                    ScoreNote(69, 1.0), // A4 (written B4)
                    ScoreNote(70, 3.0), // Bb4 (written C5)
                    ScoreNote(0, 1.0)
                )
            )
        ),
        StarterScoreTemplate(
            id = "blues_saxo_tenor",
            title = "Motivo Blues de Medianoche",
            composer = "Cuaderno de Jazz",
            subtitle = "Línea melódica con swing para saxo tenor",
            instrument = InstrumentSpec.SAX_TENOR_BB,
            tempoBpm = 104L,
            timeSigNumerator = 4L,
            timeSigDenominator = 4L,
            keyFifths = -3L, // Concert Eb major -> Written F major for Tenor Sax Bb
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(51, 0.5), // Eb3
                    ScoreNote(54, 0.5), // F#3
                    ScoreNote(56, 1.0), // Ab3
                    ScoreNote(57, 0.5), // A3
                    ScoreNote(58, 1.5), // Bb3
                    ScoreNote(56, 1.0), // Ab3
                    ScoreNote(54, 1.0), // F#3
                    ScoreNote(51, 2.0), // Eb3
                    ScoreNote(58, 0.5), // Bb3
                    ScoreNote(61, 0.5), // Db4
                    ScoreNote(63, 1.0), // Eb4
                    ScoreNote(61, 0.5), // Db4
                    ScoreNote(58, 1.5), // Bb3
                    ScoreNote(56, 1.0), // Ab3
                    ScoreNote(58, 1.0), // Bb3
                    ScoreNote(63, 2.0)  // Eb4
                )
            )
        ),
        StarterScoreTemplate(
            id = "coral_trombon",
            title = "Coral en Fa Mayor",
            composer = "Estudio de Afinación",
            subtitle = "Notas largas de sonoridad para trombón",
            instrument = InstrumentSpec.TROMBONE_TENOR,
            tempoBpm = 76L,
            timeSigNumerator = 4L,
            timeSigDenominator = 4L,
            keyFifths = -1L, // F major
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(53, 2.0), // F3
                    ScoreNote(57, 2.0), // A3
                    ScoreNote(60, 2.0), // C4
                    ScoreNote(58, 2.0), // Bb3
                    ScoreNote(57, 2.0), // A3
                    ScoreNote(55, 1.0), // G3
                    ScoreNote(57, 1.0), // A3
                    ScoreNote(53, 4.0)  // F3
                )
            )
        )
    )
}
