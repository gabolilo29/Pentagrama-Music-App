package com.pentasax.desktop.domain

object SampleScores {
    fun initialLibrary(): List<DesktopScore> = listOf(
        DesktopScore(
            id = "nocturno_saxo_alto",
            title = "Nocturno en Mib",
            composer = "Estudio de Saxo Alto",
            instrumentKey = InstrumentSpec.SAX_ALTO_EB.key,
            tempoBpm = 92,
            timeSigNumerator = 4,
            timeSigDenominator = 4,
            keyFifths = -3,
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(55, 1.0), ScoreNote(58, 0.5), ScoreNote(63, 1.5), ScoreNote(62, 1.0),
                    ScoreNote(60, 1.0), ScoreNote(58, 1.0), ScoreNote(56, 0.5), ScoreNote(55, 1.5),
                    ScoreNote(58, 1.0), ScoreNote(60, 1.0), ScoreNote(62, 1.0), ScoreNote(63, 3.0),
                    ScoreNote(0, 1.0)
                )
            )
        ),
        DesktopScore(
            id = "blues_saxo_tenor",
            title = "Motivo Blues de Medianoche",
            composer = "Cuaderno de Jazz",
            instrumentKey = InstrumentSpec.SAX_TENOR_BB.key,
            tempoBpm = 104,
            timeSigNumerator = 4,
            timeSigDenominator = 4,
            keyFifths = -3,
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(51, 0.5), ScoreNote(54, 0.5), ScoreNote(56, 1.0), ScoreNote(57, 0.5),
                    ScoreNote(58, 1.5), ScoreNote(56, 1.0), ScoreNote(54, 1.0), ScoreNote(51, 2.0),
                    ScoreNote(58, 0.5), ScoreNote(61, 0.5), ScoreNote(63, 1.0), ScoreNote(61, 0.5),
                    ScoreNote(58, 1.5), ScoreNote(56, 1.0), ScoreNote(58, 1.0), ScoreNote(63, 2.0)
                )
            )
        ),
        DesktopScore(
            id = "fanfarria_trompeta",
            title = "Fanfarria en Sib",
            composer = "Estudio de Metales",
            instrumentKey = InstrumentSpec.TRUMPET_BB.key,
            tempoBpm = 116,
            timeSigNumerator = 4,
            timeSigDenominator = 4,
            keyFifths = -2,
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(58, 1.0), ScoreNote(62, 0.5), ScoreNote(65, 0.5), ScoreNote(70, 1.5),
                    ScoreNote(69, 0.5), ScoreNote(67, 1.0), ScoreNote(65, 1.0), ScoreNote(62, 2.0),
                    ScoreNote(63, 1.0), ScoreNote(65, 1.0), ScoreNote(67, 1.0), ScoreNote(69, 1.0),
                    ScoreNote(70, 3.0), ScoreNote(0, 1.0)
                )
            )
        ),
        DesktopScore(
            id = "coral_trombon",
            title = "Coral en Fa Mayor",
            composer = "Estudio de Afinación",
            instrumentKey = InstrumentSpec.TROMBONE_TENOR.key,
            tempoBpm = 76,
            timeSigNumerator = 4,
            timeSigDenominator = 4,
            keyFifths = -1,
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(53, 2.0), ScoreNote(57, 2.0), ScoreNote(60, 2.0), ScoreNote(58, 2.0),
                    ScoreNote(57, 2.0), ScoreNote(55, 1.0), ScoreNote(57, 1.0), ScoreNote(53, 4.0)
                )
            )
        )
    )
}
