# YoubiMiku Gateway

Android は専用の HTTPS ホストに接続します。POST /v1/chat は OpenAI の SSE を返し、GET はアバター専用オリジンの同じパスを取得します。どちらも Firebase ID トークンと App Check が必要です。既存の Firebase Realtime Database の秘密値は使いません。

## 検証環境の準備

1. Firebase Authentication の匿名ログインを有効にし、対象 Android アプリと署名証明書を App Check の Play Integrity に登録します。Play の内部テスト配布で検証してください。通常のエミュレーターで認証を無効にする処理はありません。
2. Cloudflare で認証必須の AI Gateway を作成し、新規発行した OpenAI キーをデフォルトの BYOK として保存します。キャッシュと本文ログを無効にし、予算制限も設定します。アカウント管理用トークンをアプリに入れないでください。
3. このディレクトリで Node 22 以降を使い、`npm ci`、`npm test`、`wrangler deploy --dry-run --config wrangler.example.toml` を実行します。テストはローカルの署名鍵とモックを使用します。
4. `wrangler.example.toml` を `wrangler.toml` にコピーし、Firebase のプロジェクト ID・プロジェクト番号・アプリ ID、Cloudflare アカウント ID・Gateway ID を設定します。モデルは Worker の MODEL で指定します。レート制限の namespace_id は同じアカウント内で他の用途と重複させないでください。
5. Worker Secret の AIG_TOKEN にこの Gateway の推論用トークンを登録します。アバターを使う場合、AVATAR_ORIGIN は専用の HTTPS オリジン（パスなし）、ACCESS_ID と ACCESS_SECRET は新しい Cloudflare Access サービストークンの Worker Secrets です。このオリジンの GET 全体が認証済みアプリに公開されるため、管理画面や他のサービスとは分離してください。相対 URL を使用し、リダイレクトや認証必須の POST、WebSocket が必要な場合は別途対応が必要です。
6. 検証用 Worker の公開後、Android の Gradle プロパティ `youbimikuGatewayHost` に専用ホスト名だけを指定します。例は `-PyoubimikuGatewayHost=chat.example.com` です。未指定時は GPT とアバターを利用できません。旧 AVATAR_BASE_URL は参照しません。

## リリース前の確認

- 認証なしで 401、上限超過で 429、正規アプリからチャットの逐次表示・履歴・中断、アバターの初回表示・再読み込み・音声を確認します。ログに会話やトークンを残さないでください。
- チャットは 32 KiB、最大 32 メッセージ、出力 512 トークンまでです。Remote Config の履歴上限は 30 件以内にしてください。UID ごとに毎分チャット 10 件、GET 300 件の設定例です。地域ごとの制限で、匿名 UID の再発行も可能なため、課金総額の保証には使えません。
- 旧版は DB の秘密情報に依存します。漏えいの可能性がある鍵の失効、DB の公開停止、利用履歴の監査は別途必要です。旧版の互換性のために新しい鍵を DB に戻さないでください。
- Dialogflow の raw リソースとサービスアカウント認証は移行対象外です。配布物の確認とサーバー移行が済むまで、実鍵を含む APK を配布しないでください。

## 追加費用を抑える設定

- 設定例では CHAT_ENABLED を文字列 "false" にしてあります。Workers Free と Firebase Spark の実際のプラン、他のアプリと共有する残り枠、BYOK の利用条件、OpenAI 側の利用上限を確認後、検証用設定だけで "true" に変更します。無効時はチャットのみ 503 を返します。プラン変更や有料サービスへの自動切替処理はありません。
- Workers の使用量にはアバターの GET、認証失敗、429 も含まれます。全体のリクエスト数と CPU 時間は Cloudflare 側で確認してください。アプリの回数制限だけではアカウント全体の日次上限を保証できません。
- 429 を受信するとチャットとアバターがそれぞれ独立して 60 秒間リクエストを抑えます。課金対象のチャットを自動再送しません。
- アバターのサブリソースは、配信元で public, immutable と明示し、残り有効期間が 300 秒以上ある PNG、JPEG、WebP、WOFF2 のみ、端末のメモリで最長 5 分間再利用します。クエリ付き、Cookie・Vary 付き、サイズ不明、圧縮転送、512 KiB 超の素材を除きます。上限は画面ごとに 64 件かつ 4 MiB。認証が必要な非公開素材をキャッシュのために公開設定にしないでください。
