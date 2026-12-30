# ユビキタ初音ミク　製品版のローカルビルド手順

## 配布条件を確認する

内部テストに渡す前に、3体それぞれの作者に、VRMのアプリ同梱・Google Play配布・広告運用の条件を確認し、許諾の証跡を保管します。VRMの `commercialUsage` と `allowRedistribution` は別の条件です。キャラクターの権利元にも、収益化を含む利用範囲、必要な許諾と日英の表記を確認します。許諾がない素材を含むビルドは配布しません。

## 1. ソースと開発環境を用意する

Android Studio、JDK 17、Android SDK Platform 36、Node.js 24 と npm を用意し、リポジトリのルートで次を実行します。

```sh
npm ci --prefix providers/vrm
```

## 2. 手元だけに置くファイル

以下の配置になるようにファイルをコピーします。ファイル名は半角小文字です。

```text
apps/android/src/product/
├── google-services.json
└── assets/
    └── models/
        ├── miku.vrm
        ├── rin.vrm
        └── len.vrm
```

- Firebase プロジェクト `youbimiku-oopulf` で Android アプリ `comviewaquahp.google.sites.youbimiku` 用の設定ファイルを取得します。
- `product` は Debug と Release 共通です。`productDebug` だけに置いたモデルは製品版に入りません。
- VRM と Firebase 設定は Git の除外対象です。署名鍵はリポジトリの外で管理します。

## 3. 接続先を設定する

ユーザーの Gradle 設定ファイル（macOS・Linux は `~/.gradle/gradle.properties`、Windows は `%USERPROFILE%\.gradle\gradle.properties`）に次の行を設定します。接続先を省略すると製品版のトークは無効です。

```properties
chatEndpoint=https://youbimiku-gateway.aqua-ix.workers.dev/v1/chat
```

製品版では `personalPreview` と `previewConnection` を指定しません。Play Games と LevelPlay を使う場合は [設定値の取得手順](service-values.md)で各プロパティを確認します。広告のコールバック秘密鍵は Worker にだけ登録します。

- Firebase App Checkの製品アプリにPlay IntegrityとPlayアプリ署名鍵のSHA-256を登録します。
- Play Games は `gamesProjectId` と実績IDを設定し、保存済みゲームと製品パッケージ名・Playアプリ署名鍵のSHA-1に対応するAndroidクライアントを確認します。
- 広告は既存のLevelPlayアカウントで `levelPlayAppKey` と `levelPlayRewardedId` を設定します。[署名付きコールバックと報酬値](../README.md#levelplay)を設定し、秘密鍵は `workers/ai` で `npx wrangler secret put LEVELPLAY_KEY` を実行して対話入力します。

## 4. 同梱前のチェック

リポジトリのルートで実行します。Windows の PowerShell では `./gradlew` を `.\gradlew.bat` に読み替えます。

```sh
./gradlew :apps:android:verifyReleaseModels
git check-ignore apps/android/src/product/assets/models/miku.vrm apps/android/src/product/assets/models/rin.vrm apps/android/src/product/assets/models/len.vrm
git ls-files "*.vrm"
```

1つ目は成功、2つ目は3ファイルを表示、3つ目は出力なしが正常です。最初の検査はファイルと GLB ヘッダーの確認です。実際の表示は端末で確認します。

```sh
./gradlew :apps:android:compileProductReleaseKotlin :apps:android:mergeProductReleaseAssets :apps:android:lintVitalProductRelease
./gradlew :apps:android:testProductDebugUnitTest :companion:ui:jvmTest :companion:progress:jvmTest :companion:chat:jvmTest :providers:cloudflare:jvmTest
```

## 5. 署名付きAABを作成する

1. `apps/android/build.gradle.kts` の `versionCode` が Play Console の既存の最大値より大きいことを確認します。
2. Android Studio で Gradle Sync 後、**Build → Generate Signed Bundle / APK → Android App Bundle** を選びます。
3. モジュール `:apps:android` を選び、既存のアップロード用キーストアとエイリアスを指定します。
4. ビルド対象を **productRelease** にして生成します。モデルは自動で取り込まれます。

## 6. 生成物を確認する

リポジトリのルートで、実際の出力先を指定します。

```sh
java tools/VerifyBundle.java "app.aab"
```

署名の整合性、3体のVRMと手元のファイルの一致、ビューアとライセンス一覧の存在、本人用接続ファイルや鍵ファイルの混入を検査します。表示されたSHA-256をPlay Consoleの**アップロード鍵の証明書**と照合します。この検査は署名者の本人性や素材の利用許諾を判定しません。

## 7. Play内部テストから公開まで

- 製品版をPlayから新規インストールし、初回案内、通知の許可と拒否、音声入力、同意後のトーク、報告の受付とD1への記録を確認します。
- 旧版を入れた別のテスト端末でデータを消さずに更新します。旧履歴の件数、再起動時の重複、キャラ別の履歴削除とほかのキャラへの影響を確認します。
- Lv.3でのキャラ切り替えと切り戻し、3体の2D・3D表示と機内モード、Lv.5のタップとLv.7のなでる操作を確認します。
- 集中タイマーは通常音量で1分完走、一時停止・中止、マナーモードでの完走を試します。通常の完走時だけ通知音が1回鳴ることを確認します。
- Play Gamesの認証、保存、実績を確認します。広告を使う場合はテスト広告で視聴完了時の10回付与、中断時の未付与、コールバック再送時の重複防止を確認します。
- Play Consoleの広告・広告ID、データセーフティ、対象年齢、コンテンツレーティング、アプリへのアクセス、プライバシーポリシー、ストア掲載内容を製品版に合わせます。マイク、外部への会話送信、報告、Firebase、広告SDKのデータ処理も確認します。
- 公開前に本人用PreviewのApp Checkデバッグトークンを失効し、WorkerがPreviewを受け付けないことを確認します。`keep_vars` が有効なため、設定ファイルとデプロイ済みの双方で `PREVIEW_APP_ID` を確認します。
- 段階公開でクラッシュ、ANR、認証失敗、報告、API利用料を監視します。旧版の利用者が移行するまでは旧Realtime Databaseと旧認証設定を維持します。
