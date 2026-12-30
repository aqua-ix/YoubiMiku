# 製品版で使う外部サービスの設定値の取得

対象は Android の `comviewaquahp.google.sites.youbimiku` です。末尾が `.preview` のアプリは対象外です。ここに実際の値や秘密鍵は記載しません。

## LevelPlay

1. 旧アプリを管理するアカウントで [Unity Dashboard](https://cloud.unity.com/) にサインインし、LevelPlay のアプリ一覧（Apps）で Android 版を選びます。パッケージ名で照合します。
2. アプリ一覧またはアプリ設定の **App Key** をコピーします。これが `levelPlayAppKey` です。
3. 同じアプリの **Ad Units** で形式が **Rewarded** の広告ユニットを開き、**Ad Unit ID** をコピーします。これが `levelPlayRewardedId` です。配置名や広告ネットワークのインスタンス ID とは異なります。
4. リワードの **Server-to-server callbacks** の署名設定で **Private Key** を確認します。これが Worker 専用の `LEVELPLAY_KEY` です。表示できない場合は既存の運用担当者の保管先を確認してください。旧版と共有している鍵を確認目的で再発行しないでください。

## Google Play Games サービス

1. [Play Console](https://play.google.com/console/) で対象アプリを開き、**Play Games サービス → 設定と管理 → 設定** で、リンク済みのゲームの数値のプロジェクト ID を確認します。これが `gamesProjectId` です。次の Android 用リソースに含まれる `app_id` でも照合できます。
2. **Play Games サービス → 設定と管理 → 実績** で **リソースを取得（Get resources）** を選び、Android 用 XML を表示します。
3. 実績の説明と下表を照合し、対応する `<string name="achievement_…">…</string>` の中身をコピーします。XML の name 属性や実績の表示名は使用しません。該当する実績がなければ、その ID はまだ取得できません。

| プロパティ | 対応する実績 |
| --- | --- |
| `achievementFirstChat` | 初めての会話 |
| `achievementHundredChats` | 会話100回 |
| `achievementPet` | 初めて触れる |
| `achievementFocus` | 初めて集中タイマーを完了 |
| `achievementWeek` | 7日連続で利用 |
| `achievementMiku` | 初音ミクのきずな Lv.10 |
| `achievementRin` | 鏡音リンのきずな Lv.10 |
| `achievementLen` | 鏡音レンのきずな Lv.10 |

## 署名証明書と Firebase

- Play Console の **アプリの完全性 → アプリ署名** で「アプリ署名鍵の証明書」の SHA-1（Play Games）と SHA-256（App Check）を確認します。「アップロード鍵の証明書」の SHA-256 は手元の AAB の照合用です。
- [Firebase Console](https://console.firebase.google.com/) の `youbimiku-oopulf` で **プロジェクトの設定 → 全般 → マイアプリ** を開き、対象の Android アプリを選びます。ここでアプリ ID と `google-services.json` を取得できます。同じページの「プロジェクト」でプロジェクト ID とプロジェクト番号を確認できます。

## Cloudflare

[Cloudflare Dashboard](https://dash.cloudflare.com/) で **Workers & Pages → youbimiku-gateway → Settings → Domains & Routes** を開きます。有効な workers.dev ドメインの HTTPS URL の末尾に `/v1/chat` を付けたものが `chatEndpoint` です。
