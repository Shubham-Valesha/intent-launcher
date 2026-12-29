# Device verification · 3.3 preview

Tested on a Nothing Phone (2) with Android 16. The debug build was installed as an update. The release build is unsigned. This is an engineering preview. Keep wake listening disabled if accidental activation would be a problem.

## Results and limits

| Check | Evidence |
| --- | --- |
| Final JVM suite | 256 passed. Includes arbitrary aliases, distinct numbers, longest-name selection, casing and compound-command rejection. |
| Build | Debug, test and release APKs assembled. Lint reported 0 errors and 38 warnings. R8 warned about Kotlin metadata. Release runtime has not been tested. |
| Device suite before the final wake and command guards | Runner reported OK for 54 entries. Five opt-in fixtures skipped their bodies. The remaining 49 tests included three intercepted call tests and three message review tests. |
| Call routing | In an isolated store, selecting the second of two fictional numbers saved the requested alias. Reopening it produced a second ACTION_CALL for that exact number. Cancellation produced no intent. No real call was attempted. |
| Five synthetic US and British English voices | 17/50 positive phrases produced the exact expected contact alias. No dial target on 40/40 negative controls. “Call Mom” matched 3/5. An incorrect transcription can still select a different shortcut. |
| Earlier parser and speech baseline | 218/265 typed checks and 585/1,064 digital replay checks passed. The latter spans a resumed run and is not a final-build score. The calculator category scored 0/80 by voice. “Surat” was frequently misheard. |
| Qwen3 before the compound-command guard | 96/120 matched after model validation and 97/120 after fallback. Nine of 40 negative cases proposed an action. A new unit test rejects all nine source phrases. The 120-prompt benchmark has not been repeated after the guard. |
| Startup | 5 cold launches averaged 783 ms. 10 warm launches averaged 111 ms. The device was charging, so this is not a battery-life test. |

## Focused retests

[24 focused phrases](voice-fixtures.csv) were each synthesized with five Piper voices, noise scales zero and length scale 1.1. Wake inputs use the wake grammar. Other phrases use the command decoder and exact alias comparison.

- On the installed build, eight contact, messaging and voice tests passed. All 16 UI checks and 20 isolated percentage-screen repetitions passed during this campaign.
- With the earlier grammar, 14 of 25 similar phrases triggered wake detection. With the revised grammar and complete phrase boundary, all five true wake samples activated and none of the same 25 controls did. This is a small targeted regression set, not an hourly false-activation estimate.
- The physical phone microphone detected the wake phrase in four attempts. The first three returned an empty command. Normalizing the synthetic speaker playback to −20 LUFS with 450 ms of leading silence and one second of trailing silence produced one exact “Open Bluetooth settings” match. The harness intercepts the result. Human voice and real carrier delivery remain unverified.
- The original fixed 12-sample replay remained 11/12 on the final build. “Surat” was transcribed as “Seurat”.

## Reproduce

Install both debug APKs with the same signing identity. Use a dedicated test device for the full suite because calculator tests exercise the clipboard. The following subset uses synthetic contacts and a recording callback.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
adb -s SERIAL install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w -e class com.intentlauncher.app.ui.ContactCallTest,com.intentlauncher.app.ui.MessageReviewTest com.intentlauncher.app.test/androidx.test.runner.AndroidJUnitRunner
```

For full device testing, install both local models first. The replay script uses Python, Piper and FFmpeg. Use the Lessac medium ONNX voice and its companion configuration. The larger dataset additionally requires NumPy and the five voice files listed in the generator.

```sh
python scripts/replay-offline-speech.py SERIAL /path/to/en_US-lessac-medium.onnx --full
python scripts/generate-speech-dataset.py --dataset-dir run/dataset --audio-dir run/audio --voice-dir /path/to/voices
python scripts/run-voice-benchmark.py --device SERIAL --run-dir run --dataset-dir run/dataset --audio-dir run/audio
python scripts/generate-agent-prompts.py --out-dir run/dataset
python scripts/run-agent-benchmark.py --device SERIAL --run-dir run --dataset-dir run/dataset
```

Keep run directories private. A passing runner confirms the harness completed. Check individual samples and count missing data separately. Digital replay bypasses the microphone. A microphone test uses actual speakers and the phone recorder. Neither establishes accuracy for a human speaker.
