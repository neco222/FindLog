# Tag Tracker 日本語版

[日本語版の最新 APK](https://github.com/neco222/tag-tracker.JP/releases/latest) ・ [日本語版のソース](https://github.com/neco222/tag-tracker.JP/tree/ja) ・ [ビルド履歴](https://github.com/neco222/tag-tracker.JP/actions/workflows/japanese-apk.yml) ・ [本家](https://github.com/Shekh-Muhsen/tag-tracker)

持ち物につけたタグの検出位置を保存し、地図と時刻で振り返るための非公式日本語版です。表示言語と更新機能を変更しています。Google とは関係ありません。

## Android で使う

1. Releases から **TagTracker-JP.apk** を取得します。初回はダウンロード元のアプリにインストールの許可が必要です。ARM64 端末用です。
2. 「Tag Tracker 日本語版」を開き、ガイドに沿って Google アカウントの連携と暗号鍵の解除を行います。通知を許可すると更新を受け取れます。
3. 日常の更新は通知を開き、変更内容を読んで「ダウンロードして更新」を押します。初回はこのアプリからのインストールも許可し、Android の画面で更新を確認してください。手動の場合は設定の「7. アプリの更新」から確認します。

日本語版の ID は `com.tagtracker.app.jp` です。本家と別にインストールでき、本家からログイン情報・履歴・ライセンスを自動で引き継ぎません。本家のアプリや履歴を消す必要はありません。日本語版同士は同じ署名鍵で上書き更新します。更新の確認は起動時または定期処理の際に 1 日 1 回を目安に行います。省電力設定・通知設定・通信状態によって遅れることがあります。Galaxy では自動ブロッカーによりインストールできない場合があります。

現在の本家 Android 無料版はタグ 1 個、表示できる履歴は直近 24 時間です。Pro の判定は本家と同じです。記録開始前の位置は復元できません。記録間隔は最短 15 分で、周囲の端末による検出が必要です。

## Web 版

`git clone --branch ja https://github.com/neco222/tag-tracker.JP.git` で日本語版のソースを取得します。サーバーのセットアップは同梱の本家 README の手順を利用してください。PC または自分のサーバーで動かす構成です。GitHub Pages 上に位置履歴やログイン情報を公開しないでください。Android 版には同じ地図が同梱され、サーバーは不要です。

## 管理者の初回設定

1. フォークの [Actions](https://github.com/neco222/tag-tracker.JP/actions) でワークフローを有効にします。
2. 初回の署名に使用した日本語版専用の鍵を使い、[Actions のシークレット作成画面](https://github.com/neco222/tag-tracker.JP/settings/secrets/actions/new) で名前を `JP_SIGNING_BUNDLE` にして登録します。アプリ利用者にはこの操作は不要です。既存の鍵を新しい鍵で上書きしないでください。初回の証明書の SHA-256 は signing-certificate ブランチに記録します。
3. [Japanese APK](https://github.com/neco222/tag-tracker.JP/actions/workflows/japanese-apk.yml) で **Run workflow** を選び、`main` で実行します。次回以降は定期実行されます。

## 自動同期と配布

- 管理用の `main` に日本語化ツールと専用のワークフローを置いています。GitHub の「Sync fork」で本家のワークフローを上書きしないでください。実際に配布する翻訳済みコードは `ja` とリリースタグにあります。
- 毎時 17 分（UTC）と手動実行、管理コードの変更時に本家 main を確認します。未リリースの変更も対象です。本家 SHA と管理コードが公開済みの組み合わせならビルドを省略します。GitHub の実行待ちや長期間の活動停止により遅延・停止する場合があります。再開する場合は Actions の **Japanese APK** を有効にし、main を指定して **Run workflow** を実行します。
- 既存の訳は `ja/android.json`・`ja/extra.json`・`ja/web.json`・`ja/python_ja.py` にあります。新規の標準的な Java UI、文字列リソース、HTML、JavaScript の表示文は差分抽出し、必要時だけ英日翻訳モデルを実行します。結果は生成ブランチの `ja/cache.json` に保存し、手修正した辞書を優先します。動的な文言や Python の新規エラーなどは手作業での追加が必要なことがあります。
- 英日モデルは Argos Translate の en_ja 1.1 で、GitHub ランナー上の CTranslate2 で推論します。外部の有料翻訳 API キーは不要です。翻訳検証や更新機能の組み込みに失敗したときは処理を中止します。表示内容の正確性は保証できません。
- ビルドは署名鍵にアクセスできない別ジョブです。署名ジョブだけがリポジトリの Actions secret `JP_SIGNING_BUNDLE` を使用します。端末上で作成した `ttjp1` 形式（PKCS8 と X.509 の組）または alias `tagtracker-jp` の PKCS12 全体の Base64 を指定します。秘密情報はファイル全体です。リポジトリやログに書かず、手元のバックアップを厳重に保管してください。鍵が未設定の場合や前回公開した証明書と異なる場合には公開できません。
- `ja/build.json` に本家と依存ライブラリのコミット、管理ブランチのコミット、バージョンが記録されます。バージョン末尾の `-jp.N` の N と Android の versionCode は同じ整数です。端末でダウンロード時にサイズ、SHA-256、アプリ ID、バージョン、署名を検証します。
- 本家のコードは自動で取り込まれます。ビルド検証だけでその安全性は保証できません。更新内容と本家の差分を確認後にインストールしてください。

## 注意とライセンス

Google の非公式 API を利用します。仕様変更で動かなくなる可能性があり、Google アカウントに影響するおそれがあります。ご自身の持ち物だけに利用してください。アプリは更新確認のため GitHub に接続し、地図や住所の表示のため外部の地図サービスを利用します。GitHub に位置履歴や Google トークンを登録する必要はありません。

本家 Tag Tracker と Leon Böttger 氏の GoogleFindMyTools に基づく GPL-3.0 の派生版です。変更日と対応ソースは各リリースの Git コミットに記録しています。[ライセンス全文](LICENSE) と [本家の注意事項](LEGAL.md) をご覧ください。
