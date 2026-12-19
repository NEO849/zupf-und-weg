# Abschlussbericht — „Zupf & Weg"

Stand: 2026-12-19 · Version 1.0 (signiert)

## Was es ist
Native Android-App zum Aufräumen der Foto-Galerie: ein Foto in der Mitte, als physikbasierte
„Gummihaut" (OpenGL ES 3.0 + XPBD-Softbody). Links wischen = zum Löschen vormerken, rechts = behalten.
Löschen läuft ausschließlich über den **System-Papierkorb** (widerrufbar). Geschenk, nicht-kommerziell.

## Technischer Rahmen
- Kotlin + Jetpack Compose, `AndroidView` → `GLSurfaceView` für die OpenGL-Membran.
- minSdk 30 / targetSdk 34, Gradle 8.4 + AGP 8.1.2 + Kotlin 1.9.0, **JDK 17**.
- Zielgerät: Samsung Galaxy A51 (Android 13 / One UI 5.1, Mali-G72, 60 Hz).
- **Keine Internet-Berechtigung.** Nur Foto-Lesezugriff (`READ_MEDIA_IMAGES`).
- Lizenz: PolyForm Noncommercial 1.0.0.

## Umgesetzte Schritte
1. Umgebung, Entscheidungen, Projektgerüst.
2. Spielbarer Gummi-Prototyp (Feel-Feedback-Schleife).
3. Vollausbau: echte Galerie (MediaStore + sparsames Dekodieren + Vorlade-Cache),
   Wow-Menü (Aurora-Hintergrund, lebende Glaskarten, Neige-Parallaxe), Effekte-Bildschirm
   (Live-Vorschau + 3 Regler), sicheres Löschen über System-Papierkorb.
4. **Prüfer-Runde (Härtung):** 3 parallele Lese-Prüfer + 1 adversarialer Diff-Review.
   8 Härtungen umgesetzt und gegengeprüft:
   - Datenrennen beim Löschen behoben (Buchführung synchronisiert).
   - Berechtigungs-Sackgasse behoben (Einstellungen-Ausweg + Neuprüfung bei Rückkehr).
   - Schwarze Membran nach App-Wechsel behoben (Textur-Neuladen bei GL-Kontextverlust).
   - Zustandsverlust bei Dark-Mode-/Schriftgrößen-Wechsel behoben (configChanges).
   - Doppeltipp-Schutz beim Löschen.
   - Menü-Flüssigkeit (Animationswerte in der Zeichen-/Layer-Phase statt bei jeder Neuzusammensetzung).
   - Galerie-Zählung vom UI-Thread auf den Hintergrund-Thread verlagert.
   - NaN-Härtung der Physik.
   Zwei gemeldete „Bugs" als Fehlalarm entlarvt (Vibration-API, Android-14-Teilzugriff — auf A13 inaktiv).
5. **Signierte Release-APK + diese Doku + Anleitung.** R8/Shrinker bewusst AUS, damit die
   signierte Version verhaltensgleich zur geprüften ist.

## Hier verifiziert (auf dem Build-Server)
- `assembleRelease` grün (JDK 17).
- Signatur gültig: APK Signature Scheme v2 = true (genügt ab Android 7).
- Rechte per `aapt2` geprüft: nur Foto-Lesezugriff, **kein Internet**.
- Code durch 3 Prüfer + adversarialen Review gehärtet.

## Nur auf dem echten Gerät beweisbar (kein GPU/Emulator auf dem Build-Server)
- Rendering der Gummihaut auf dem Mali-G72 (Shader werden erst vom Grafikchip übersetzt).
- Gefühl/Flüssigkeit der Animationen, fps.
- Berechtigungs- und Papierkorb-Dialog-Ablauf.

## Signaturschlüssel (wichtig)
Der Release-Schlüssel liegt unter `keystore/` + `keystore.properties` und ist per `.gitignore`
vom Git ausgeschlossen (kommt **nie** ins öffentliche Repo). Für künftige Updates mit derselben
Signatur muss dieser Schlüssel erhalten bleiben → sichern. Ohne ihn ließe sich die installierte
App nicht mehr „überschreibend" aktualisieren (nur neu installieren).
