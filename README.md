# Arrow Puzzle 3D

Open the Arrow Puzzle 3D folder in Android Studio with JDK 17, Android SDK 34 and Build Tools 34.0.0. Sync Gradle and run the app on Android 6 or later. The first build needs internet access to fetch Gradle and the Android plugin.

For a debug build run `./gradlew assembleDebug` or `gradlew.bat assembleDebug` on Windows. Output is in app/build/outputs/apk/debug.

## Play

Tap any part of a route whose head has a clear line to the edge of its flat surface. The route's own tail does not block it. Red means another route is in the way. Drag to rotate, pinch to zoom and press Center to reset the view. Hint isolates a playable surface and highlights a valid route. Drag to leave hint view. Clear all sides to unlock the next level. Progress is saved locally.

## Design and testing

Board.java generates 2,000 deterministic boards from 10 repeating silhouettes. Grid density grows in steps. The order in which the generator places arrows is also a solution. Main.java implements orthographic rendering, touch interaction, themes and animation.

Run the pure Java check in the project root with a JDK installed.

```
mkdir checks
javac -d checks app/src/main/java/com/paddy/arrow3d/Board.java Check.java
java -cp checks com.paddy.arrow3d.Check
```

Expected result is 170830 moves OK. The check covers grid occupancy and one legal solve sequence per level. Device rendering and frame rates require separate testing.
