# FindLog の使い方

[最新の APK](https://github.com/neco222/FindLog/releases/latest/download/FindLog.apk) ・ [更新内容](https://github.com/neco222/FindLog/releases) ・ [配布版のソース](https://github.com/neco222/FindLog/tree/ja)

FindLog では複数のタグや、端末に保存したすべての履歴を無料で確認できます。Android 版は単体で動作します。専用サーバーを用意する必要はありません。

## Android で使い始める

1. Android 7.0 以降の ARM64 端末で **FindLog.apk** を開き、Android の案内に従ってインストールします。初回はダウンロード元のアプリにインストールの許可が必要な場合があります。
2. 「FindLog」を開き、ガイドを読んで設定に進みます。**設定 → Google アカウント → Google アカウントを連携** で、タグを登録したアカウントにログインします。
3. Google の画面で本人確認を済ませ、暗号鍵のロックを解除します。**地図を開く** を押して、マイデバイスからタグを選びます。

旧「Tag Tracker 日本語版」と FindLog はアプリ ID（`com.tagtracker.app.jp`）と署名鍵が同じです。**アンインストールすると端末内の履歴が消えるため、旧版は残したまま上書き更新してください。** 互換性のために配布する `TagTracker-JP.apk` は `FindLog.apk` と同じファイルです。オリジナルの Tag Tracker は別アプリで、ログイン情報や履歴は自動で引き継ぎません。

## 地図とデバイス一覧

**マイデバイス** で持ち物を選ぶと、地図に位置が表示されます。パネルの上端にあるハンドルで、地図と一覧の表示範囲を調整できます。地図の種類を切り替えたり、検出地点が見えるように表示範囲を合わせたりできます。

- **音を鳴らす** で近くのタグを探せます。
- **ルート** で最終検出地点までの経路を Google マップで検索できます。
- **ガード** は全タグが対象です。移動を検出すると通知します。通知には端末側の許可が必要です。
- **共有** で位置情報を送れます。宛先と内容を確認してから送信してください。

## 移動履歴を見る

1. タグの詳細にある **最近の移動履歴** に、最新の検出記録が最大 4 件表示されます。
2. **すべて見る** で、選択したタグの記録を新しい順に確認できます。最初に 50 件まで読み込み、続きは **さらに表示** で開けます。
3. **期間指定** で開始日時と終了日時を選びます。両端の日時を含む記録が対象です。絞り込みを解除するには **全期間** を選びます。
4. 再生ボタンやスライダーで移動をたどれます。書き出しボタンからは CSV または GPX で保存できます。

地図の線は検出地点を順に結んだものです。検出の間隔が空くと、実際に通った道からずれることがあります。座標のない記録は一覧に残りますが、地図の経路や GPX には含まれません。記録を始める前の位置は復元できません。

## 設定

| やりたいこと | 開く項目 |
| --- | --- |
| 追加したタグが一覧に出ないとき | 設定 → 登録済みのタグ → Google からタグ一覧を再取得 |
| タグの位置をまとめて確認する | 設定 → 登録済みのタグ → 今すぐ位置情報を確認 |
| 定期確認の頻度を変更する | 設定 → バックグラウンド → 確認間隔 |
| 記録を一時停止する | 設定 → バックグラウンド → バックグラウンドで記録 |
| 移動の通知を変更する | 設定 → ガードモード |
| 閲覧にパスワードを設定する | 設定 → アプリロック |

バックグラウンドでの定期確認は最短 15 分間隔です。周囲の Android 端末による検出が必要なため、毎回新しい位置が届くとは限りません。省電力設定や通信状態によって確認が遅れる場合もあります。

## 履歴の保存と同期

履歴はまず端末に保存します。Google ドライブへの同期は任意です。**設定 → 保存と同期** で管理します。

- **標準の自動同期** を使うと、初期設定では直近 24 時間分を送信します。過去の記録も送る場合は **同期する期間を選ぶ → 全期間** を選びます。直近 24 時間に戻しても、端末で表示できる期間は変わらず、ドライブに保存済みのファイルも削除されません。
- **保存するファイルを選ぶ** でファイルを指定すると、標準の同期期間にかかわらず全期間の履歴を CSV に保存します。
- 端末内だけに保存する場合は、標準の自動同期とファイルへの同期を両方ともオフにしてください。

## FindLog の更新

Android 版は起動時や定期処理時に 1 日 1 回を目安に GitHub で FindLog の新しいリリースを確認します。元のプロジェクトの変更を自動で取り込む処理はありません。

通知を開くか、**設定 → アプリの更新 → 今すぐ更新を確認** を押します。変更内容を読んで **ダウンロードして更新** を押し、Android の確認画面で更新します。初回はこのアプリからのインストールも許可する必要があります。Galaxy では自動ブロッカーの設定によりインストールできない場合があります。

## 外部サービスとの通信

- ログイン、暗号鍵の解除、Find Hub の位置情報の取得のために Google と通信します。Google ドライブへの同期を有効にすると、選んだ保存先にも履歴を送信します。
- 地図の描画には同梱の Leaflet 1.9.4 を使います。地図画像は初期設定では Google から取得します。選択した地図に応じて OpenStreetMap や Esri とも通信します。
- **住所表示のため、選択したタグの最終検出地点の緯度・経度を Nominatim に送信します。** Google ドライブへの同期をオフにしていても、この通信は発生します。ルート検索を開くと目的地の座標が Google マップにも渡ります。
- Android 版は FindLog の更新確認と APK のダウンロードのために GitHub に接続します。GitHub に位置履歴や Google の認証情報を登録する必要はありません。

## Web 版

自分の PC やサーバーで記録を続け、ブラウザーから履歴を確認できます。Android 版とは別に履歴を保存します。サーバーの停止中は定期確認も止まります。

Git、Python 3.11 以降、初回の Google ログイン用に Chrome を用意します。`myname` は任意のユーザー名に変更してください。`adduser` では Web 版専用のパスワードを 8 文字以上で設定します。`google-login` で Chrome が開いたら、タグを登録した Google アカウントでログインします。

### Linux・macOS

```sh
git clone https://github.com/neco222/FindLog.git
cd FindLog
sh setup.sh
.venv/bin/python -m server.manage adduser myname
.venv/bin/python -m server.manage google-login
TT_HOST=127.0.0.1 .venv/bin/python -m server
```

### Windows PowerShell

```powershell
git clone https://github.com/neco222/FindLog.git
cd FindLog
.\setup.ps1
.\.venv\Scripts\python -m server.manage adduser myname
.\.venv\Scripts\python -m server.manage google-login
$env:TT_HOST = "127.0.0.1"
.\.venv\Scripts\python -m server
```

どちらの手順でも、同じ PC で [http://127.0.0.1:8000](http://127.0.0.1:8000) を開き、作成したユーザー名と Web 版専用パスワードでログインします。次回からはプロジェクトのフォルダーでホストを指定し、サーバーを起動するだけです。

### Docker Compose

Chrome を使える PC で上記の `google-login` まで済ませます。別のサーバーで運用する場合は、そのサーバーにもソースを取得し、`data/google_secrets.json` を同じ場所に安全に転送してください。このファイルには Google の認証情報が含まれます。

`docker-compose.yml` は既定で 8000 番ポートを全インターフェースに公開します。初回起動前に `"8000:8000"` を `"127.0.0.1:8000:8000"` に変更すれば、アクセスをホスト内に限定できます。

```sh
docker compose up -d
docker compose exec tracker python -m server.manage adduser myname
```

既存の `data/` を引き継いだ場合は、登録済みのユーザーでログインできます。同じユーザー名で `adduser` を実行するとパスワードが変更されます。

### サーバーの設定とデータ管理

- 初期設定では 10 分ごとに位置を確認します。`TT_POLL_MINUTES` で間隔を変更できます。Google への問い合わせを抑えるため、5 分以上を推奨します。
- `data/` には履歴、Google の認証情報、セッション用の秘密鍵が保存されます。公開ディレクトリや Git の管理対象に含めないでください。**同じサーバーの全ユーザーが同じタグと履歴を閲覧できます。**
- 外部から使う場合はアクセスを制限し、HTTPS を設定して `TT_COOKIE_SECURE=1` を指定してください。Docker Compose では `environment` の値を変更してコンテナを再作成します。

### Google ドライブへのバックアップ（任意）

Web 版では、rclone を設定するとデータベースの複製と月別 CSV を定期的にバックアップできます。初期設定はオフです。保存先を共有すると、履歴やWeb 版のユーザー情報も閲覧される可能性があります。

1. サーバーに rclone をインストールし、`rclone config` で Google ドライブの接続先を `gdrive` という名前で作成します。Docker では `docker compose exec tracker rclone config` を使います。
2. 環境変数 `TT_RCLONE_REMOTE` に `gdrive:FindLog` を設定し、サーバーを再起動します。Docker では `docker-compose.yml` の同じ項目を変更し、`docker compose up -d` で反映します。
3. すぐにバックアップするには、同じ環境変数を設定したシェルで `.venv/bin/python -m server.manage backup` を実行します。Docker では `docker compose exec tracker python -m server.manage backup` を使います。

## 開発と配布

FindLog は `main` で開発します。[GitHub Actions](https://github.com/neco222/FindLog/actions) は対象ファイルの変更を `main` にプッシュしたとき、または `main` を指定して手動実行したときに動作します。配布に使うコミットは `ja` ブランチと各リリースタグから確認できます。

- `ja/build.json` に基本バージョンと GoogleFindMyTools の固定コミットを記録します。`v4.1-jp.N` の末尾の整数は Android の `versionCode` と同じです。
- 署名鍵はビルドジョブに渡しません。自動署名にはリポジトリの Actions シークレット `JP_SIGNING_BUNDLE` に初回と同じ署名鍵を登録します。鍵のバックアップは非公開で保管し、ソースやログに含めないでください。
- シークレットが未登録の場合は、管理者が手元で同じ鍵を使って署名し、公開用の署名データだけを `signing-certificate` ブランチに渡します。署名が確認できなければ配布を中止します。
- 端末ではダウンロードした APK のサイズ、SHA-256、アプリ ID、バージョン、署名を検証します。

### 旧版からの更新を維持するには

旧版は旧リポジトリの URL から GitHub の転送をたどり、互換用の `TagTracker-JP.apk` を取得します。転送が切れるため、同じアカウントで旧リポジトリ名 `tag-tracker.JP` を再利用しないでください。新規インストールには `FindLog.apk` を使います。

[更新経路の確認](https://github.com/neco222/FindLog/actions/workflows/update-compatibility.yml) を手動実行すると、新旧の更新先から同じ署名済み APK が取得できるかを調べられます。リリースの作成や変更は行いません。

## 注意とライセンス

Google 非公式のクライアントです。仕様変更で動かなくなる場合や、Google アカウントに影響するおそれがあります。ご自身の持ち物か、所有者から許可を得たタグにのみ使用し、本人の同意なく人を追跡しないでください。

[Tag Tracker](https://github.com/Shekh-Muhsen/tag-tracker) と Leon Böttger 氏の [GoogleFindMyTools](https://github.com/leonboe1/GoogleFindMyTools) に基づく [GPL-3.0](LICENSE) の派生版です。各リリースのコミットに変更日と対応ソースを記録しています。同梱の [Leaflet のライセンス](web/static/leaflet/LICENSE) と [免責事項・プライバシー](LEGAL.md) もご確認ください。
