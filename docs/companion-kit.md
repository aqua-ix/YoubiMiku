# CompanionKit の動作確認

Android SDK 36 と JDK 17 を使用します。

```sh
./gradlew :companion:memory:test :apps:showcase:assembleDebug
./gradlew :apps:showcase:installDebug
```

CompanionKit を開き、短い文章を送って「さっきの話」を押すと、直前の入力を引用します。
「リセット」で履歴と下書きを消去します。デモは端末内で定型応答を返し、履歴を永続化しません。

- core は発言と役割を定義します。
- memory は新しい順の履歴から件数と文字数の上限に収まる範囲を古い順で返します。
- chat はローカル応答用の同期処理です。ネットワーク通信には使用しません。
- app は既存のストリーミング経路を維持し、現在の発言の重複を除いた後に memory を利用します。
- apps/showcase は Compose の動作確認用です。製品版の画像、認証情報、広告 SDK に依存しません。
