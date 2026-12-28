# Work by others in Nikhil

Everything here is free to use. Thank you to the people who made it.

## Inside the app

| Part | What it does | Made by | Licence |
|---|---|---|---|
| `libs/arm64/libonnxruntime.so` (1.28.2, as packed in sherpa-onnx 2.0.4) | runs the small networks on the phone | [Microsoft](https://github.com/microsoft/onnxruntime) | [MIT](MIT-onnxruntime.txt) |
| `libs/jna.jar`, `libs/arm64/libjnidispatch.so` (5.18.1) | lets Java call it | [JNA](https://github.com/java-native-access/jna) | [Apache 2.0](Apache-2.0.txt), chosen from two |
| `libs/vosk.jar`, `libs/arm64/libvosk.so`, `model/vosk-model-small-en-in-0.4` | a first look at the words while asleep | [Alpha Cephei](https://alphacephei.com/vosk/) | [Apache 2.0](Apache-2.0.txt) |
| `model/ear/voice.onnx` (Silero voice detection 4) | hears whether somebody talks | [Silero](https://github.com/snakers4/silero-vad) | [MIT](MIT-silero-vad.txt) |
| `model/ear/name.onnx` (the encoder of sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20) | hears the name | [k2-fsa](https://github.com/k2-fsa/sherpa-onnx) | [Apache 2.0](Apache-2.0.txt) |
| `model/ear/who.onnx` (CAM++, made smaller for the phone) | knows your voice | [3D-Speaker](https://github.com/modelscope/3D-Speaker) | [Apache 2.0](Apache-2.0.txt) |
| `src/…/Words.java` (how 2,400 everyday English words sound; made with `android/test/words.py` from the pronunciation list `en.phone` of the same k2-fsa model) | understands English written in Telugu, Kannada or Hindi letters | [k2-fsa](https://github.com/k2-fsa/sherpa-onnx) | [Apache 2.0](Apache-2.0.txt) |
| `res/drawable/i_*.xml` (Material icons) | the icons | [Google](https://github.com/google/material-design-icons) | [Apache 2.0](Apache-2.0.txt) |

`model/ear/look.bin` was made for Nikhil, only from computer voices.

## Asked over the internet, without a key

| Service | For |
|---|---|
| [Open-Meteo](https://open-meteo.com/) | weather and places (CC BY 4.0, free for personal use) |
| [Wikipedia](https://www.wikipedia.org/) | facts (CC BY-SA 4.0) |
| [Frankfurter](https://frankfurter.dev/) | money rates of central banks |
| [Free Dictionary](https://dictionaryapi.dev/) | meanings of English words (from Wiktionary) |
| Google News, Oneindia, Cricinfo | headlines and scores, read from their public feeds |
