# RememBro

Open in Android Studio de map `RememBro` met daarin `settings.gradle`. Laat Gradle synchroniseren en installeer Android SDK Platform 35 als Studio daarom vraagt. Selecteer een emulator of aangesloten Android-toestel en klik op **Run**.

De testversie heet **RememBro Debug** en heeft een eigen app-ID. Je kunt deze naast de eerder geïnstalleerde RememBro gebruiken. Beide versies bewaren hun eigen herinneringen.

De broncode staat in `app/src/main/java`. De interface- en meldingsteksten staan in `app/src/main/res/values/strings.xml`.

## Bouwen via de terminal

Gebruik een JDK vanaf versie 17 en Android SDK Platform 35. Voer op Windows `.\gradlew.bat assembleDebug` uit. Gebruik op macOS of Linux `./gradlew assembleDebug`. De debug-APK verschijnt in `app/build/outputs/apk/debug`.
