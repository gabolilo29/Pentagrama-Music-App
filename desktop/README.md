# Penta Sax — App Nativa de Escritorio (Windows, macOS y Linux)

Este módulo independiente en `desktop/` contiene la versión **nativa de escritorio** de **Penta Sax**, construida con **Kotlin + Compose for Desktop**. No afecta la app Android de la raíz del proyecto.

## ¿Qué incluye?
- **Instrumento principal:** Saxofón Alto en Mib (`SAX_ALTO_EB`), manteniendo todos los demás instrumentos (saxofón tenor, soprano, barítono, trompetas en Sib/Do, trombones tenor/bajo, corno francés en Fa, clarinete en Sib, flauta, tuba y piano).
- **Afinador cromático en tiempo real (`javax.sound.sampled`):** usa el micrófono de tu PC/Mac con algoritmo YIN, indicador de aguja amortiguada, desviación en cents, calibración `La4` (415–466 Hz) y notas de referencia continuas (*drone*).
- **Reproductor y editor interactivo de partituras:** síntesis armónica para vientos, clic de metrónomo, transposición instantánea, cambio de tempo BPM y edición de notas.
- **Exportación PDF y MusicXML 4.0:** guarda archivos `.pdf` listos para impresión A4 y `.musicxml` compatibles con MuseScore, Finale, Sibelius y Dorico.
- **Importación MusicXML:** abre archivos `.musicxml` o `.xml` desde tu computadora para transponerlos al saxofón alto y escucharlos.
- **Persistencia local automática:** tus partituras se guardan en `~/.pentasax/scores/` en formato MusicXML estándar.

## Requisitos
- **JDK 17 o superior** instalado (por ejemplo [Eclipse Temurin 17](https://adoptium.net/)).
- **Gradle 8.x** instalado (o abrir la carpeta `desktop/` directamente en **IntelliJ IDEA**, que descarga Gradle automáticamente).

## Cómo ejecutarla en tu PC

1. Exporta el proyecto como **ZIP** (o clónalo desde **GitHub**) y entra en la carpeta `desktop/`.
2. Para ejecutarla inmediatamente:
   ```bash
   gradle run
   ```
3. Para generar el **instalador nativo** de tu sistema operativo:
   - **Windows (`.msi` / `.exe`):** *(requiere ejecutar en Windows; para `.msi`/`.exe` Compose instala WiX automáticamente si no está)*
     ```bash
     gradle packageMsi
     # o:
     gradle packageExe
     ```
   - **macOS (`.dmg`):** *(ejecutar en macOS)*
     ```bash
     gradle packageDmg
     ```
   - **Linux (`.deb`):** *(ejecutar en Linux)*
     ```bash
     gradle packageDeb
     ```

El instalador generado aparecerá en `desktop/build/compose/binaries/main/`.

## Notas sobre sincronización con la nube
Esta versión de escritorio funciona **100% offline** para afinación, edición, reproducción, importación y exportación PDF/MusicXML. Puedes intercambiar cualquier partitura con la versión Android mediante **MusicXML**; si más adelante deseas sincronización automática en la nube con Firebase, puedes conectar las credenciales REST de tu proyecto Firebase desde esta misma carpeta.
