# mukuil-voice-recognition-app

Android 標準 `SpeechRecognizer` を使った日本語音声認識 MVP アプリです。  
「録音開始」「停止」「キャンセル」、状態表示、partial/final 表示、最終結果履歴(最新5件)、エラー表示を実装しています。

## 必要ツール

- Android Studio (Koala 以降推奨)
- Android SDK Platform 34 / Build-Tools 34.0.0
- JDK 17 以上
- `adb` が使えること (実機またはエミュレータ)

## セットアップ

1. プロジェクトを Android Studio で開く
   - `/Users/futoshi/mukuil/mukuil-voice-recognition-app`
2. `local.properties` の `sdk.dir` を必要に応じて更新する
3. Gradle Sync を実行する

## ビルド手順

```bash
cd /Users/futoshi/mukuil/mukuil-voice-recognition-app
./gradlew assembleDebug
```

## インストール手順

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 起動手順

```bash
adb shell am start -n com.mukuil.voicerecognition/.MainActivity
```

## 動作確認手順

1. アプリ起動後に「録音開始」をタップ
2. マイク権限ダイアログが出たら許可
3. 日本語で発話
4. partial 欄に途中結果、final 欄に最終結果が表示されることを確認
5. 「停止」で認識を止められることを確認
6. エラー発生時にアプリが落ちず、エラーメッセージが表示されることを確認

## 既知の制約

- `SpeechRecognizer` 実装は端末内の認識サービス依存です
- 多くの端末でネットワーク経由の認識が使われるため、`INTERNET` 権限を付与しています
- 完全オフライン保証は今回の MVP 範囲外です
- 音声認識の品質は端末・OS・Google 音声サービス状態に依存します

## 将来の拡張ポイント

- `SpeechRecognizerEngine` インターフェースを差し替えることで認識エンジンを変更可能
- `SherpaOnnxSpeechRecognizerEngine` クラスを実装し、`MainViewModel` で利用エンジンを切り替えるだけで導入可能
- 完全オフライン化は次の流れで対応可能
  1. sherpa-onnx モデル配置管理 (assets / dynamic download)
  2. sherpa 用 engine 実装 (start/stop/cancel/release)
  3. `SpeechRecognitionController` と `MainViewModel` はそのまま流用
