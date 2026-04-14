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

## エラーログ取得手順

音声認識の詳細ログはアプリ内ファイルに保存されます。

- ログファイル: `/data/user/0/com.mukuil.voicerecognition/files/logs/speech_recognition.log`
- UI 上の「エラーログファイル」欄にも保存先と取得コマンドを表示

PC へ取り出すコマンド:

```bash
adb shell run-as com.mukuil.voicerecognition cat files/logs/speech_recognition.log > speech_recognition.log
```

ローテーションされた前回ログ(存在する場合):

```bash
adb shell run-as com.mukuil.voicerecognition cat files/logs/speech_recognition.previous.log > speech_recognition.previous.log
```

## エラーコード分析の目安

- `code=1` (`ERROR_NETWORK_TIMEOUT`): ネットワーク遅延
- `code=2` (`ERROR_NETWORK`): ネットワークエラー
- `code=3` (`ERROR_AUDIO`): マイク入力系エラー
- `code=5` (`ERROR_CLIENT`): クライアント側処理エラー
- `code=6` (`ERROR_SPEECH_TIMEOUT`): 発話開始できずタイムアウト
- `code=7` (`ERROR_NO_MATCH`): 認識候補なし
- `code=8` (`ERROR_RECOGNIZER_BUSY`): 認識エンジン使用中
- `code=9` (`ERROR_INSUFFICIENT_PERMISSIONS`): マイク権限不足
- `code=10` 以降: 端末実装依存の拡張エラー

アプリ独自コード:

- `code=-2`: マイク権限なし
- `code=-3`: startListening 失敗
- `code=-4`: 認識エンジン初期化失敗
- `code=-5`: stopListening 失敗
- `code=-6`: cancel 失敗
- `code=-7`: recognizer destroy 失敗
- `code=-8`: start 後にコールバックが返らず watchdog タイムアウト
- `code=-9`: 端末に Android 標準 RecognitionService が見つからない
- `code=-10`: Vuzix SDK の起動呼び出しに失敗
- `code=-11`: Vuzix SDK は起動したが認識結果文字列が返らなかった
- `code=-12`: Vuzix SDK が一定時間内に結果を返さなかった

## 既知の制約

- `SpeechRecognizer` 実装は端末内の認識サービス依存です
- Vuzix M400 のように Android 標準 `RecognitionService` が無い端末では、`VuzixSpeechClient` を反射で呼ぶフォールバック経路を使用します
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
