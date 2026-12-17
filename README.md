# Zupf & Weg

Eine native Android-App zum Aufräumen der eigenen Fotos durch Wischen: Ein Foto
liegt in der Mitte, nach links wischen löscht (vorgemerkt), nach rechts wischen
behält. Das Besondere ist das Material: Das Foto ist eine lebendige, elastische
Gummihaut in einem echten 3D-Raum — jede Bewegung entsteht aus Physik, kein
abgespieltes Video.

Die App ist ein privates Geschenk und steht unter einer **nicht-kommerziellen
Lizenz** (siehe unten). Sie sammelt nichts, funkt nichts nach draußen und hat
bewusst keine Internet-Berechtigung.

## Projektstatus

Dieses Repository wird in nachvollziehbaren, geprüften Schritten aufgebaut.

| Schritt | Inhalt | Stand |
|---|---|---|
| 1 | Umgebung geprüft, Architektur-Entscheidungen, Projekt-Gerüst | abgeschlossen, Build verifiziert |
| 2 | Spielbarer Gummi-Foto-Prototyp (Löschen / Behalten / Zurückfedern) | als Nächstes |
| 3 | Vollausbau (Menü, echte Fotos, Papierkorb, Rückgängig, Übersicht) | offen |
| 4 | Prüfer-Runden, Härtung | offen |
| 5 | Signierte APK + Anleitung + Abschlussbericht | offen |

Der aktuelle Stand baut erfolgreich zu einer installierbaren APK
(`com.f3datasolutions.zupfundweg`, minSdk 30 / Android 11, targetSdk 34).

## Grundprinzipien

- **Sicherheit der Fotos vor jedem Effekt.** Wischen merkt nur vor. Endgültig
  gelöscht wird erst nach einer Übersicht, und zwar über
  `MediaStore.createTrashRequest` — die Fotos landen im System-Papierkorb, nie in
  direkter Löschung.
- **Rückgängig ohne Grenze**, bis tatsächlich aufgeräumt wurde. Der Verlauf wird
  nach jedem Schritt gespeichert und übersteht das Schließen der App.
- **Keine Daten nach außen.** Kein Konto, keine Werbung, kein Tracking, keine
  Internet-Berechtigung.
- **Nie abstürzen, nie Daten verlieren.** Fehlende Rechte, beschädigte Fotos,
  abgebrochene Löschvorgänge werden ruhig behandelt.

## Technik

| Bereich | Wahl | Begründung (Kurzfassung) |
|---|---|---|
| Sprache / Muster | Kotlin, MVVM | Android-Standard, testbare Trennung von Logik und Oberfläche |
| Oberfläche | Jetpack Compose | moderne, deklarative UI |
| Foto-Material | OpenGL ES 3.0 + GLSL-Shader | läuft auf allen Zielgeräten ab Android 11 (AGSL erst ab Android 13) |
| Physik | Weichkörper-Simulation (XPBD) in Kotlin, fester Zeitschritt | stabil auch bei sehr schnellem Wischen, kein NDK nötig |
| Daten | Room-Datenbank | geordneter Undo-Verlauf + Speicherstand |
| Löschen | MediaStore `createTrashRequest` | sicherer System-Papierkorb |

## Projektstruktur

```
app/src/main/kotlin/com/f3datasolutions/zupfundweg/
  modelle/     Datenklassen (Foto, Entscheidung, Verlauf, Qualitaetsstufe)
  dienste/     FotoQuelle (MediaStore), PapierkorbDienst, SpeicherDienst (Room),
               ProtokollDienst, VibrationsDienst
  viewmodels/  WischViewModel, MenueViewModel, UebersichtViewModel
  ansichten/   Startbild, Menue, Uebersicht, Diagnose, RueckgaengigKnopf
  grafik/      GefuehlsWerte (alle Tuning-Zahlen), FotoGlFlaeche, FotoRenderer,
               GitterGeometrie, WeichkoerperSim, KlebefadenSim, shader/
```

Alle Werte für Gefühl und Timing liegen gesammelt in `grafik/GefuehlsWerte.kt`.

## Bauen

Voraussetzungen: JDK 17, Android SDK (API 34, Build-Tools 34).

```bash
# Debug-APK (unsigniert, zum Entwickeln)
./gradlew assembleDebug

# Release-APK (signiert — nur wenn keystore.properties lokal vorliegt, siehe unten)
./gradlew assembleRelease
```

### Signierung

Der Signaturschlüssel und seine Passwörter liegen **ausschließlich lokal** und
sind per `.gitignore` vom Repository ausgeschlossen. Für einen signierten
Release-Build wird eine `keystore.properties` im Projektwurzelverzeichnis
erwartet:

```
storeFile=/sicherer/pfad/zupfundweg.jks
storePassword=...
keyAlias=zupfundweg
keyPassword=...
```

Ohne diese Datei baut das Projekt trotzdem (dann unsigniert).

## Lizenz

**PolyForm Noncommercial License 1.0.0** — siehe [LICENSE.md](LICENSE.md).

Kurz gesagt: Jede nicht-kommerzielle Nutzung (privat, Studium, Hobby, gemeinnützig,
Lehre, Forschung) ist erlaubt. **Jede kommerzielle Nutzung ist untersagt.**
