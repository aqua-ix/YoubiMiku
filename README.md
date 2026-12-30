# YoubiMiku

ユビキタ初音ミクの共通基盤 CompanionKit は Kotlin Multiplatform で実装します。

## 設計方針

- Android と iOS で共有する会話処理は commonMain に置きます。
- キャラクター固有の素材と設定はアプリ側で管理します。
- 会話履歴はキャラクターごとに分離し、応答が完了したやり取りだけを次の会話に渡します。
- 外部サービスとの通信はプロバイダーに分離します。

## AI 接続

KMP の CloudflareProvider は Ktor で Workers の HTTPS エンドポイント `/v1/chat` に接続します。
Hono が Firebase ID トークンと App Check トークンを検証し、ユーザー単位でリクエスト頻度を制限します。
モデルとシステムプロンプトはサーバー側で指定し、Cloudflare AI Gateway 経由で応答を SSE 配信します。
クライアントは受信中のテキストを表示し、正常終了を確認した応答だけを会話履歴に加えます。

### Workers の設定

`workers/ai` で `npm ci` を実行します。ローカルの設定は Git 管理外の `.dev.vars` に置きます。

- `PROJECT_ID`、`PROJECT_NUMBER`、`APP_ID` は Firebase のプロジェクト ID・番号・Android アプリ ID です。
- `ACCOUNT_ID` と `GATEWAY_ID` は Cloudflare AI Gateway の接続先です。
- `MODEL` と `SYSTEM_PROMPT` は会話モデルと全キャラクター共通の指示です。
- `AIG_TOKEN` は Workers Secrets、OpenAI のキーは AI Gateway の BYOK で管理します。

`npm run check` で型検査、`npm test` でモック通信の検証、`npm run dev` でローカル起動を行います。

## Android

キャラクターはホームの名前または設定から選択します。外部送信の同意、呼び名、メモリー、2D・3D の表示設定は全キャラクターで共有します。トーク履歴、きずな、ミッションの進捗はキャラクター単位で保存し、旧版の履歴は初音ミクだけに引き継ぎます。

APK に同梱するモデルは、初音ミクを `miku.vrm`、鏡音リンを `rin.vrm`、鏡音レンを `len.vrm` としてビルド前に配置します。製品版は3体を必須とし、`./gradlew :apps:android:verifyReleaseModels` でファイルの有無と GLB ヘッダーを確認できます。

- `apps/android/src/product/assets/models/` は製品版の Debug と Release に同梱します。配布条件を満たすモデルだけを置いてください。
- `apps/android/src/productDebug/assets/models/` は Debug 限定で、同名の製品版モデルより優先されます。

設定の「キャラクター表示」で全キャラクター共通で 2D と 3D を選択できます。2D では SVG から生成した透過 WebP をパーツごとに重ねて表示し、VRM ビューアを起動しません。3D モデルがない場合は 2D で表示します。

VRM は Git の管理対象外です。APK 内のモデルは取り出せるため、再配布を禁止されたモデルを含む APK は配布しないでください。

製品版のビルド前に `providers/vrm` で `npm ci` を実行します。Gradle がビューアを単一の HTML にまとめて APK に同梱します。Android では `companion/ui` の `WebAvatar` が WebViewAssetLoader を使ってこの HTML とキャラクターの同梱モデルを読み込み、モデルを端末内で描画します。描画にネットワーク接続や Firebase 認証は不要です。

製品版は Firebase の Android 設定を `apps/android/src/product/google-services.json` に配置します。
`-PchatEndpoint=https://<host>/v1/chat` で接続先を指定します。未指定時は外部に送信せず、Debug では端末内の定型応答を使用し、Release ではトークを停止します。
個人用 Preview は `-PpersonalPreview=true` を付けて `:apps:android:assembleProductDebug` を実行します。`.preview` 用の Firebase 設定は `apps/android/src/product/debug/google-services.json` に置きます。本人用 Preview でオンラインのトークを利用する場合は、専用の App Check デバッグトークン（UUID）をリポジトリ外に保存し、`-PpreviewConnection=/path/to/file.connection` で指定します。接続情報は productDebug にのみ同梱されます。認証情報を取り出せるため、この APK は配布しません。トークンは Git に含めず、利用終了時に Firebase で失効させます。
`./gradlew :apps:android:assembleShowcaseDebug` はオフラインの確認用です。
製品版と異なるアプリ ID を使用します。

会話ときずなは Room KMP の `companion-history.db` に保存します。`Message` は発言ごと、`Progress` はキャラクターごとに保存し、検索・更新・削除は `characterId` で分離します。
旧アプリの履歴は初音ミクに引き継ぎます。移行先への保存と `PendingCleanup` への記録を同時に確定してから移行元の履歴を削除し、完了後は記録も削除します。中断した場合は削除から再開します。
利用者の同意後は移行元を問わず会話相手ごとに直近の最大6往復を使用します。呼び名は入力されている場合に、メモリーは有効な場合に使用します。
メモリーが有効なときは、返信と表情に加え、今回の発言から今後の会話に役立つ好み・習慣・目標を最大1件、根拠の引用とともに構造化出力で受け取ります。端末で引用と保存条件を確認し、要約だけを最新7件まで保持します。

## Credit

初音ミク © Crypton Future Media, Inc. 2007
[CC BY-NC 3.0](https://creativecommons.org/licenses/by-nc/3.0/)。製品版のキャラクター画像は初音ミクの二次創作です。

## ライブラリとライセンス

Android はビルド対象の runtime classpath と Maven POM から、依存ライブラリ一覧とライセンス別の索引を生成します。ライセンスの指定がない場合は親 POM をたどり、解決できない場合はビルドを停止します。MIT の本文は JAR 内の META-INF/LICENSE.txt から読み込みます。Apache と Protobuf の本文は assets/licenses に置き、SDK の利用規約は POM の URL を表示します。依存関係の更新時には本文と著作権表示も確認してください。

VRM ビューアは esbuild の出力に含まれる npm パッケージの名前、バージョン、ライセンス、LICENSE 本文をビルド時に収集します。キャラクターと VRM モデルの利用条件はライブラリと分けて表示します。

## 絆とトーク回数

いずれかのキャラクターで Lv.3 に達するとキャラクターを切り替えられます。タップは各キャラクターの Lv.5、なでる操作は Lv.7 で解放します。絆、基本トーク枠、デイリーミッションの報酬はキャラクター別です。基本枠は Lv.1 の 10 回から Lv.5 まで毎レベル 5 回、Lv.10 まで 2 回、Lv.30 まで 1 回増え、最大 60 回です。日付の切り替わり時点で Lv.1〜4 のキャラクターは、返信を3回、5回もらう2件だけが対象です。Lv.5 以上では返信、ふれあい、全画面または集中の3件が対象です。ふれあいの操作とタイマーの長さは日替わりで決まり、日中のレベルアップでは当日の条件を変えません。デイリーミッション全達成で 10 回追加します。広告の追加枠はキャラクター間で共有します。日次の更新は日本時間の午前 0 時で、アプリは端末の現地時刻で案内します。Worker は D1 の `PROGRESS` に記録した活動から対象キャラクターの絆レベルと基本トーク枠を算出します。オンライン同期時はトーク枠と同じ応答に含まれる D1 のポイントを絆表示・操作の解放にも使います。端末や Play Games の保存値はトーク枠の付与には使用しません。初期スキーマは `workers/ai/migrations/0001_progress.sql` に定義し、Wrangler の D1 マイグレーションで適用します。

### Play Games

Gradle プロパティ `gamesProjectId` にゲームのプロジェクト番号を設定します。保存済みゲームを有効にし、ビルドごとのパッケージ名と署名証明書に対応する Android クライアントを登録します。保存対象は絆とミッションの進捗です。会話とメモリーは含めません。

実績 ID は `achievementFirstChat`、`achievementHundredChats`、`achievementPet`、`achievementFocus`、`achievementWeek`、`achievementMiku`、`achievementRin`、`achievementLen` で指定します。

### LevelPlay

既存アカウントの Android アプリキーとリワード広告ユニット ID を Gradle プロパティ `levelPlayAppKey` と `levelPlayRewardedId` に設定します。LevelPlay の通知値は 5 のまま、署名検証済みの広告 1 件につきトーク 10 回分、付与は 1 日 5 件までです。サーバー間コールバックの秘密鍵は Worker Secret `LEVELPLAY_KEY` にのみ設定します。署名を有効にし、以下のパスとクエリで Worker に通知します。

```text
/levelplay/reward?userid=[USER_ID]&rewards=[REWARDS]&eventId=[EVENT_ID]&timestamp=[TIMESTAMP]&signature=[SIGNATURE]
```

## 2D キャラクターの更新

正面の原画は `art/portraits/miku.svg` です。衣装、髪型、表情の差分は `art/portraits/render.mjs` で定義します。Node.js、Inkscape、ImageMagick をインストールし、リポジトリのルートで `node art/portraits/render.mjs` を実行すると Android 用の可逆圧縮 WebP を再生成できます。第 1 引数に既存ディレクトリの絶対パスを渡すと、確認用の全身 SVG も出力します。

## 返信の報告

履歴で返信を選び、理由を指定して送信します。「その他」の場合のみ、理由の詳細（1〜300文字）を入力します。`POST /v1/reports` は Firebase Auth と App Check を検証し、返信本文・キャラクターID・理由・理由の詳細・受付時刻・UIDから生成した識別子を D1 の `reports` に記録します。返信に含まれる引用も本文の一部として保存されます。報告内容は利用者の申告として扱い、本人のトーク入力、会話履歴全体、メモリーは添付しません。同じ利用者・キャラクター・返信本文の再送は重複登録しません。

運営担当者は D1 で未確認の報告を確認します。公開の閲覧APIは設けません。時刻は Unix ミリ秒です。

```sql
SELECT id, singer, reason, detail, reply, created_at
FROM reports WHERE reviewed_at IS NULL ORDER BY created_at LIMIT 50;
```

確認と対応を終えた行だけ、対象の id を指定して reviewed_at に対応時刻を記録します。

## キャラクター通知

チュートリアルまたは設定で希望した場合に限り、端末の現地時刻で通知します。設定の「通知」から少なめ（1日1〜2回）、普通（1日2〜3回）、多め（1日3〜5回）を選べます。通知の予定回数は日ごとに抽選します。端末の現地時刻で8時から20時までの間にランダムに予約し、前回の通知から2時間以上空けます。Android 13 以降では通知権限を要求します。端末内で最後に選択したキャラクターの定型文を使い、会話履歴やトーク枠は使いません。端末の再起動と時刻・タイムゾーン変更時に予約を更新します。1時間以上遅れた通知や21時から翌朝8時までの通知は表示しません。ホームの挨拶と通知はキャラクター別・時間帯別に共通の候補から選び、5種類を一巡するまで同じ文を使いません。
