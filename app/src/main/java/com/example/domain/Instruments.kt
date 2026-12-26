package com.example.domain

enum class InstrumentFamily(val labelEs: String) {
    BRASS("Metales"),
    WOODWIND("Maderas / Saxos"),
    CONCERT("Concierto")
}

enum class ScoreClef(val labelEs: String, val xmlSign: String, val xmlLine: Int) {
    TREBLE("Clave de Sol", "G", 2),
    BASS("Clave de Fa", "F", 4)
}

enum class SynthTimbre {
    TRUMPET,
    TROMBONE,
    SAX_ALTO,
    SAX_TENOR,
    HORN,
    CLARINET,
    FLUTE,
    TUBA,
    PIANO
}

enum class InstrumentSpec(
    val key: String,
    val displayName: String,
    val shortName: String,
    val tuningLabel: String,
    val family: InstrumentFamily,
    val defaultClef: ScoreClef,
    /** Semitones to ADD to concert MIDI pitch to get written MIDI pitch. */
    val writtenSemitonesFromConcert: Int,
    /** Shift in circle-of-fifths key signature from concert to written. */
    val fifthsShift: Int,
    /** MusicXML <transpose><diatonic> (sounding - written). */
    val musicXmlDiatonic: Int,
    /** MusicXML <transpose><chromatic> (sounding - written). */
    val musicXmlChromatic: Int,
    /** Reference tuning notes in CONCERT MIDI pitches. */
    val tuningConcertMidis: List<Int>,
    /** Comfortable sounding concert range (minMidi..maxMidi). */
    val minConcertMidi: Int,
    val maxConcertMidi: Int,
    val timbre: SynthTimbre,
    val tipEs: String
) {
    TRUMPET_BB(
        key = "TRUMPET_BB",
        displayName = "Trompeta en Sib",
        shortName = "Trompeta Sib",
        tuningLabel = "Sib (Bb)",
        family = InstrumentFamily.BRASS,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 2,
        fifthsShift = 2,
        musicXmlDiatonic = -1,
        musicXmlChromatic = -2,
        tuningConcertMidis = listOf(58, 65, 70), // Concert Bb3, F4, Bb4 -> Written C4, G4, C5
        minConcertMidi = 52,
        maxConcertMidi = 82,
        timbre = SynthTimbre.TRUMPET,
        tipEs = "Afinar sobre Do4 o Sol4 escritos (Sib3 / Fa4 de concierto) con la bomba general."
    ),
    TRUMPET_C(
        key = "TRUMPET_C",
        displayName = "Trompeta en Do",
        shortName = "Trompeta Do",
        tuningLabel = "Do (C)",
        family = InstrumentFamily.BRASS,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 0,
        fifthsShift = 0,
        musicXmlDiatonic = 0,
        musicXmlChromatic = 0,
        tuningConcertMidis = listOf(60, 67, 72),
        minConcertMidi = 54,
        maxConcertMidi = 84,
        timbre = SynthTimbre.TRUMPET,
        tipEs = "Instrumento no transpositor: lee directamente en tono de concierto."
    ),
    TROMBONE_TENOR(
        key = "TROMBONE_TENOR",
        displayName = "Trombón Tenor",
        shortName = "Trombón Tenor",
        tuningLabel = "Do (C) · Fa",
        family = InstrumentFamily.BRASS,
        defaultClef = ScoreClef.BASS,
        writtenSemitonesFromConcert = 0,
        fifthsShift = 0,
        musicXmlDiatonic = 0,
        musicXmlChromatic = 0,
        tuningConcertMidis = listOf(46, 53, 58), // Bb2, F3, Bb3
        minConcertMidi = 40,
        maxConcertMidi = 72,
        timbre = SynthTimbre.TROMBONE,
        tipEs = "Usa la 1.ª posición en Sib2 y Fa3 para calibrar la bomba de afinación principal."
    ),
    TROMBONE_BASS(
        key = "TROMBONE_BASS",
        displayName = "Trombón Bajo",
        shortName = "Trombón Bajo",
        tuningLabel = "Do (C) · Grave",
        family = InstrumentFamily.BRASS,
        defaultClef = ScoreClef.BASS,
        writtenSemitonesFromConcert = 0,
        fifthsShift = 0,
        musicXmlDiatonic = 0,
        musicXmlChromatic = 0,
        tuningConcertMidis = listOf(34, 41, 46), // Bb1, F2, Bb2
        minConcertMidi = 34,
        maxConcertMidi = 64,
        timbre = SynthTimbre.TROMBONE,
        tipEs = "Verifica la afinación primero sin válvula (Sib1 / Fa2) y luego con rotor en Fa."
    ),
    SAX_ALTO_EB(
        key = "SAX_ALTO_EB",
        displayName = "Saxofón Alto en Mib",
        shortName = "Saxo Alto Mib",
        tuningLabel = "Mib (Eb)",
        family = InstrumentFamily.WOODWIND,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 9,
        fifthsShift = 3,
        musicXmlDiatonic = -5,
        musicXmlChromatic = -9,
        tuningConcertMidis = listOf(57, 62, 65), // Concert A3, D4, F4 -> Written F#4, B4, D5
        minConcertMidi = 49,
        maxConcertMidi = 81,
        timbre = SynthTimbre.SAX_ALTO,
        tipEs = "La nota escrita Fa#4 (La3 concierto) y Si4 son ideales para ajustar la boquilla."
    ),
    SAX_TENOR_BB(
        key = "SAX_TENOR_BB",
        displayName = "Saxofón Tenor en Sib",
        shortName = "Saxo Tenor Sib",
        tuningLabel = "Sib (Bb)",
        family = InstrumentFamily.WOODWIND,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 14,
        fifthsShift = 2,
        musicXmlDiatonic = -8,
        musicXmlChromatic = -14,
        tuningConcertMidis = listOf(58, 60, 65), // Concert Bb3, C4, F4 -> Written C5, D5, G5
        minConcertMidi = 44,
        maxConcertMidi = 76,
        timbre = SynthTimbre.SAX_TENOR,
        tipEs = "Afina con Sol4/Sol5 o Si4 escritos manteniendo la embocadura relajada."
    ),
    SAX_SOPRANO_BB(
        key = "SAX_SOPRANO_BB",
        displayName = "Saxofón Soprano en Sib",
        shortName = "Saxo Soprano",
        tuningLabel = "Sib (Bb)",
        family = InstrumentFamily.WOODWIND,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 2,
        fifthsShift = 2,
        musicXmlDiatonic = -1,
        musicXmlChromatic = -2,
        tuningConcertMidis = listOf(58, 65, 70),
        minConcertMidi = 56,
        maxConcertMidi = 88,
        timbre = SynthTimbre.SAX_ALTO,
        tipEs = "Cuidado con la presión de labio en el registro agudo; compara octavas con pedal."
    ),
    SAX_BARITONE_EB(
        key = "SAX_BARITONE_EB",
        displayName = "Saxofón Barítono en Mib",
        shortName = "Saxo Barítono",
        tuningLabel = "Mib (Eb)",
        family = InstrumentFamily.WOODWIND,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 21,
        fifthsShift = 3,
        musicXmlDiatonic = -12,
        musicXmlChromatic = -21,
        tuningConcertMidis = listOf(45, 51, 58), // A2, Eb3, Bb3
        minConcertMidi = 36,
        maxConcertMidi = 69,
        timbre = SynthTimbre.SAX_TENOR,
        tipEs = "Usa columna de aire constante al afinar el registro grave (Do y Fa escritos)."
    ),
    HORN_F(
        key = "HORN_F",
        displayName = "Corno Francés en Fa",
        shortName = "Corno Fa",
        tuningLabel = "Fa (F)",
        family = InstrumentFamily.BRASS,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 7,
        fifthsShift = 1,
        musicXmlDiatonic = -4,
        musicXmlChromatic = -7,
        tuningConcertMidis = listOf(53, 60, 65),
        minConcertMidi = 41,
        maxConcertMidi = 77,
        timbre = SynthTimbre.HORN,
        tipEs = "El Do5 escrito equivale a Fa4 de concierto. Mantén posición estable de la mano."
    ),
    CLARINET_BB(
        key = "CLARINET_BB",
        displayName = "Clarinete en Sib",
        shortName = "Clarinete Sib",
        tuningLabel = "Sib (Bb)",
        family = InstrumentFamily.WOODWIND,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 2,
        fifthsShift = 2,
        musicXmlDiatonic = -1,
        musicXmlChromatic = -2,
        tuningConcertMidis = listOf(58, 65, 69),
        minConcertMidi = 50,
        maxConcertMidi = 91,
        timbre = SynthTimbre.CLARINET,
        tipEs = "Afina en Sol4 abierto y luego verifica el registro clarín con el barrilete."
    ),
    FLUTE_C(
        key = "FLUTE_C",
        displayName = "Flauta Transversa",
        shortName = "Flauta Do",
        tuningLabel = "Do (C)",
        family = InstrumentFamily.WOODWIND,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 0,
        fifthsShift = 0,
        musicXmlDiatonic = 0,
        musicXmlChromatic = 0,
        tuningConcertMidis = listOf(69, 72, 79),
        minConcertMidi = 60,
        maxConcertMidi = 96,
        timbre = SynthTimbre.FLUTE,
        tipEs = "Ajusta la embocadura unos milímetros y comprueba La4 y La5."
    ),
    TUBA_C(
        key = "TUBA_C",
        displayName = "Tuba en Do",
        shortName = "Tuba Do",
        tuningLabel = "Do (C)",
        family = InstrumentFamily.BRASS,
        defaultClef = ScoreClef.BASS,
        writtenSemitonesFromConcert = 0,
        fifthsShift = 0,
        musicXmlDiatonic = 0,
        musicXmlChromatic = 0,
        tuningConcertMidis = listOf(34, 41, 46),
        minConcertMidi = 28,
        maxConcertMidi = 58,
        timbre = SynthTimbre.TUBA,
        tipEs = "Mantén el micrófono ligeramente alejado de la campana para evitar saturación."
    ),
    PIANO_C(
        key = "PIANO_C",
        displayName = "Piano / Concierto",
        shortName = "Piano Do",
        tuningLabel = "Do (C)",
        family = InstrumentFamily.CONCERT,
        defaultClef = ScoreClef.TREBLE,
        writtenSemitonesFromConcert = 0,
        fifthsShift = 0,
        musicXmlDiatonic = 0,
        musicXmlChromatic = 0,
        tuningConcertMidis = listOf(60, 64, 69),
        minConcertMidi = 21,
        maxConcertMidi = 108,
        timbre = SynthTimbre.PIANO,
        tipEs = "Referencia universal en tono de concierto (La4 = 440 Hz)."
    );

    fun concertToWrittenMidi(concertMidi: Int): Int =
        if (concertMidi <= 0) 0 else concertMidi + writtenSemitonesFromConcert

    fun writtenToConcertMidi(writtenMidi: Int): Int =
        if (writtenMidi <= 0) 0 else writtenMidi - writtenSemitonesFromConcert

    fun transposedKeyFifths(concertFifths: Int): Int {
        var result = concertFifths + fifthsShift
        while (result > 6) result -= 12
        while (result < -6) result += 12
        return result
    }

    companion object {
        fun fromKey(raw: String?): InstrumentSpec =
            entries.firstOrNull { it.key == raw } ?: SAX_ALTO_EB

        val featuredWinds: List<InstrumentSpec> = listOf(
            SAX_ALTO_EB,
            SAX_TENOR_BB,
            SAX_SOPRANO_BB,
            SAX_BARITONE_EB,
            TRUMPET_BB,
            TROMBONE_TENOR,
            TRUMPET_C,
            TROMBONE_BASS
        )
    }
}
