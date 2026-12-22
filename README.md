# johnkenedy.dev — the Compose side

The interactive parts of [johnkenedy.dev](https://johnkenedy.dev): the phones on the page and the owl that walks around it. They are real Jetpack Compose code (Compose Multiplatform), compiled to WebAssembly and dropped into a plain HTML page.

## What's in here

| File | What it is |
|---|---|
| `Main.kt` | Finds the phone slots on the page and mounts a Compose viewport in each |
| `demos/LikeDemo.kt` | The heart: spring squash on tap, eyes that follow the cursor, moods that change its colour |
| `demos/BuildAlong.kt` | The course's build-along: a few new lines per step, running live in the phone |
| `demos/SpringLab.kt`, `demos/WeekOne.kt` | Showroom phones for upcoming videos |
| `Buddy.kt` | The owl that walks the page, perches on things, talks and flaps while it moves or you scroll |
| `OwlArt.kt`, `HeartArt.kt` | The hand-drawn owl and heart, drawn on a Canvas with a "boiling" line |
| `PhoneScreen.kt`, `Components.kt`, `Theme.kt` | Phone frame, shared pieces and the paper-and-amber palette |

The HTML pages, styles and the published build live in [johnkenedy/johnkenedy.dev](https://github.com/johnkenedy/johnkenedy.dev).

## Build

Gradle 8.14, Kotlin 2.4, Compose Multiplatform 1.13.

```
gradle wasmJsBrowserDistribution
```

The output lands in `composeApp/build/dist/wasmJs/productionExecutable/` (`composeApp.js` plus two `.wasm` files). Copy those next to the site's HTML to publish.

## License

The code is under the [MIT License](LICENSE). Not covered by it: the photo in `resources/img/` and the owl and heart characters, which stay mine (all rights reserved), and the fonts, which keep their own licences (Inter, JetBrains Mono and Mrs Saint Delafield are under the SIL Open Font License).
