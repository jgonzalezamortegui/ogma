# Ogma

Ogma is a free, open source Android app for catching ideas by voice. Tap the orb, speak, and your words are written down on the phone itself, in English or Spanish.

It is named after the Irish god credited with inventing Ogham, the old alphabet of strokes along a line. Each note's voice line spells its words in Ogham, on a page inspired by medieval Irish manuscripts.

## What it does

- **Records at once** from the orb, a home screen widget, a Quick Settings tile or an app shortcut, and keeps recording in the background.
- **Writes down what you say** in the language you spoke, using [Whisper](https://github.com/ggml-org/whisper.cpp) on the phone.
- **Turns what you sing into a melody.** It finds the notes and how long you held them, plays them on a harp with a bowed string, and shares them as MIDI. All of it is worked out on the phone.
- **Saves first, sorts later.** New recordings go to an Inbox, and you move them into ideas when you like.
- **Keeps ideas in order** with typed notes, search, colors and pins.
- **Lets you take your notes with you** by sharing them as text or saving everything to a backup file.

## Privacy

There are no accounts, ads or tracking. Recordings and notes stay on the phone unless you share them or save a backup elsewhere. The app uses the internet only to download the speech model, and only when it was built without it.

## Requirements

Android 13 or newer, on a reasonably recent phone.

## Build it

You need the Android SDK (API 37), NDK 28.2.13676358 and CMake 3.31.6. Android Studio's SDK Manager installs all three.

```
git clone https://github.com/jgonzalezamortegui/ogma.git
cd ogma
./gradlew :app:installDebug
```

The speech model (190 MB) is not in the repository, so the app offers to download it. To build it into the app instead, put [ggml-small-q5_1.bin](https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-small-q5_1.bin) in a folder named `speech-model` at the root of the project.

Run the unit tests with:

```
./gradlew testDebugUnitTest :core:model:test
```

## How the code is organized

| Folder | Contents |
| --- | --- |
| `app` | Entry point, navigation, widget, tile and shortcuts |
| `feature/record` | The orb and the recording screen |
| `feature/ideas` | The list of ideas and the page of each one |
| `core/audio` | Recording, playback and melodies |
| `core/transcription` | Whisper and the queue of recordings to write down |
| `core/database`, `core/data` | Storage and backup |
| `core/designsystem` | Theme, shaders, Ogham and the manuscript page |
| `core/model` | Shared types and search |

It is written in Kotlin with Jetpack Compose.

## License

Ogma is open source under the [MIT License](LICENSE): anyone may use, change and share it, also commercially, as long as the license notice is kept.

It includes work by others under their own licenses:

- [whisper.cpp](third_party/whisper.cpp/LICENSE), MIT License
- The Alegreya, Alegreya Sans and Uncial Antiqua fonts, [SIL Open Font License 1.1](core/designsystem/src/main/assets/licenses)
