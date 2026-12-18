# FindLog

**鍵やバッグが最後に見つかった場所と、そこまでの移動を地図で振り返れます。**

FindLog は Google の Find Hub に対応したタグの検出時刻と位置を記録します。複数のタグを登録して、保存した全期間の履歴を無料で確認できます。

[FindLog.apk をダウンロード](https://github.com/neco222/tag-tracker.JP/releases/latest/download/FindLog.apk) ・ [更新内容](https://github.com/neco222/tag-tracker.JP/releases) ・ [使い方と設定](README.ja.md) ・ [Web 版のセットアップ](README.ja.md#web-版)

## 地図で移動をたどる

- **マイデバイス** から持ち物を選ぶと、地図の下に最新の検出記録が最大 4 件表示されます。パネルの上端をドラッグすると、地図を広げられます。
- **すべて見る** で過去の記録を新しい順に確認できます。**期間指定** では日付に加えて時刻も選べます。
- 移動を時系列で再生したり、記録を CSV や GPX に書き出したりできます。

地図の線は検出地点を時刻順に結んだものです。検出されなかった区間の道順や、記録を始める前の移動はわかりません。

## 使い始める

| | Android 版 | Web 版 |
| --- | --- | --- |
| 必要なもの | Android 7.0 以降の ARM64 端末 | 自分で管理する PC またはサーバー |
| 履歴の保存先 | 端末内。Google ドライブへの同期は任意 | サーバーの `data/` フォルダー |
| 記録のタイミング | 手動更新とバックグラウンドでの定期確認 | サーバーの稼働中に定期確認 |
| 手順 | [APK のインストールと初期設定](README.ja.md#android-で使い始める) | [Linux・macOS・Windows・Docker](README.ja.md#web-版) |

Android 版は専用サーバーなしで動作します。上の APK をインストールし、**設定 → Google アカウント** からタグを登録したアカウントを連携してください。

**旧「Tag Tracker 日本語版」をお使いの方へ**　アプリ ID と署名鍵は共通です。端末内の履歴を残すには、旧版をアンインストールせずに FindLog.apk で上書き更新してください。互換用の TagTracker-JP.apk も同じ内容です。

## 位置情報の取り扱い

FindLog は Google 非公式のクライアントです。自分の持ち物か、所有者から許可を得たタグにのみ使用してください。Google の仕様変更で利用できなくなる場合や、アカウントに影響するおそれがあります。

位置の取得と地図の表示には外部通信が必要です。**住所を表示するときは、選択したタグの最終検出地点の座標を Nominatim に送信します。** 利用前に[通信先と保存先](README.ja.md#外部サービスとの通信)と[利用上の注意](LEGAL.md)をご確認ください。

## 開発とライセンス

[開発中のソース](https://github.com/neco222/tag-tracker.JP/tree/main) ・ [配布版のソース](https://github.com/neco222/tag-tracker.JP/tree/ja) ・ [ビルド履歴](https://github.com/neco222/tag-tracker.JP/actions) ・ [署名と配布の仕組み](README.ja.md#開発と配布)

FindLog は [Tag Tracker](https://github.com/Shekh-Muhsen/tag-tracker) と Leon Böttger 氏の [GoogleFindMyTools](https://github.com/leonboe1/GoogleFindMyTools) に基づき、[GNU GPL v3.0](LICENSE) で公開しています。地図の描画には [Leaflet 1.9.4](web/static/leaflet/LICENSE) を同梱しています。
